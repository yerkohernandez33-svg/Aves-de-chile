package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiBirdIdentifier
import com.example.data.BirdCatalogRepository
import com.example.data.LocalGuestStore
import com.example.data.OfflineZonePackManager
import com.example.firebase.FirestoreRepository
import com.example.location.LocationBiomeManager
import com.example.media.AudioCaptureAnalyzer
import com.example.media.BirdMediaRepository
import com.example.media.BirdSongPlayer
import com.example.media.MicAudioTelemetry
import com.example.media.ShareableCardRenderer
import com.example.media.SongPlaybackState
import com.example.model.AlbumPhoto
import com.example.model.AudioIdentificationResult
import com.example.model.BirdHotspot
import com.example.model.BirdIdentificationResult
import com.example.model.BirdRarity
import com.example.model.BirdSpecies
import com.example.model.ChileanZone
import com.example.model.ForumComment
import com.example.model.ForumPost
import com.example.model.LocationBiomeState
import com.example.model.OfflineQueuedCapture
import com.example.model.OfflineZoneStatus
import com.example.model.RecommendedSpot
import com.example.model.UnlockedAvatar
import com.example.model.UserProfile
import com.example.model.WeeklyExplorerScore
import com.example.ui.theme.BiomeStyle
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface IdentificationUiState {
    data object Idle : IdentificationUiState
    data class Analyzing(val bitmap: Bitmap) : IdentificationUiState
    data class Success(
        val bitmap: Bitmap,
        val result: BirdIdentificationResult,
        val matchedSpecies: BirdSpecies?,
        val webPhotoUrl: String?
    ) : IdentificationUiState
    data class Error(val message: String, val bitmap: Bitmap? = null) : IdentificationUiState
}

sealed interface AudioIdentificationUiState {
    data object Idle : AudioIdentificationUiState
    data class Recording(val elapsedSec: Int, val maxSec: Int) : AudioIdentificationUiState
    data object AnalyzingAudio : AudioIdentificationUiState
    data class Success(val result: AudioIdentificationResult) : AudioIdentificationUiState
    data class Error(val message: String) : AudioIdentificationUiState
}

data class CatalogFilterState(
    val selectedZone: ChileanZone? = null,
    val selectedSubzone: String? = null,
    val selectedRarity: BirdRarity? = null,
    val selectedBiome: BiomeStyle? = null,
    val searchQuery: String = ""
)

class AvesViewModel(
    application: Application,
    private val userId: String,
    val isGuestMode: Boolean
) : AndroidViewModel(application) {

    private val catalogRepo = BirdCatalogRepository(application)
    val mediaRepo = BirdMediaRepository(application)
    private val guestStore = LocalGuestStore(application)
    private val firestoreRepo: FirestoreRepository? =
        if (isGuestMode) null else FirestoreRepository(application)
    private val geminiIdentifier = GeminiBirdIdentifier(application, catalogRepo)
    val locationManager = LocationBiomeManager(application)
    val songPlayer = BirdSongPlayer(mediaRepo, viewModelScope)
    val micAnalyzer = AudioCaptureAnalyzer(viewModelScope)
    val offlineManager = OfflineZonePackManager(application, mediaRepo, viewModelScope)

    val songPlaybackState: StateFlow<SongPlaybackState> = songPlayer.state
    val micTelemetry: StateFlow<MicAudioTelemetry> = micAnalyzer.telemetry
    val offlineZoneStatuses: StateFlow<Map<ChileanZone, OfflineZoneStatus>> = offlineManager.zoneStatuses
    val queuedCaptures: StateFlow<List<OfflineQueuedCapture>> = offlineManager.queuedCaptures

    private val _allSpecies = MutableStateFlow<List<BirdSpecies>>(emptyList())
    val allSpecies: StateFlow<List<BirdSpecies>> = _allSpecies.asStateFlow()

    private val _filterState = MutableStateFlow(CatalogFilterState())
    val filterState: StateFlow<CatalogFilterState> = _filterState.asStateFlow()

    val filteredSpecies: StateFlow<List<BirdSpecies>> = combine(_allSpecies, _filterState) { list, filter ->
        val q = filter.searchQuery.trim().lowercase()
        list.filter { bird ->
            val zoneOk = filter.selectedZone == null || bird.zones.any { it.equals(filter.selectedZone.label, ignoreCase = true) }
            val subzoneOk = filter.selectedSubzone == null || bird.subzones.any { it.equals(filter.selectedSubzone, ignoreCase = true) }
            val rarityOk = filter.selectedRarity == null || bird.rarity == filter.selectedRarity
            val biomeOk = filter.selectedBiome == null || bird.biomes.contains(filter.selectedBiome)
            val queryOk = q.isEmpty() ||
                bird.commonName.lowercase().contains(q) ||
                bird.scientificName.lowercase().contains(q) ||
                bird.family.lowercase().contains(q)
            zoneOk && subzoneOk && rarityOk && biomeOk && queryOk
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val hotspots: List<BirdHotspot> = catalogRepo.getHotspots()

    private val _locationBiome = MutableStateFlow(LocationBiomeState())
    val locationBiome: StateFlow<LocationBiomeState> = _locationBiome.asStateFlow()

    private val _firestoreError = MutableStateFlow<String?>(null)
    val firestoreError: StateFlow<String?> = _firestoreError.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = if (isGuestMode || firestoreRepo == null) {
        guestStore.profile
    } else {
        firestoreRepo.observeUserProfile()
            .catch { e ->
                if (e is CancellationException) throw e
                _firestoreError.value = e.localizedMessage
                emit(null)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)
    }

    val albumPhotos: StateFlow<List<AlbumPhoto>> = if (isGuestMode || firestoreRepo == null) {
        guestStore.photos
    } else {
        firestoreRepo.observeAlbumPhotos()
            .catch { e ->
                if (e is CancellationException) throw e
                _firestoreError.value = e.localizedMessage
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    }

    val unlockedAvatars: StateFlow<List<UnlockedAvatar>> = if (isGuestMode || firestoreRepo == null) {
        guestStore.avatars
    } else {
        firestoreRepo.observeUnlockedAvatars()
            .catch { e ->
                if (e is CancellationException) throw e
                _firestoreError.value = e.localizedMessage
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    }

    val forumPosts: StateFlow<List<ForumPost>> = if (isGuestMode || firestoreRepo == null) {
        guestStore.posts
    } else {
        firestoreRepo.observeForumPosts()
            .catch { e ->
                if (e is CancellationException) throw e
                _firestoreError.value = e.localizedMessage
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    }

    val weeklyLeaderboard: StateFlow<List<WeeklyExplorerScore>> = forumPosts
        .map { posts -> computeWeeklyLeaderboard(posts) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val recommendedSpots: StateFlow<List<RecommendedSpot>> = if (isGuestMode || firestoreRepo == null) {
        guestStore.spots
    } else {
        firestoreRepo.observeRecommendedSpots()
            .catch { e ->
                if (e is CancellationException) throw e
                _firestoreError.value = e.localizedMessage
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    }

    private val _votedSpotIds = MutableStateFlow<Set<String>>(emptySet())
    val votedSpotIds: StateFlow<Set<String>> = _votedSpotIds.asStateFlow()

    private val _activeComments = MutableStateFlow<List<ForumComment>>(emptyList())
    val activeComments: StateFlow<List<ForumComment>> = _activeComments.asStateFlow()
    private var commentsJob: Job? = null

    private val _likedPostIds = MutableStateFlow<Set<String>>(emptySet())
    val likedPostIds: StateFlow<Set<String>> = _likedPostIds.asStateFlow()

    private val _identificationState = MutableStateFlow<IdentificationUiState>(IdentificationUiState.Idle)
    val identificationState: StateFlow<IdentificationUiState> = _identificationState.asStateFlow()

    private val _audioIdentificationState = MutableStateFlow<AudioIdentificationUiState>(AudioIdentificationUiState.Idle)
    val audioIdentificationState: StateFlow<AudioIdentificationUiState> = _audioIdentificationState.asStateFlow()

    private val _showOfflineSheet = MutableStateFlow(false)
    val showOfflineSheet: StateFlow<Boolean> = _showOfflineSheet.asStateFlow()

    private val _showProUpgradeSheet = MutableStateFlow(false)
    val showProUpgradeSheet: StateFlow<Boolean> = _showProUpgradeSheet.asStateFlow()

    private val _proLimitSpeciesName = MutableStateFlow<String?>(null)
    val proLimitSpeciesName: StateFlow<String?> = _proLimitSpeciesName.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = catalogRepo.getAllSpecies()
            _allSpecies.value = loaded
            offlineManager.refreshStatuses(loaded)
        }
        if (!isGuestMode && firestoreRepo != null) {
            viewModelScope.launch {
                firestoreRepo.ensureUserProfile()
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun setZoneFilter(zone: ChileanZone?) {
        _filterState.value = _filterState.value.copy(
            selectedZone = zone,
            selectedSubzone = null
        )
    }

    fun setSubzoneFilter(subzone: String?) {
        _filterState.value = _filterState.value.copy(selectedSubzone = subzone)
    }

    fun setRarityFilter(rarity: BirdRarity?) {
        _filterState.value = _filterState.value.copy(selectedRarity = rarity)
    }

    fun setSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun refreshLocationBiome() {
        viewModelScope.launch {
            val detected = locationManager.detectCurrentBiome()
            if (detected != null) {
                _locationBiome.value = detected
                _snackbarMessage.value = "Bioma actualizado por GPS: ${detected.biome.labelEs}"
            } else {
                _snackbarMessage.value = "No se pudo obtener ubicación GPS; usando selector activo."
            }
        }
    }

    fun setManualBiome(biome: BiomeStyle) {
        val current = _locationBiome.value
        val suggestedZone = when (biome) {
            BiomeStyle.PLAYA -> current.zone
            BiomeStyle.BOSQUE -> ChileanZone.SUR
            BiomeStyle.MONTANA -> ChileanZone.NORTE
            BiomeStyle.RURAL, BiomeStyle.URBANO -> ChileanZone.CENTRO
        }
        _locationBiome.value = current.copy(
            biome = biome,
            zone = suggestedZone,
            placeLabel = "Entorno ${biome.labelEs} · Chile",
            isManualOverride = true
        )
    }

    suspend fun resolveSpeciesPhoto(scientificName: String): String? =
        mediaRepo.getBirdPhotoUrl(scientificName)

    fun analyzeBirdBitmap(bitmap: Bitmap) {
        val peakHz = micTelemetry.value.peakHz
        val locationLabel = _locationBiome.value.placeLabel
        viewModelScope.launch {
            _identificationState.value = IdentificationUiState.Analyzing(bitmap)
            val result = geminiIdentifier.identifyBird(
                bitmap = bitmap,
                audioPeakHz = peakHz,
                locationHint = locationLabel
            )
            result.fold(
                onSuccess = { idRes ->
                    val matched = if (idRes.isBirdDetected) {
                        catalogRepo.findBestMatch(
                            idRes.matchedSpeciesId,
                            idRes.scientificName,
                            idRes.commonNameEs
                        )
                    } else null
                    val webPhoto = if (idRes.isBirdDetected) {
                        mediaRepo.getBirdPhotoUrl(matched?.scientificName ?: idRes.scientificName)
                    } else null
                    _identificationState.value = IdentificationUiState.Success(
                        bitmap = bitmap,
                        result = idRes,
                        matchedSpecies = matched,
                        webPhotoUrl = webPhoto
                    )
                },
                onFailure = { err ->
                    _identificationState.value = IdentificationUiState.Error(
                        message = err.localizedMessage ?: "Error al identificar el ave con IA.",
                        bitmap = bitmap
                    )
                }
            )
        }
    }

    fun resetIdentification() {
        _identificationState.value = IdentificationUiState.Idle
    }

    fun startLiveSongRecording() {
        _audioIdentificationState.value = AudioIdentificationUiState.Recording(elapsedSec = 0, maxSec = 8)
        micAnalyzer.startClipRecording(maxSeconds = 8) { wavBytes, peakHz ->
            if (wavBytes == null || wavBytes.size < 4096) {
                _audioIdentificationState.value = AudioIdentificationUiState.Error(
                    "Grabación muy breve. Graba al menos 1–2 segundos del canto."
                )
            } else {
                analyzeAudioClip(wavBytes, peakHz)
            }
        }
    }

    fun stopAndAnalyzeLiveSong() {
        micAnalyzer.stopClipAndAnalyze()
    }

    private fun analyzeAudioClip(wavBytes: ByteArray, peakHz: Int) {
        val loc = _locationBiome.value
        viewModelScope.launch {
            _audioIdentificationState.value = AudioIdentificationUiState.AnalyzingAudio
            geminiIdentifier.identifyBirdFromAudio(
                wavBytes = wavBytes,
                peakHz = peakHz,
                zoneLabel = loc.zone.label,
                biomeLabel = loc.biome.labelEs
            ).fold(
                onSuccess = { res ->
                    _audioIdentificationState.value = AudioIdentificationUiState.Success(res)
                },
                onFailure = { err ->
                    _audioIdentificationState.value = AudioIdentificationUiState.Error(
                        err.localizedMessage ?: "No se pudo analizar el audio con IA."
                    )
                }
            )
        }
    }

    fun resetAudioIdentification() {
        micAnalyzer.stop()
        _audioIdentificationState.value = AudioIdentificationUiState.Idle
    }

    fun openOfflineSheet() {
        offlineManager.refreshStatuses(_allSpecies.value)
        _showOfflineSheet.value = true
    }

    fun dismissOfflineSheet() {
        _showOfflineSheet.value = false
    }

    fun downloadOfflineZone(zone: ChileanZone) {
        offlineManager.downloadZonePack(zone, _allSpecies.value)
        _snackbarMessage.value = "Descargando fotografías de ${zone.label} para terreno sin señal..."
    }

    fun clearOfflineZone(zone: ChileanZone) {
        offlineManager.clearZonePack(zone, _allSpecies.value)
        _snackbarMessage.value = "Caché offline de ${zone.label} liberada."
    }

    fun saveCaptureForOfflineQueue(bitmap: Bitmap) {
        val loc = _locationBiome.value
        val today = SimpleDateFormat("dd MMM yyyy", Locale("es", "CL")).format(Date())
        val cam = "${android.os.Build.MANUFACTURER.orEmpty()} ${android.os.Build.MODEL.orEmpty()}".trim()
            .ifBlank { "Cámara Android" }
        viewModelScope.launch {
            val saved = offlineManager.queueCaptureForOffline(
                bitmap = bitmap,
                capturedDate = today,
                locationLabel = loc.placeLabel,
                cameraDevice = cam,
                gearNotes = "Captura guardada sin señal",
                audioPeakHz = micTelemetry.value.peakHz
            )
            if (saved != null) {
                _identificationState.value = IdentificationUiState.Idle
                _snackbarMessage.value = "Foto guardada en cola offline. Podrás identificarla al recuperar señal."
            } else {
                _snackbarMessage.value = "No se pudo guardar la captura en la cola local."
            }
        }
    }

    fun processQueuedCapture(capture: OfflineQueuedCapture) {
        val bmp = offlineManager.loadQueuedBitmap(capture)
        if (bmp == null) {
            offlineManager.removeQueuedCapture(capture.id)
            _snackbarMessage.value = "El archivo de captura ya no está disponible."
            return
        }
        offlineManager.removeQueuedCapture(capture.id)
        _showOfflineSheet.value = false
        analyzeBirdBitmap(bmp)
    }

    fun deleteQueuedCapture(id: String) {
        offlineManager.removeQueuedCapture(id)
    }

    fun shareAlbumPhotoCard(photo: AlbumPhoto) {
        viewModelScope.launch {
            runCatching {
                ShareableCardRenderer.shareAlbumPhotoCard(getApplication(), photo)
            }.onFailure {
                _snackbarMessage.value = "No se pudo generar la tarjeta compartible."
            }
        }
    }

    fun shareSuccessBirdCard(
        state: IdentificationUiState.Success,
        capturedDate: String,
        locationLabel: String,
        cameraDevice: String,
        gearNotes: String
    ) {
        viewModelScope.launch {
            runCatching {
                ShareableCardRenderer.shareBitmapCard(
                    context = getApplication(),
                    bitmap = state.bitmap,
                    commonName = state.result.commonNameEs,
                    scientificName = state.result.scientificName,
                    zone = state.result.zone,
                    rarity = state.result.rarity,
                    capturedDate = capturedDate,
                    locationLabel = locationLabel,
                    cameraDevice = cameraDevice,
                    gearNotes = gearNotes
                )
            }.onFailure {
                _snackbarMessage.value = "No se pudo exportar la tarjeta compartible."
            }
        }
    }

    private fun computeWeeklyLeaderboard(posts: List<ForumPost>): List<WeeklyExplorerScore> {
        val sevenDaysAgoSec = (System.currentTimeMillis() / 1000L) - 7L * 86_400L
        val recent = posts.filter { post ->
            val sec = post.createdAt?.seconds
            sec == null || sec >= sevenDaysAgoSec
        }
        return recent
            .groupBy { it.authorId.ifBlank { it.authorName } }
            .map { (key, authorPosts) ->
                val latest = authorPosts.first()
                val sightings = authorPosts.size
                val distinctSpecies = authorPosts
                    .map { it.speciesName.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .size
                    .coerceAtLeast(1)
                val likes = authorPosts.sumOf { it.likesCount.toInt().coerceAtLeast(0) }
                val points = sightings * 10 + distinctSpecies * 15 + likes * 3
                val title = when {
                    distinctSpecies >= 4 || points >= 90 -> "Guía Austral"
                    sightings >= 3 || points >= 50 -> "Observador Destacado"
                    likes >= 3 -> "Fotógrafo de Campo"
                    else -> "Explorador Activo"
                }
                WeeklyExplorerScore(
                    authorId = key,
                    authorName = latest.authorName.ifBlank { "Observador Chileno" },
                    authorAvatarUrl = latest.authorAvatarUrl,
                    sightingsCount = sightings,
                    distinctSpeciesCount = distinctSpecies,
                    likesReceived = likes,
                    scorePoints = points,
                    explorerTitle = title
                )
            }
            .sortedByDescending { it.scorePoints }
            .take(5)
    }

    fun maxPhotosAllowedPerSpecies(): Int =
        if (userProfile.value?.planTier == "pro_trial") 50 else 5

    fun countPhotosForSpecies(speciesId: String): Int =
        albumPhotos.value.count { it.speciesId == speciesId }

    fun saveIdentifiedBirdToAlbum(
        state: IdentificationUiState.Success,
        userNotes: String,
        capturedDate: String,
        locationLabel: String,
        cameraDevice: String,
        gearNotes: String
    ) {
        val res = state.result
        if (!res.isBirdDetected) {
            _snackbarMessage.value = "No se detectó un ave clara en la imagen."
            return
        }
        val speciesId = state.matchedSpecies?.id ?: res.matchedSpeciesId
        val existingCount = countPhotosForSpecies(speciesId)
        val limit = maxPhotosAllowedPerSpecies()
        if (existingCount >= limit) {
            _proLimitSpeciesName.value = res.commonNameEs
            _showProUpgradeSheet.value = true
            return
        }

        viewModelScope.launch {
            val thumbBase64 = GeminiBirdIdentifier.encodeThumbnailBase64(state.bitmap)
            val avatarUrl = state.webPhotoUrl
                ?: mediaRepo.getBirdPhotoUrl(res.scientificName)
                ?: ""
            val loc = _locationBiome.value
            val photo = AlbumPhoto(
                userId = userId,
                speciesId = speciesId,
                commonName = res.commonNameEs,
                scientificName = res.scientificName,
                zone = res.zone,
                subzone = res.subzone,
                biome = loc.biome.id,
                rarity = res.rarity.id,
                slotIndex = (existingCount + 1).toLong(),
                confidence = res.confidence.toLong(),
                notes = userNotes.ifBlank { res.plumageNotes }.take(400),
                thumbnailBase64 = thumbBase64,
                rewardAvatarUrl = avatarUrl,
                audioPeakHz = micTelemetry.value.peakHz.toLong(),
                locationLabel = locationLabel.ifBlank { loc.placeLabel }.take(120),
                capturedDate = capturedDate.take(40),
                cameraDevice = cameraDevice.take(80),
                gearNotes = gearNotes.take(120)
            )

            if (isGuestMode || firestoreRepo == null) {
                val unlocked = guestStore.savePhotoAndUnlockAvatar(photo, avatarUrl)
                _snackbarMessage.value = if (unlocked) {
                    "¡${res.commonNameEs} guardado localmente (${existingCount + 1}/$limit) y avatar desbloqueado!"
                } else {
                    "Foto ${existingCount + 1}/$limit de ${res.commonNameEs} guardada en modo invitado."
                }
                _identificationState.value = IdentificationUiState.Idle
            } else {
                firestoreRepo.saveAlbumPhoto(photo, avatarUrl).fold(
                    onSuccess = { unlockedNewAvatar ->
                        _snackbarMessage.value = if (unlockedNewAvatar) {
                            "¡${res.commonNameEs} guardado (${existingCount + 1}/$limit) y avatar desbloqueado!"
                        } else {
                            "Foto ${existingCount + 1}/$limit de ${res.commonNameEs} guardada en tu álbum."
                        }
                        _identificationState.value = IdentificationUiState.Idle
                    },
                    onFailure = { err ->
                        _snackbarMessage.value = "No se pudo guardar: ${err.localizedMessage}"
                    }
                )
            }
        }
    }

    fun deletePhoto(photoId: String) {
        if (isGuestMode || firestoreRepo == null) {
            guestStore.deletePhoto(photoId)
            _snackbarMessage.value = "Fotografía eliminada del álbum local."
            return
        }
        viewModelScope.launch {
            firestoreRepo.deleteAlbumPhoto(photoId).onSuccess {
                _snackbarMessage.value = "Fotografía eliminada del álbum."
            }
        }
    }

    fun equipAvatar(avatar: UnlockedAvatar) {
        if (isGuestMode || firestoreRepo == null) {
            guestStore.equipAvatar(avatar.avatarUrl, avatar.commonName)
            _snackbarMessage.value = "Avatar equipado: ${avatar.commonName}"
            return
        }
        viewModelScope.launch {
            firestoreRepo.equipAvatar(avatar.avatarUrl, avatar.commonName).fold(
                onSuccess = {
                    _snackbarMessage.value = "Avatar equipado: ${avatar.commonName}"
                },
                onFailure = { err ->
                    _snackbarMessage.value = "Error al equipar avatar: ${err.localizedMessage}"
                }
            )
        }
    }

    fun openProSheet(speciesName: String? = null) {
        _proLimitSpeciesName.value = speciesName
        _showProUpgradeSheet.value = true
    }

    fun dismissProSheet() {
        _showProUpgradeSheet.value = false
    }

    fun activateProTrial() {
        if (isGuestMode || firestoreRepo == null) {
            guestStore.activateProTrial()
            _showProUpgradeSheet.value = false
            _snackbarMessage.value = "¡Modo Explorador Pro activado localmente! Hasta 50 fotos/especie."
            return
        }
        viewModelScope.launch {
            firestoreRepo.activateProTrial().fold(
                onSuccess = {
                    _showProUpgradeSheet.value = false
                    _snackbarMessage.value = "¡Plan Explorador Pro activado! Ahora puedes guardar hasta 50 fotos por especie."
                },
                onFailure = { err ->
                    _snackbarMessage.value = "No se pudo activar el plan: ${err.localizedMessage}"
                }
            )
        }
    }

    fun createForumPost(
        speciesName: String,
        zone: ChileanZone,
        category: String,
        title: String,
        body: String,
        bitmap: Bitmap? = null,
        locationHint: String = ""
    ) {
        val base64 = bitmap?.let { GeminiBirdIdentifier.encodeThumbnailBase64(it) }.orEmpty()
        val resolvedLocation = locationHint.ifBlank { _locationBiome.value.placeLabel }
        val repo = firestoreRepo
        if (isGuestMode || repo == null) {
            guestStore.createPost(
                speciesName = speciesName,
                zone = zone.label,
                category = category,
                title = title,
                body = body,
                photoBase64 = base64,
                locationHint = resolvedLocation
            )
            _snackbarMessage.value = "Registro guardado en tu bitácora local."
            return
        }
        val profile = userProfile.value
        val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
            ?: runCatching { Firebase.auth.currentUser?.displayName }.getOrNull()
            ?: "Observador Chileno"
        val avatarUrl = profile?.activeAvatarUrl.orEmpty()
        viewModelScope.launch {
            repo.createForumPost(
                authorName = displayName,
                authorAvatarUrl = avatarUrl,
                speciesName = speciesName,
                zone = zone.label,
                category = category,
                title = title,
                body = body,
                photoBase64 = base64,
                locationHint = resolvedLocation
            ).fold(
                onSuccess = {
                    _snackbarMessage.value = "Publicación compartida en el foro."
                },
                onFailure = { err ->
                    _snackbarMessage.value = "Error al publicar: ${err.localizedMessage}"
                }
            )
        }
    }

    fun toggleLikePost(postId: String) {
        val alreadyLiked = _likedPostIds.value.contains(postId)
        val newSet = if (alreadyLiked) _likedPostIds.value - postId else _likedPostIds.value + postId
        _likedPostIds.value = newSet
        val repo = firestoreRepo
        if (isGuestMode || repo == null) {
            guestStore.toggleLikePost(postId, increment = !alreadyLiked)
            return
        }
        viewModelScope.launch {
            repo.toggleLikePost(postId, increment = !alreadyLiked)
        }
    }

    fun observeCommentsForPost(postId: String) {
        val repo = firestoreRepo
        if (isGuestMode || repo == null) {
            commentsJob?.cancel()
            commentsJob = null
            _activeComments.value = guestStore.commentsForPost(postId)
            return
        }
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            repo.observeForumComments(postId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(emptyList())
                }
                .collect { comments ->
                    _activeComments.value = comments
                }
        }
    }

    fun clearObservedComments() {
        commentsJob?.cancel()
        commentsJob = null
        _activeComments.value = emptyList()
    }

    fun addComment(postId: String, text: String) {
        val repo = firestoreRepo
        if (isGuestMode || repo == null) {
            _activeComments.value = guestStore.addComment(postId, text)
            return
        }
        val profile = userProfile.value
        val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
            ?: runCatching { Firebase.auth.currentUser?.displayName }.getOrNull()
            ?: "Observador Chileno"
        val avatarUrl = profile?.activeAvatarUrl.orEmpty()
        viewModelScope.launch {
            repo.addForumComment(
                postId = postId,
                authorName = displayName,
                authorAvatarUrl = avatarUrl,
                text = text
            ).onFailure { err ->
                _snackbarMessage.value = "No se pudo comentar: ${err.localizedMessage}"
            }
        }
    }

    fun createRecommendedSpot(spot: RecommendedSpot) {
        if (!spot.safetyConfirmed || !spot.isPublicAccess) {
            _snackbarMessage.value = "Debes confirmar seguridad y acceso público antes de recomendar el punto."
            return
        }
        val profile = userProfile.value
        val authorName = profile?.displayName?.takeIf { it.isNotBlank() }
            ?: (if (!isGuestMode) runCatching { Firebase.auth.currentUser?.displayName }.getOrNull() else null)
            ?: "Observador Chileno"

        if (isGuestMode || firestoreRepo == null) {
            guestStore.saveSpot(spot.copy(authorName = authorName))
            _snackbarMessage.value = "Punto seguro '${spot.name}' guardado en el mapa local."
            return
        }

        viewModelScope.launch {
            firestoreRepo.createRecommendedSpot(spot.copy(authorName = authorName)).fold(
                onSuccess = {
                    _snackbarMessage.value = "¡Punto seguro '${spot.name}' recomendado en el mapa comunitario!"
                },
                onFailure = { err ->
                    _snackbarMessage.value = "No se pudo guardar el punto: ${err.localizedMessage}"
                }
            )
        }
    }

    fun toggleVoteSpot(spotId: String) {
        val alreadyVoted = _votedSpotIds.value.contains(spotId)
        _votedSpotIds.value = if (alreadyVoted) _votedSpotIds.value - spotId else _votedSpotIds.value + spotId
        if (isGuestMode || firestoreRepo == null) {
            guestStore.toggleVoteSpot(spotId, increment = !alreadyVoted)
            return
        }
        viewModelScope.launch {
            firestoreRepo.toggleVoteSpot(spotId, increment = !alreadyVoted)
        }
    }

    override fun onCleared() {
        super.onCleared()
        songPlayer.stop()
        micAnalyzer.stop()
    }

    class Factory(
        private val application: Application,
        private val userId: String,
        private val isGuestMode: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AvesViewModel(application, userId, isGuestMode) as T
        }
    }
}
