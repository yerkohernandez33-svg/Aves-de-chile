package com.example.firebase

import android.content.Context
import com.example.R
import com.example.model.AlbumPhoto
import com.example.model.ForumComment
import com.example.model.ForumPost
import com.example.model.RecommendedSpot
import com.example.model.UnlockedAvatar
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Debes iniciar sesión con Google para continuar.")
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sin sesión"))
        val docRef = db.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val rawName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                    ?: auth.currentUser?.email?.substringBefore('@')
                    ?: "Explorador Chileno"
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to rawName.take(60),
                    "planTier" to "free",
                    "unlockedAvatarsCount" to 0L,
                    "totalPhotosCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java)
                    } else null
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeAlbumPhotos(): Flow<List<AlbumPhoto>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/album_photos"
        emitAll(
            db.collection("users").document(uid).collection("album_photos")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AlbumPhoto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeUnlockedAvatars(): Flow<List<UnlockedAvatar>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/unlocked_avatars"
        emitAll(
            db.collection("users").document(uid).collection("unlocked_avatars")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UnlockedAvatar::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeForumPosts(): Flow<List<ForumPost>> = flow {
        val uid = requireUserId()
        val path = "forum_posts"
        emitAll(
            db.collection("forum_posts")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ForumPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeForumComments(postId: String): Flow<List<ForumComment>> = flow {
        val uid = requireUserId()
        val cleanPostId = sanitizeId(postId)
        val path = "forum_posts/$cleanPostId/comments"
        emitAll(
            db.collection("forum_posts").document(cleanPostId).collection("comments")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ForumComment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveAlbumPhoto(
        photo: AlbumPhoto,
        avatarUrlForUnlock: String
    ): Result<Boolean> {
        var path = "users/unknown/album_photos"
        return try {
            val uid = requireUserId()
            ensureUserProfile()
            val cleanSpeciesId = sanitizeId(photo.speciesId)
            val photoId = UUID.randomUUID().toString()
            val userRef = db.collection("users").document(uid)
            val photoRef = userRef.collection("album_photos").document(photoId)
            path = photoRef.path

            val safeZone = if (photo.zone in listOf("Zona Norte", "Zona Centro", "Zona Sur")) {
                photo.zone
            } else "Zona Centro"
            val safeBiome = if (photo.biome in listOf("URBANO", "RURAL", "MONTANA", "PLAYA", "BOSQUE")) {
                photo.biome
            } else "RURAL"
            val safeRarity = if (photo.rarity in listOf("COMUN", "MODERADA", "DIFICIL", "RARA", "MITICA")) {
                photo.rarity
            } else "COMUN"

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "speciesId" to cleanSpeciesId,
                "commonName" to photo.commonName.ifBlank { "Ave de Chile" }.take(100),
                "scientificName" to photo.scientificName.ifBlank { "Aves" }.take(120),
                "zone" to safeZone,
                "subzone" to photo.subzone.ifBlank { "Valles" }.take(60),
                "biome" to safeBiome,
                "rarity" to safeRarity,
                "slotIndex" to photo.slotIndex.coerceIn(1L, 50L),
                "confidence" to photo.confidence.coerceIn(0L, 100L),
                "notes" to photo.notes.take(400),
                "thumbnailBase64" to photo.thumbnailBase64.take(150_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarUrlForUnlock.isNotBlank()) {
                payload["rewardAvatarUrl"] = avatarUrlForUnlock.take(500)
            }
            if (photo.audioPeakHz > 0L) {
                payload["audioPeakHz"] = photo.audioPeakHz.coerceIn(0L, 20_000L)
            }
            if (photo.locationLabel.isNotBlank()) {
                payload["locationLabel"] = photo.locationLabel.take(120)
            }
            if (photo.capturedDate.isNotBlank()) {
                payload["capturedDate"] = photo.capturedDate.take(40)
            }
            if (photo.cameraDevice.isNotBlank()) {
                payload["cameraDevice"] = photo.cameraDevice.take(80)
            }
            if (photo.gearNotes.isNotBlank()) {
                payload["gearNotes"] = photo.gearNotes.take(120)
            }

            photoRef.set(payload).await()

            var newlyUnlocked = false
            val validAvatarUrl = avatarUrlForUnlock.takeIf { it.isNotBlank() }
                ?: "https://es.wikipedia.org/wiki/${photo.scientificName.replace(" ", "_")}"
            val avatarRef = userRef.collection("unlocked_avatars").document(cleanSpeciesId)
            val existingAvatar = avatarRef.get().await()
            if (!existingAvatar.exists()) {
                val avatarPayload = mapOf(
                    "userId" to uid,
                    "speciesId" to cleanSpeciesId,
                    "commonName" to photo.commonName.ifBlank { "Ave de Chile" }.take(100),
                    "scientificName" to photo.scientificName.ifBlank { "Aves" }.take(120),
                    "rarity" to safeRarity,
                    "avatarUrl" to validAvatarUrl.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                avatarRef.set(avatarPayload).await()
                newlyUnlocked = true
            }

            val profileUpdate = mutableMapOf<String, Any>(
                "totalPhotosCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newlyUnlocked) {
                profileUpdate["unlockedAvatarsCount"] = FieldValue.increment(1L)
            }
            userRef.update(profileUpdate).await()

            Result.success(newlyUnlocked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAlbumPhoto(photoId: String): Result<Unit> {
        var path = "users/unknown/album_photos/$photoId"
        return try {
            val uid = requireUserId()
            val cleanId = sanitizeId(photoId)
            val userRef = db.collection("users").document(uid)
            val docRef = userRef.collection("album_photos").document(cleanId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun equipAvatar(avatarUrl: String, speciesName: String): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            ensureUserProfile()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "activeAvatarUrl" to avatarUrl.take(500),
                    "activeAvatarSpecies" to speciesName.take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun activateProTrial(): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            ensureUserProfile()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "planTier" to "pro_trial",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createForumPost(
        authorName: String,
        authorAvatarUrl: String,
        speciesName: String,
        zone: String,
        category: String,
        title: String,
        body: String,
        photoBase64: String = "",
        locationHint: String = ""
    ): Result<Unit> {
        val postId = UUID.randomUUID().toString()
        val docRef = db.collection("forum_posts").document(postId)
        return try {
            val uid = requireUserId()
            val safeZone = if (zone in listOf("Zona Norte", "Zona Centro", "Zona Sur")) zone else "Zona Centro"
            val safeCategory = if (category in listOf("Avistamiento", "Consejo de campo", "Experiencia")) category else "Avistamiento"
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to authorName.ifBlank { "Observador" }.take(60),
                "speciesName" to speciesName.ifBlank { "Ave silvestre" }.take(100),
                "zone" to safeZone,
                "category" to safeCategory,
                "title" to title.trim().take(120),
                "body" to body.trim().take(1500),
                "visibility" to "public",
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (authorAvatarUrl.isNotBlank()) payload["authorAvatarUrl"] = authorAvatarUrl.take(500)
            if (photoBase64.isNotBlank()) payload["photoBase64"] = photoBase64.take(150_000)
            if (locationHint.isNotBlank()) payload["locationHint"] = locationHint.take(120)
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleLikePost(postId: String, increment: Boolean): Result<Unit> {
        val cleanId = sanitizeId(postId)
        val docRef = db.collection("forum_posts").document(cleanId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "likesCount" to FieldValue.increment(if (increment) 1L else -1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addForumComment(
        postId: String,
        authorName: String,
        authorAvatarUrl: String,
        text: String
    ): Result<Unit> {
        val cleanPostId = sanitizeId(postId)
        val commentId = UUID.randomUUID().toString()
        val postRef = db.collection("forum_posts").document(cleanPostId)
        val commentRef = postRef.collection("comments").document(commentId)
        return try {
            val uid = requireUserId()
            val payload = mutableMapOf<String, Any>(
                "postId" to cleanPostId,
                "authorId" to uid,
                "authorName" to authorName.ifBlank { "Observador" }.take(60),
                "text" to text.trim().take(500),
                "visibility" to "public",
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (authorAvatarUrl.isNotBlank()) payload["authorAvatarUrl"] = authorAvatarUrl.take(500)
            commentRef.set(payload).await()
            postRef.update(
                mapOf(
                    "commentsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, commentRef.path)
            Result.failure(e)
        }
    }

    fun observeRecommendedSpots(): Flow<List<RecommendedSpot>> = flow {
        val uid = requireUserId()
        val path = "sighting_spots"
        emitAll(
            db.collection("sighting_spots")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RecommendedSpot::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.votesCount }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createRecommendedSpot(spot: RecommendedSpot): Result<Unit> {
        val spotId = UUID.randomUUID().toString()
        val docRef = db.collection("sighting_spots").document(spotId)
        return try {
            val uid = requireUserId()
            val safeZone = if (spot.zone in listOf("Zona Norte", "Zona Centro", "Zona Sur")) spot.zone else "Zona Centro"
            val validAccess = listOf(
                "Acceso universal",
                "Sendero plano / Familiar",
                "Baja dificultad / Mirador",
                "Auto hasta el punto"
            )
            val safeAccess = if (spot.accessibilityLevel in validAccess) spot.accessibilityLevel else "Sendero plano / Familiar"
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to spot.authorName.ifBlank { "Observador Chileno" }.take(60),
                "name" to spot.name.trim().take(80),
                "zone" to safeZone,
                "subzone" to spot.subzone.ifBlank { "Valles" }.take(60),
                "latitude" to spot.latitude.coerceIn(-56.5, -17.5),
                "longitude" to spot.longitude.coerceIn(-81.5, -66.5),
                "description" to spot.description.trim().take(600),
                "accessibilityLevel" to safeAccess,
                "safetyNotes" to spot.safetyNotes.trim().take(300),
                "safetyConfirmed" to spot.safetyConfirmed,
                "isPublicAccess" to spot.isPublicAccess,
                "hasParking" to spot.hasParking,
                "hasRestrooms" to spot.hasRestrooms,
                "visibility" to "public",
                "votesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (spot.regionName.isNotBlank()) payload["regionName"] = spot.regionName.trim().take(80)
            if (spot.targetBirds.isNotBlank()) payload["targetBirds"] = spot.targetBirds.trim().take(200)
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleVoteSpot(spotId: String, increment: Boolean): Result<Unit> {
        val cleanId = sanitizeId(spotId)
        val docRef = db.collection("sighting_spots").document(cleanId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "votesCount" to FieldValue.increment(if (increment) 1L else -1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
