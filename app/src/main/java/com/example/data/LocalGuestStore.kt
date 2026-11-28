package com.example.data

import android.content.Context
import com.example.model.AlbumPhoto
import com.example.model.ForumComment
import com.example.model.ForumPost
import com.example.model.RecommendedSpot
import com.example.model.UnlockedAvatar
import com.example.model.UserProfile
import com.google.firebase.Timestamp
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

    private val _posts = MutableStateFlow(loadPosts())
    val posts: StateFlow<List<ForumPost>> = _posts.asStateFlow()

    private val _commentsByPost = MutableStateFlow(loadComments())

    fun commentsForPost(postId: String): List<ForumComment> =
        _commentsByPost.value[postId].orEmpty()

    fun createPost(
        speciesName: String,
        zone: String,
        category: String,
        title: String,
        body: String,
        photoBase64: String,
        locationHint: String
    ) {
        val currentProfile = _profile.value
        val newPost = ForumPost(
            id = UUID.randomUUID().toString(),
            authorId = "guest_local",
            authorName = currentProfile.displayName.ifBlank { "Mi Bitácora" },
            authorAvatarUrl = currentProfile.activeAvatarUrl,
            speciesName = speciesName.trim().take(100),
            zone = zone,
            category = category,
            title = title.trim().take(120),
            body = body.trim().take(1500),
            photoBase64 = photoBase64,
            locationHint = locationHint.trim().take(120),
            visibility = "local",
            likesCount = 0L,
            commentsCount = 0L,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        val updated = listOf(newPost) + _posts.value
        _posts.value = updated
        persistPosts(updated)
    }

    fun toggleLikePost(postId: String, increment: Boolean) {
        val updated = _posts.value.map { post ->
            if (post.id == postId) {
                post.copy(likesCount = (post.likesCount + if (increment) 1L else -1L).coerceAtLeast(0L))
            } else post
        }
        _posts.value = updated
        persistPosts(updated)
    }

    fun addComment(postId: String, text: String): List<ForumComment> {
        val currentProfile = _profile.value
        val comment = ForumComment(
            id = UUID.randomUUID().toString(),
            postId = postId,
            authorId = "guest_local",
            authorName = currentProfile.displayName.ifBlank { "Mi Bitácora" },
            authorAvatarUrl = currentProfile.activeAvatarUrl,
            text = text.trim().take(500),
            visibility = "local",
            createdAt = Timestamp.now()
        )
        val map = _commentsByPost.value.toMutableMap()
        val listForPost = map[postId].orEmpty() + comment
        map[postId] = listForPost
        _commentsByPost.value = map
        persistComments(map)

        val updatedPosts = _posts.value.map { post ->
            if (post.id == postId) {
                post.copy(commentsCount = listForPost.size.toLong())
            } else post
        }
        _posts.value = updatedPosts
        persistPosts(updatedPosts)
        return listForPost
    }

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
        val saved = spot.copy(id = id, authorId = "guest_local", authorName = "Mi Bitácora")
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

    private fun loadPosts(): List<ForumPost> {
        val raw = prefs.getString("guest_posts", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                val ts = Timestamp(java.util.Date(o.optLong("createdMillis", System.currentTimeMillis())))
                ForumPost(
                    id = o.optString("id"),
                    authorId = "guest_local",
                    authorName = o.optString("authorName", "Mi Bitácora"),
                    authorAvatarUrl = o.optString("authorAvatarUrl", ""),
                    speciesName = o.optString("speciesName", ""),
                    zone = o.optString("zone", "Zona Centro"),
                    category = o.optString("category", "Avistamiento"),
                    title = o.optString("title", ""),
                    body = o.optString("body", ""),
                    photoBase64 = o.optString("photoBase64", ""),
                    locationHint = o.optString("locationHint", ""),
                    visibility = "local",
                    likesCount = o.optLong("likesCount", 0L),
                    commentsCount = o.optLong("commentsCount", 0L),
                    createdAt = ts,
                    updatedAt = ts
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun persistPosts(list: List<ForumPost>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("authorName", p.authorName)
                put("authorAvatarUrl", p.authorAvatarUrl)
                put("speciesName", p.speciesName)
                put("zone", p.zone)
                put("category", p.category)
                put("title", p.title)
                put("body", p.body)
                put("photoBase64", p.photoBase64)
                put("locationHint", p.locationHint)
                put("likesCount", p.likesCount)
                put("commentsCount", p.commentsCount)
                put("createdMillis", p.createdAt?.toDate()?.time ?: System.currentTimeMillis())
            })
        }
        prefs.edit().putString("guest_posts", arr.toString()).apply()
    }

    private fun loadComments(): Map<String, List<ForumComment>> {
        val raw = prefs.getString("guest_comments", null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, List<ForumComment>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val postId = keys.next()
                val arr = obj.getJSONArray(postId)
                val list = (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    val ts = Timestamp(java.util.Date(o.optLong("createdMillis", System.currentTimeMillis())))
                    ForumComment(
                        id = o.optString("id"),
                        postId = postId,
                        authorId = "guest_local",
                        authorName = o.optString("authorName", "Mi Bitácora"),
                        authorAvatarUrl = o.optString("authorAvatarUrl", ""),
                        text = o.optString("text", ""),
                        visibility = "local",
                        createdAt = ts
                    )
                }
                result[postId] = list
            }
            result
        }.getOrElse { emptyMap() }
    }

    private fun persistComments(map: Map<String, List<ForumComment>>) {
        val root = JSONObject()
        map.forEach { (postId, list) ->
            val arr = JSONArray()
            list.forEach { c ->
                arr.put(JSONObject().apply {
                    put("id", c.id)
                    put("authorName", c.authorName)
                    put("authorAvatarUrl", c.authorAvatarUrl)
                    put("text", c.text)
                    put("createdMillis", c.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                })
            }
            root.put(postId, arr)
        }
        prefs.edit().putString("guest_comments", root.toString()).apply()
    }
}
