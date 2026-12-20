package com.restroomfinder.app.data.repository

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.restroomfinder.app.BuildConfig
import com.restroomfinder.app.data.local.LocalDevAuthStore
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.data.remote.FirestoreUserMapper
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.repository.UserRepository
import com.restroomfinder.app.util.AppResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val localDevAuthStore: LocalDevAuthStore
) : UserRepository {

    private val isLocalDevAllowed: Boolean
        get() = BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR

    private fun isLocalDevUid(uid: String): Boolean =
        isLocalDevAllowed && uid.startsWith("dev_")

    override fun observeUserProfile(uid: String): Flow<User?> {
        if (isLocalDevUid(uid)) {
            return localDevAuthStore.observeDevUser(uid)
        }
        return callbackFlow {
            val registration = firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null || !snapshot.exists()) {
                        val fbUser = firebaseAuth.currentUser
                        if (fbUser != null && fbUser.uid == uid) {
                            trySend(FirestoreUserMapper.fallbackFromFirebaseUser(fbUser))
                        } else {
                            trySend(null)
                        }
                    } else {
                        trySend(FirestoreUserMapper.fromDocument(snapshot, firebaseAuth.currentUser))
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    override fun observeUserContributions(uid: String): Flow<List<RestroomLocation>> {
        if (isLocalDevUid(uid)) {
            return callbackFlow {
                trySend(emptyList())
                awaitClose {}
            }
        }
        return callbackFlow {
            // NOTE: No server-side orderBy here. Combining whereEqualTo("submittedBy") with
            // orderBy("createdAt") requires a composite Firestore index. Without it, the listener
            // first emits the locally cached list and then the server rejects the query
            // (FAILED_PRECONDITION), which previously flipped the UI to "No contributions yet".
            // Sorting client-side avoids the index requirement entirely.
            var hasDeliveredSnapshot = false
            val registration = firestore
                .collection("locations")
                .whereEqualTo("submittedBy", uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        // Keep showing the last good list instead of wiping it on a transient error.
                        if (!hasDeliveredSnapshot) {
                            hasDeliveredSnapshot = true
                            trySend(emptyList())
                        }
                        return@addSnapshotListener
                    }
                    hasDeliveredSnapshot = true
                    val list = snapshot.documents.map { doc ->
                        val accList = (doc.get("accessibility") as? List<*>)
                            ?.mapNotNull { it?.toString()?.let(AccessibilityFeature::fromWire) }
                            ?.toSet()
                            ?: emptySet()
                        RestroomLocation(
                            id = doc.id,
                            name = doc.getString("name").orEmpty(),
                            region = doc.getString("region").orEmpty(),
                            category = doc.getString("category").orEmpty(),
                            gender = GenderType.fromWire(doc.getString("gender")),
                            accessibility = accList,
                            status = LocationStatus.fromWire(doc.getString("status")),
                            submittedBy = doc.getString("submittedBy").orEmpty(),
                            avgRating = doc.getDouble("avgRating") ?: 0.0,
                            ratingCount = (doc.getLong("ratingCount") ?: 0L).toInt(),
                            createdAt = doc.getLong("createdAt") ?: 0L
                        )
                    }.sortedByDescending { it.createdAt }
                    trySend(list)
                }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun updateProfile(uid: String, name: String): AppResult<Unit> {
        val trimmedName = name.trim()
        if (isLocalDevUid(uid)) {
            return localDevAuthStore.updateUserProfile(uid, trimmedName)
        }
        return try {
            val now = System.currentTimeMillis()
            firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(uid)
                .update(
                    mapOf(
                        "name" to trimmedName,
                        "updatedAt" to now
                    )
                )
                .await()

            firebaseAuth.currentUser?.takeIf { it.uid == uid }?.let { fbUser ->
                val updates = UserProfileChangeRequest.Builder()
                    .setDisplayName(trimmedName)
                    .build()
                runCatching { fbUser.updateProfile(updates).await() }
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    override suspend fun uploadAvatar(
        uid: String,
        compressedImageBytes: ByteArray,
        mimeType: String
    ): AppResult<String> {
        if (isLocalDevUid(uid)) {
            return saveLocalDevAvatar(uid, compressedImageBytes)
        }
        return try {
            val ref = storage.reference.child("avatars/$uid/avatar.jpg")
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .build()
            ref.putBytes(compressedImageBytes, metadata).await()
            val downloadUrl = ref.downloadUrl.await().toString()

            firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(uid)
                .update(
                    mapOf(
                        "avatarUrl" to downloadUrl,
                        "updatedAt" to System.currentTimeMillis()
                    )
                )
                .await()

            AppResult.Success(downloadUrl)
        } catch (t: Throwable) {
            if (isLocalDevAllowed && AuthErrorMapper.isNetworkOrConnectionError(t)) {
                saveLocalDevAvatar(uid, compressedImageBytes)
            } else {
                AppResult.Error(AuthErrorMapper.mapLoginException(t))
            }
        }
    }

    override suspend fun removeAvatar(uid: String): AppResult<Unit> {
        if (isLocalDevUid(uid)) {
            File(context.filesDir, "dev_avatar_$uid.jpg").delete()
            return localDevAuthStore.updateAvatarUrl(uid, null)
        }
        return try {
            runCatching { storage.reference.child("avatars/$uid/avatar.jpg").delete().await() }
            firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(uid)
                .update(
                    mapOf(
                        "avatarUrl" to null,
                        "updatedAt" to System.currentTimeMillis()
                    )
                )
                .await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    override suspend fun updateFcmToken(uid: String, token: String): AppResult<Unit> {
        if (isLocalDevUid(uid)) return AppResult.Success(Unit)
        return try {
            firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(uid)
                .update(
                    mapOf(
                        "fcmToken" to token,
                        "updatedAt" to System.currentTimeMillis()
                    )
                )
                .await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    private suspend fun saveLocalDevAvatar(uid: String, bytes: ByteArray): AppResult<String> {
        return try {
            val file = File(context.filesDir, "dev_avatar_${uid}_${System.currentTimeMillis()}.jpg")
            file.writeBytes(bytes)
            val uriString = file.toURI().toString()
            localDevAuthStore.updateAvatarUrl(uid, uriString)
            AppResult.Success(uriString)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)
        }
    }
}
