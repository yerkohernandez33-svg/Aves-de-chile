package com.example.data

import android.content.Context
import com.example.model.AlbumPhoto
import com.example.model.RecommendedSpot
import com.example.model.UnlockedAvatar
import com.example.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LocalGuestStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "aves_guest_store_v1",
        Context.MODE_PRIVATE
    )

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private val _photos = MutableStateFlow(loadPhotos())
    val photos: StateFlow<List<AlbumPhoto>> = _photos.asStateFlow()

    private val _avatars = MutableStateFlow(loadAvatars())
    val avatars: StateFlow<List<UnlockedAvatar>> = _avatars.asStateFlow()

    private val _spots = MutableStateFlow(loadSpots())
    val spots: StateFlow<List<RecommendedSpot>> = _spots.asStateFlow()

    fun savePhotoAndUnlockAvatar(photo: AlbumPhoto, avatarUrl: String): Boolean {
        val current = _photos.value.toMutableList()
        val id = photo.id.ifBlank { UUID.randomUUID().toString() }
        val saved = photo.copy(id = id, userId = "guest_local")
        current.add(0, saved)
        _photos.value = current
        persistPhotos(current)

        val currentAvatars = _avatars.value.toMutableList()
        val alreadyHas = currentAvatars.any { it.speciesId == saved.speciesId }
        val newlyUnlocked = !alreadyHas && avatarUrl.isNotBlank()
        if (newlyUnlocked) {
            currentAvatars.add(
                0,
                UnlockedAvatar(
                    id = saved.speciesId,
                    userId = "guest_local",
                    speciesId = saved.speciesId,
                    commonName = saved.commonName,
                    scientificName = saved.scientificName,
                    rarity = saved.rarity,
                    avatarUrl = avatarUrl
                )
            )
            _avatars.value = currentAvatars
            persistAvatars(currentAvatars)
        }

        val updatedProfile = _profile.value.copy(
            totalPhotosCount = current.size.toLong(),
            unlockedAvatarsCount = currentAvatars.size.toLong()
        )
        _profile.value = updatedProfile
        persistProfile(updatedProfile)
        return newlyUnlocked
    }

    fun deletePhoto(photoId: String) {
        val updated = _photos.value.filterNot { it.id == photoId }
        _photos.value = updated
        persistPhotos(updated)
        val updatedProfile = _profile.value.copy(totalPhotosCount = updated.size.toLong())
        _profile.value = updatedProfile
        persistProfile(updatedProfile)
    }

    fun equipAvatar(avatarUrl: String, speciesName: String) {
        val updated = _profile.value.copy(
            activeAvatarUrl = avatarUrl,
            activeAvatarSpecies = speciesName
        )
        _profile.value = updated
        persistProfile(updated)
    }

    fun activateProTrial() {
        val updated = _profile.value.copy(planTier = "pro_trial")
        _profile.value = updated
        persistProfile(updated)
    }

    fun saveSpot(spot: RecommendedSpot) {
        val id = spot.id.ifBlank { UUID.randomUUID().toString() }
        val saved = spot.copy(id = id, authorId = "guest_local", authorName = "Explorador Invitado")
        val updated = listOf(saved) + _spots.value
        _spots.value = updated
        persistSpots(updated)
    }

    fun toggleVoteSpot(spotId: String, increment: Boolean) {
        val updated = _spots.value.map { s ->
            if (s.id == spotId) {
                s.copy(votesCount = (s.votesCount + if (increment) 1L else -1L).coerceAtLeast(0L))
            } else s
        }
        _spots.value = updated
        persistSpots(updated)
    }

    private fun loadProfile(): UserProfile {
        val raw = prefs.getString("guest_profile", null)
            ?: return UserProfile(
                id = "guest_local",
                userId = "guest_local",
                displayName = "Explorador Invitado",
                planTier = "free"
            )
        return runCatching {
            val j = JSONObject(raw)
            UserProfile(
                id = "guest_local",
                userId = "guest_local",
                displayName = j.optString("displayName", "Explorador Invitado"),
                planTier = j.optString("planTier", "free"),
                activeAvatarUrl = j.optString("activeAvatarUrl", ""),
                activeAvatarSpecies = j.optString("activeAvatarSpecies", ""),
                unlockedAvatarsCount = j.optLong("unlockedAvatarsCount", 0L),
                totalPhotosCount = j.optLong("totalPhotosCount", 0L)
            )
        }.getOrElse {
            UserProfile(id = "guest_local", userId = "guest_local", displayName = "Explorador Invitado")
        }
    }

    private fun persistProfile(profile: UserProfile) {
        val j = JSONObject().apply {
            put("displayName", profile.displayName)
            put("planTier", profile.planTier)
            put("activeAvatarUrl", profile.activeAvatarUrl)
            put("activeAvatarSpecies", profile.activeAvatarSpecies)
            put("unlockedAvatarsCount", profile.unlockedAvatarsCount)
            put("totalPhotosCount", profile.totalPhotosCount)
        }
        prefs.edit().putString("guest_profile", j.toString()).apply()
    }

    private fun loadPhotos(): List<AlbumPhoto> {
        val raw = prefs.getString("guest_photos", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                AlbumPhoto(
                    id = o.optString("id"),
                    userId = "guest_local",
                    speciesId = o.optString("speciesId"),
                    commonName = o.optString("commonName"),
                    scientificName = o.optString("scientificName"),
                    zone = o.optString("zone", "Zona Centro"),
                    subzone = o.optString("subzone", "Valles"),
                    biome = o.optString("biome", "RURAL"),
                    rarity = o.optString("rarity", "COMUN"),
                    slotIndex = o.optLong("slotIndex", 1L),
                    confidence = o.optLong("confidence", 90L),
                    notes = o.optString("notes", ""),
                    thumbnailBase64 = o.optString("thumbnailBase64", ""),
                    rewardAvatarUrl = o.optString("rewardAvatarUrl", ""),
                    audioPeakHz = o.optLong("audioPeakHz", 0L),
                    locationLabel = o.optString("locationLabel", ""),
                    capturedDate = o.optString("capturedDate", ""),
                    cameraDevice = o.optString("cameraDevice", ""),
                    gearNotes = o.optString("gearNotes", "")
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun persistPhotos(list: List<AlbumPhoto>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("speciesId", p.speciesId)
                put("commonName", p.commonName)
                put("scientificName", p.scientificName)
                put("zone", p.zone)
                put("subzone", p.subzone)
                put("biome", p.biome)
                put("rarity", p.rarity)
                put("slotIndex", p.slotIndex)
                put("confidence", p.confidence)
                put("notes", p.notes)
                put("thumbnailBase64", p.thumbnailBase64)
                put("rewardAvatarUrl", p.rewardAvatarUrl)
                put("audioPeakHz", p.audioPeakHz)
                put("locationLabel", p.locationLabel)
                put("capturedDate", p.capturedDate)
                put("cameraDevice", p.cameraDevice)
                put("gearNotes", p.gearNotes)
            })
        }
        prefs.edit().putString("guest_photos", arr.toString()).apply()
    }

    private fun loadAvatars(): List<UnlockedAvatar> {
        val raw = prefs.getString("guest_avatars", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                UnlockedAvatar(
                    id = o.optString("speciesId"),
                    userId = "guest_local",
                    speciesId = o.optString("speciesId"),
                    commonName = o.optString("commonName"),
                    scientificName = o.optString("scientificName"),
                    rarity = o.optString("rarity", "COMUN"),
                    avatarUrl = o.optString("avatarUrl", "")
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun persistAvatars(list: List<UnlockedAvatar>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("speciesId", a.speciesId)
                put("commonName", a.commonName)
                put("scientificName", a.scientificName)
                put("rarity", a.rarity)
                put("avatarUrl", a.avatarUrl)
            })
        }
        prefs.edit().putString("guest_avatars", arr.toString()).apply()
    }

    private fun loadSpots(): List<RecommendedSpot> {
        val raw = prefs.getString("guest_spots", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                RecommendedSpot(
                    id = o.optString("id"),
                    authorId = "guest_local",
                    authorName = o.optString("authorName", "Explorador Invitado"),
                    name = o.optString("name"),
                    zone = o.optString("zone", "Zona Centro"),
                    subzone = o.optString("subzone", "Valles"),
                    regionName = o.optString("regionName", ""),
                    latitude = o.optDouble("latitude", -33.4489),
                    longitude = o.optDouble("longitude", -70.6693),
                    description = o.optString("description", ""),
                    targetBirds = o.optString("targetBirds", ""),
                    accessibilityLevel = o.optString("accessibilityLevel", "Sendero plano / Familiar"),
                    safetyNotes = o.optString("safetyNotes", ""),
                    safetyConfirmed = true,
                    isPublicAccess = true,
                    hasParking = o.optBoolean("hasParking", false),
                    hasRestrooms = o.optBoolean("hasRestrooms", false),
                    votesCount = o.optLong("votesCount", 0L)
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun persistSpots(list: List<RecommendedSpot>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("authorName", s.authorName)
                put("name", s.name)
                put("zone", s.zone)
                put("subzone", s.subzone)
                put("regionName", s.regionName)
                put("latitude", s.latitude)
                put("longitude", s.longitude)
                put("description", s.description)
                put("targetBirds", s.targetBirds)
                put("accessibilityLevel", s.accessibilityLevel)
                put("safetyNotes", s.safetyNotes)
                put("hasParking", s.hasParking)
                put("hasRestrooms", s.hasRestrooms)
                put("votesCount", s.votesCount)
            })
        }
        prefs.edit().putString("guest_spots", arr.toString()).apply()
    }
}
