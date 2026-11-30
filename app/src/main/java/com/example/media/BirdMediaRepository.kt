package com.example.media

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class BirdMediaRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(
        "bird_media_cache_v1",
        Context.MODE_PRIVATE
    )
    private val offlinePhotosDir = File(appContext.filesDir, "offline_photos").apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val photoUrlCache = ConcurrentHashMap<String, String>()
    private val audioUrlCache = ConcurrentHashMap<String, String>()

    fun offlinePhotoFile(scientificName: String): File {
        val safe = scientificName.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "unknown" }
        return File(offlinePhotosDir, "$safe.jpg")
    }

    fun hasOfflinePhoto(scientificName: String): Boolean {
        val file = offlinePhotoFile(scientificName)
        return file.exists() && file.length() > 128L
    }

    suspend fun getBirdPhotoUrl(scientificName: String): String? {
        val key = scientificName.trim()
        if (key.isEmpty()) return null

        val localFile = offlinePhotoFile(key)
        if (localFile.exists() && localFile.length() > 128L) {
            return Uri.fromFile(localFile).toString()
        }

        photoUrlCache[key]?.let { cached ->
            return cached.takeIf { it.isNotEmpty() }
        }

        prefs.getString("img_$key", null)?.let { persisted ->
            photoUrlCache[key] = persisted
            return persisted.takeIf { it.isNotEmpty() }
        }

        val resolved = withContext(Dispatchers.IO) {
            fetchWikipediaThumb("es", key)
                ?: fetchWikipediaThumb("en", key)
                ?: fetchCommonsImage(key)
        }

        if (resolved != null) {
            photoUrlCache[key] = resolved
            prefs.edit().putString("img_$key", resolved).apply()
        } else {
            photoUrlCache[key] = ""
        }
        return resolved
    }

    suspend fun ensureOfflinePhotoCached(scientificName: String): Boolean {
        val key = scientificName.trim()
        if (key.isEmpty()) return false
        val targetFile = offlinePhotoFile(key)
        if (targetFile.exists() && targetFile.length() > 128L) return true

        val remoteUrl = getBirdPhotoUrl(key)?.takeIf { it.startsWith("https://") } ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(remoteUrl)
                    .header("User-Agent", "AvesDeChileAndroid/1.0 (ornithology guide)")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val bytes = resp.body?.bytes() ?: return@use false
                    if (bytes.size <= 128) return@use false
                    targetFile.writeBytes(bytes)
                    true
                }
            }.getOrDefault(false)
        }
    }

    fun removeOfflinePhotos(scientificNames: List<String>) {
        scientificNames.forEach { sci ->
            runCatching {
                val f = offlinePhotoFile(sci)
                if (f.exists()) f.delete()
            }
        }
    }

    fun totalOfflineDiskSizeBytes(): Long {
        return offlinePhotosDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    suspend fun getBirdAudioUrl(scientificName: String): String? {
        val key = scientificName.trim()
        if (key.isEmpty()) return null

        audioUrlCache[key]?.let { cached ->
            return cached.takeIf { it.isNotEmpty() }
        }

        prefs.getString("aud_$key", null)?.let { persisted ->
            audioUrlCache[key] = persisted
            return persisted.takeIf { it.isNotEmpty() }
        }

        val resolved = withContext(Dispatchers.IO) {
            fetchCommonsAudio(key)
        }

        if (resolved != null) {
            audioUrlCache[key] = resolved
            prefs.edit().putString("aud_$key", resolved).apply()
        } else {
            audioUrlCache[key] = ""
        }
        return resolved
    }

    private fun fetchWikipediaThumb(lang: String, scientificName: String): String? {
        val slug = Uri.encode(scientificName.replace(" ", "_"))
        val url = "https://$lang.wikipedia.org/api/rest_v1/page/summary/$slug"
        val json = executeGetJson(url) ?: return null
        val thumb = json.optJSONObject("thumbnail")?.optString("source")
        val original = json.optJSONObject("originalimage")?.optString("source")
        val candidate = thumb?.takeIf { it.startsWith("https://") }
            ?: original?.takeIf { it.startsWith("https://") }
        return candidate?.takeIf { it.length <= 495 }
    }

    private fun fetchCommonsImage(scientificName: String): String? {
        val encoded = Uri.encode("\"$scientificName\"")
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=3&prop=imageinfo&iiprop=url&iiurlwidth=640&format=json"
        val json = executeGetJson(url) ?: return null
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
        val keys = pages.keys()
        while (keys.hasNext()) {
            val pageObj = pages.optJSONObject(keys.next()) ?: continue
            val infoArr = pageObj.optJSONArray("imageinfo") ?: continue
            val first = infoArr.optJSONObject(0) ?: continue
            val thumb = first.optString("thumburl")
            val full = first.optString("url")
            val best = thumb.takeIf { it.startsWith("https://") }
                ?: full.takeIf { it.startsWith("https://") }
            if (best != null && !best.endsWith(".svg", ignoreCase = true) && best.length <= 495) {
                return best
            }
        }
        return null
    }

    private fun fetchCommonsAudio(scientificName: String): String? {
        // 1. Xeno-Canto: repositorio principal de grabaciones de campo reales
        fetchXenoCantoAudio(scientificName)?.let { return it }
        // 2. Fallback: Wikimedia Commons
        return fetchCommonsAudioFallback(scientificName)
    }

    /**
     * Xeno-Canto API v2 — más de 4.700 grabaciones de aves chilenas.
     * Retorna la URL directa del MP3 de la grabación con mejor calidad ("A" o "B") grabada en Chile.
     * Licencia CC: atribución requerida, uso no comercial libre.
     */
    private fun fetchXenoCantoAudio(scientificName: String): String? {
        val encoded = Uri.encode("\"$scientificName\" cnt:\"Chile\"")
        val url = "https://xeno-canto.org/api/2/recordings?query=$encoded"
        val json = executeGetJson(url) ?: return null
        val recordings = json.optJSONArray("recordings") ?: return null

        // Preferir calidad A > B > C, tipo "song" > "call" > cualquier otro
        val qualityOrder = listOf("A", "B", "C", "D", "E")
        val typeOrder = listOf("song", "call")

        var best: JSONObject? = null
        var bestQIdx = Int.MAX_VALUE
        var bestTIdx = Int.MAX_VALUE

        for (i in 0 until recordings.length()) {
            val rec = recordings.optJSONObject(i) ?: continue
            val file = rec.optString("file", "")
            if (file.isBlank()) continue
            val q = qualityOrder.indexOf(rec.optString("q", "E").uppercase())
            val t = typeOrder.indexOf(rec.optString("type", "").lowercase().split(",").firstOrNull()?.trim() ?: "")
                .let { if (it < 0) typeOrder.size else it }
            if (q < bestQIdx || (q == bestQIdx && t < bestTIdx)) {
                bestQIdx = q
                bestTIdx = t
                best = rec
            }
        }

        val file = best?.optString("file") ?: return null
        // Xeno-Canto devuelve URLs como "//xeno-canto.org/sounds/uploaded/..."
        return when {
            file.startsWith("https://") -> file
            file.startsWith("//") -> "https:$file"
            file.startsWith("/") -> "https://xeno-canto.org$file"
            else -> null
        }
    }

    private fun fetchCommonsAudioFallback(scientificName: String): String? {
        val encoded = Uri.encode("$scientificName filetype:audio")
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=2&prop=imageinfo&iiprop=url&format=json"
        val json = executeGetJson(url) ?: return null
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
        val keys = pages.keys()
        while (keys.hasNext()) {
            val pageObj = pages.optJSONObject(keys.next()) ?: continue
            val infoArr = pageObj.optJSONArray("imageinfo") ?: continue
            val first = infoArr.optJSONObject(0) ?: continue
            val audioUrl = first.optString("url")
            if (audioUrl.startsWith("https://") &&
                (audioUrl.endsWith(".ogg", true) ||
                    audioUrl.endsWith(".mp3", true) ||
                    audioUrl.endsWith(".wav", true) ||
                    audioUrl.endsWith(".oga", true))
            ) {
                return audioUrl
            }
        }
        return null
    }

    private fun executeGetJson(url: String): JSONObject? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "AvesDeChileAndroid/1.0 (ornithology guide)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }
}
