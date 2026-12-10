package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CustomFilter
import com.example.model.FilterSpec
import com.example.model.PhotoPost
import com.example.model.PostComment
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class KromaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch." }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = (user.displayName?.trim().takeUnless { it.isNullOrBlank() }
                    ?: "Kroma Creator").take(50)
                val emailPrefix = user.email?.substringBefore("@")
                    ?.replace(Regex("[^a-zA-Z0-9_.]"), "")
                    ?.lowercase()
                    .orEmpty()
                val safeHandle = (emailPrefix.ifBlank { "kroma_${uid.take(6).lowercase()}" })
                    .take(32)
                val photoUrl = user.photoUrl?.toString()?.take(500)?.takeIf { it.isNotBlank() }

                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "handle" to safeHandle,
                    "bio" to "Creating color stories on Kroma",
                    "photoUrl" to photoUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile stream." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        handle: String,
        bio: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanName = displayName.trim().take(50)
            val cleanHandle = handle.trim().removePrefix("@").replace(Regex("\\s+"), "_").take(32)
            val cleanBio = bio.trim().take(160)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            require(cleanHandle.isNotEmpty()) { "Handle cannot be empty." }

            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "bio" to cleanBio,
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

    fun observePublicFeed(): Flow<List<PhotoPost>> = flow {
        val uid = requireUserId()
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PhotoPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeUserPosts(userId: String): Flow<List<PhotoPost>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user posts query." }
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PhotoPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeLikedPostIds(userId: String): Flow<Set<String>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user likes query." }
        val path = "users/$uid/likedPosts"
        emitAll(
            db.collection("users").document(uid).collection("likedPosts")
                .snapshots()
                .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeCustomFilters(userId: String): Flow<List<CustomFilter>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user customFilters query." }
        val path = "users/$uid/customFilters"
        emitAll(
            db.collection("users").document(uid).collection("customFilters")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomFilter::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveCustomFilter(
        userId: String,
        spec: FilterSpec,
        existingId: String? = null
    ): Result<Unit> {
        val path = "users/$userId/customFilters/${existingId ?: "new"}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanName = spec.name.trim().take(32)
            require(cleanName.isNotEmpty()) { "Filter preset name is required." }

            val brightness = spec.brightness.toDouble().coerceIn(-1.0, 1.0)
            val contrast = spec.contrast.toDouble().coerceIn(0.5, 2.0)
            val saturation = spec.saturation.toDouble().coerceIn(0.0, 2.0)
            val warmth = spec.warmth.toDouble().coerceIn(-1.0, 1.0)
            val tint = spec.tint.toDouble().coerceIn(-1.0, 1.0)
            val fade = spec.fade.toDouble().coerceIn(0.0, 1.0)
            val vignette = spec.vignette.toDouble().coerceIn(0.0, 1.0)

            val collection = db.collection("users").document(uid).collection("customFilters")
            if (existingId.isNullOrBlank()) {
                val docRef = collection.document()
                val payload = mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "brightness" to brightness,
                    "contrast" to contrast,
                    "saturation" to saturation,
                    "warmth" to warmth,
                    "tint" to tint,
                    "fade" to fade,
                    "vignette" to vignette,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                collection.document(existingId).update(
                    mapOf(
                        "name" to cleanName,
                        "brightness" to brightness,
                        "contrast" to contrast,
                        "saturation" to saturation,
                        "warmth" to warmth,
                        "tint" to tint,
                        "fade" to fade,
                        "vignette" to vignette,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomFilter(userId: String, filterId: String): Result<Unit> {
        val path = "users/$userId/customFilters/$filterId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(filterId.isNotBlank()) { "Filter ID cannot be blank." }
            db.collection("users").document(uid)
                .collection("customFilters").document(filterId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createPost(
        imageBase64: String,
        caption: String,
        filterSpec: FilterSpec,
        visibility: String,
        profile: UserProfile?
    ): Result<String> {
        val docRef = db.collection("posts").document()
        val path = docRef.path
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val cleanBase64 = imageBase64.trim()
            require(cleanBase64.length in 10..600_000) { "Photo payload size out of bounds." }

            val authorName = (profile?.displayName?.takeIf { it.isNotBlank() }
                ?: user?.displayName?.takeIf { it.isNotBlank() }
                ?: "Kroma Creator").trim().take(50)
            val authorHandle = (profile?.handle?.takeIf { it.isNotBlank() }
                ?: user?.email?.substringBefore("@")?.replace(Regex("[^a-zA-Z0-9_.]"), "")?.lowercase()
                ?: "kroma_${uid.take(6).lowercase()}").trim().take(32)
            val authorPhotoUrl = (profile?.photoUrl ?: user?.photoUrl?.toString())
                ?.take(500)
                ?.takeIf { it.isNotBlank() }
            val cleanCaption = caption.trim().take(300)
            val cleanFilterName = filterSpec.name.trim().ifBlank { "Custom" }.take(40)
            val cleanSummary = filterSpec.summary().take(80)
            val safeVisibility = if (visibility == "private") "private" else "public"

            val payload = mapOf(
                "userId" to uid,
                "authorName" to authorName,
                "authorHandle" to authorHandle,
                "authorPhotoUrl" to authorPhotoUrl,
                "imageBase64" to cleanBase64,
                "caption" to cleanCaption,
                "filterName" to cleanFilterName,
                "filterSummary" to cleanSummary,
                "brightness" to filterSpec.brightness.toDouble().coerceIn(-1.0, 1.0),
                "contrast" to filterSpec.contrast.toDouble().coerceIn(0.5, 2.0),
                "saturation" to filterSpec.saturation.toDouble().coerceIn(0.0, 2.0),
                "warmth" to filterSpec.warmth.toDouble().coerceIn(-1.0, 1.0),
                "tint" to filterSpec.tint.toDouble().coerceIn(-1.0, 1.0),
                "fade" to filterSpec.fade.toDouble().coerceIn(0.0, 1.0),
                "vignette" to filterSpec.vignette.toDouble().coerceIn(0.0, 1.0),
                "visibility" to safeVisibility,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePostCaptionAndVisibility(
        postId: String,
        caption: String,
        visibility: String
    ): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            require(postId.isNotBlank()) { "Post ID cannot be blank." }
            val safeVisibility = if (visibility == "private") "private" else "public"
            db.collection("posts").document(postId).update(
                mapOf(
                    "caption" to caption.trim().take(300),
                    "visibility" to safeVisibility,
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

    suspend fun deletePost(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            require(postId.isNotBlank()) { "Post ID cannot be blank." }
            db.collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(postId: String, currentlyLiked: Boolean): Result<Unit> {
        val path = "posts/$postId"
        return try {
            val uid = requireUserId()
            require(postId.isNotBlank()) { "Post ID cannot be blank." }
            val postRef = db.collection("posts").document(postId)
            val likeRef = db.collection("users").document(uid)
                .collection("likedPosts").document(postId)

            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "postId" to postId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeComments(
        postId: String,
        postVisibility: String,
        postOwnerId: String
    ): Flow<List<PostComment>> = flow {
        val uid = requireUserId()
        require(postId.isNotBlank()) { "Post ID cannot be blank." }
        val path = "posts/$postId/comments"
        val collectionRef = db.collection("posts").document(postId).collection("comments")
        val query = if (postVisibility == "public") {
            collectionRef.whereEqualTo("postVisibility", "public")
        } else {
            check(postOwnerId == uid) { "Cannot read private post comments." }
            collectionRef.whereEqualTo("postOwnerId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PostComment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun addComment(
        post: PhotoPost,
        text: String,
        profile: UserProfile?
    ): Result<Unit> {
        val path = "posts/${post.id}/comments"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val cleanText = text.trim().take(280)
            require(post.id.isNotBlank()) { "Post ID cannot be blank." }
            require(cleanText.isNotEmpty()) { "Comment cannot be empty." }

            val authorName = (profile?.displayName?.takeIf { it.isNotBlank() }
                ?: user?.displayName?.takeIf { it.isNotBlank() }
                ?: "Kroma Creator").trim().take(50)
            val authorHandle = (profile?.handle?.takeIf { it.isNotBlank() }
                ?: user?.email?.substringBefore("@")?.replace(Regex("[^a-zA-Z0-9_.]"), "")?.lowercase()
                ?: "kroma_${uid.take(6).lowercase()}").trim().take(32)
            val authorPhotoUrl = (profile?.photoUrl ?: user?.photoUrl?.toString())
                ?.take(500)
                ?.takeIf { it.isNotBlank() }

            val postRef = db.collection("posts").document(post.id)
            val commentRef = postRef.collection("comments").document()
            val commentPayload = mapOf(
                "postId" to post.id,
                "userId" to uid,
                "postOwnerId" to post.userId,
                "postVisibility" to (if (post.visibility == "private") "private" else "public"),
                "authorName" to authorName,
                "authorHandle" to authorHandle,
                "authorPhotoUrl" to authorPhotoUrl,
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(commentRef, commentPayload)
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> {
        val path = "posts/$postId/comments/$commentId"
        return try {
            requireUserId()
            require(postId.isNotBlank() && commentId.isNotBlank()) { "IDs cannot be blank." }
            val postRef = db.collection("posts").document(postId)
            val commentRef = postRef.collection("comments").document(commentId)

            val batch = db.batch()
            batch.delete(commentRef)
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        uid: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
