package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.ai.GeminiBirdIdentifier
import com.example.media.BirdMediaRepository
import com.example.model.BirdSpecies
import com.example.model.ChileanZone
import com.example.model.OfflineQueuedCapture
import com.example.model.OfflineZoneStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

class OfflineZonePackManager(
    context: Context,
    private val mediaRepo: BirdMediaRepository,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("offline_packs_v1", Context.MODE_PRIVATE)
    private val queueDir = File(appContext.filesDir, "offline_queue").apply { mkdirs() }

    private val _zoneStatuses = MutableStateFlow<Map<ChileanZone, OfflineZoneStatus>>(emptyMap())
    val zoneStatuses: StateFlow<Map<ChileanZone, OfflineZoneStatus>> = _zoneStatuses.asStateFlow()

    private val _queuedCaptures = MutableStateFlow<List<OfflineQueuedCapture>>(loadQueueFromPrefs())
    val queuedCaptures: StateFlow<List<OfflineQueuedCapture>> = _queuedCaptures.asStateFlow()

    private val downloadJobs = mutableMapOf<ChileanZone, Job>()

    fun refreshStatuses(allSpecies: List<BirdSpecies>) {
        if (allSpecies.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val currentMap = _zoneStatuses.value
            val updated = ChileanZone.entries.associateWith { zone ->
                val zoneBirds = allSpecies.filter { bird ->
                    bird.zones.any { it.equals(zone.label, ignoreCase = true) }
                }
                val cachedCount = zoneBirds.count { mediaRepo.hasOfflinePhoto(it.scientificName) }
                val existing = currentMap[zone]
                OfflineZoneStatus(
                    zone = zone,
                    totalSpecies = zoneBirds.size,
                    cachedImagesCount = cachedCount,
                    isDownloading = existing?.isDownloading == true,
                    progressPercent = if (existing?.isDownloading == true) {
                        existing.progressPercent
                    } else if (zoneBirds.isNotEmpty()) {
                        (cachedCount * 100 / zoneBirds.size).coerceIn(0, 100)
                    } else 0,
                    lastSyncedDate = prefs.getString("sync_date_${zone.name}", "").orEmpty()
                )
            }
            _zoneStatuses.value = updated
        }
    }

    fun downloadZonePack(zone: ChileanZone, allSpecies: List<BirdSpecies>) {
        if (downloadJobs[zone]?.isActive == true) return
        val zoneBirds = allSpecies.filter { bird ->
            bird.zones.any { it.equals(zone.label, ignoreCase = true) }
        }
        if (zoneBirds.isEmpty()) return

        downloadJobs[zone] = scope.launch(Dispatchers.IO) {
            val total = zoneBirds.size
            updateZoneEntry(zone) {
                it.copy(
                    totalSpecies = total,
                    isDownloading = true,
                    progressPercent = 2
                )
            }

            val processed = AtomicInteger(0)
            val cachedOk = AtomicInteger(0)
            val gate = Semaphore(4)

            coroutineScope {
                zoneBirds.map { bird ->
                    async {
                        gate.withPermit {
                            val ok = mediaRepo.ensureOfflinePhotoCached(bird.scientificName)
                            if (ok) cachedOk.incrementAndGet()
                            val done = processed.incrementAndGet()
                            if (done % 5 == 0 || done == total) {
                                val pct = ((done * 100f) / total).toInt().coerceIn(2, 100)
                                updateZoneEntry(zone) {
                                    it.copy(
                                        totalSpecies = total,
                                        cachedImagesCount = cachedOk.get(),
                                        isDownloading = done < total,
                                        progressPercent = pct
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            val dateStr = SimpleDateFormat("dd MMM HH:mm", Locale("es", "CL")).format(Date())
            prefs.edit().putString("sync_date_${zone.name}", dateStr).apply()
            val finalCached = zoneBirds.count { mediaRepo.hasOfflinePhoto(it.scientificName) }
            updateZoneEntry(zone) {
                it.copy(
                    totalSpecies = total,
                    cachedImagesCount = finalCached,
                    isDownloading = false,
                    progressPercent = if (total > 0) (finalCached * 100 / total).coerceIn(0, 100) else 0,
                    lastSyncedDate = dateStr
                )
            }
        }
    }

    fun clearZonePack(zone: ChileanZone, allSpecies: List<BirdSpecies>) {
        downloadJobs[zone]?.cancel()
        scope.launch(Dispatchers.IO) {
            val otherCachedScientifics = allSpecies.filter { bird ->
                bird.zones.none { it.equals(zone.label, ignoreCase = true) }
            }.map { it.scientificName }.toSet()

            val toRemove = allSpecies.filter { bird ->
                bird.zones.any { it.equals(zone.label, ignoreCase = true) } &&
                    !otherCachedScientifics.contains(bird.scientificName)
            }.map { it.scientificName }

            mediaRepo.removeOfflinePhotos(toRemove)
            prefs.edit().remove("sync_date_${zone.name}").apply()
            refreshStatuses(allSpecies)
        }
    }

    suspend fun queueCaptureForOffline(
        bitmap: Bitmap,
        capturedDate: String,
        locationLabel: String,
        cameraDevice: String,
        gearNotes: String,
        audioPeakHz: Int
    ): OfflineQueuedCapture? = withContext(Dispatchers.IO) {
        runCatching {
            val id = "q_${System.currentTimeMillis()}"
            val scaled = GeminiBirdIdentifier.scaleBitmap(bitmap, maxDim = 1080)
            val file = File(queueDir, "$id.jpg")
            FileOutputStream(file).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            val item = OfflineQueuedCapture(
                id = id,
                imagePath = file.absolutePath,
                capturedDate = capturedDate,
                locationLabel = locationLabel,
                cameraDevice = cameraDevice,
                gearNotes = gearNotes,
                audioPeakHz = audioPeakHz
            )
            val updated = listOf(item) + _queuedCaptures.value
            _queuedCaptures.value = updated
            saveQueueToPrefs(updated)
            item
        }.getOrNull()
    }

    fun removeQueuedCapture(id: String) {
        val current = _queuedCaptures.value
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            runCatching { File(target.imagePath).delete() }
        }
        val updated = current.filterNot { it.id == id }
        _queuedCaptures.value = updated
        saveQueueToPrefs(updated)
    }

    fun loadQueuedBitmap(capture: OfflineQueuedCapture): Bitmap? {
        return runCatching {
            BitmapFactory.decodeFile(capture.imagePath)
        }.getOrNull()
    }

    fun totalOfflineDiskMb(): Float {
        val bytes = mediaRepo.totalOfflineDiskSizeBytes() +
            (queueDir.listFiles()?.sumOf { it.length() } ?: 0L)
        return bytes / (1024f * 1024f)
    }

    private fun updateZoneEntry(
        zone: ChileanZone,
        transform: (OfflineZoneStatus) -> OfflineZoneStatus
    ) {
        val map = _zoneStatuses.value.toMutableMap()
        val prev = map[zone] ?: OfflineZoneStatus(zone = zone)
        map[zone] = transform(prev)
        _zoneStatuses.value = map
    }

    private fun saveQueueToPrefs(items: List<OfflineQueuedCapture>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("imagePath", item.imagePath)
                    put("capturedDate", item.capturedDate)
                    put("locationLabel", item.locationLabel)
                    put("cameraDevice", item.cameraDevice)
                    put("gearNotes", item.gearNotes)
                    put("audioPeakHz", item.audioPeakHz)
                }
            )
        }
        prefs.edit().putString("offline_queue_json", arr.toString()).apply()
    }

    private fun loadQueueFromPrefs(): List<OfflineQueuedCapture> {
        val raw = prefs.getString("offline_queue_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val path = o.optString("imagePath")
                if (!File(path).exists()) return@mapNotNull null
                OfflineQueuedCapture(
                    id = o.optString("id"),
                    imagePath = path,
                    capturedDate = o.optString("capturedDate"),
                    locationLabel = o.optString("locationLabel"),
                    cameraDevice = o.optString("cameraDevice"),
                    gearNotes = o.optString("gearNotes"),
                    audioPeakHz = o.optInt("audioPeakHz", 0)
                )
            }
        }.getOrDefault(emptyList())
    }
}
