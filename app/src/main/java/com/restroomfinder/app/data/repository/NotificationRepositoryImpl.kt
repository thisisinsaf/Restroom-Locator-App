package com.restroomfinder.app.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.domain.model.AppNotification
import com.restroomfinder.app.domain.model.NotificationCategory
import com.restroomfinder.app.domain.model.NotificationType
import com.restroomfinder.app.domain.repository.NotificationRepository
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : NotificationRepository {

    private fun itemsRef(uid: String) =
        firestore.collection("notifications").document(uid).collection("items")

    override fun observePersonalNotifications(uid: String): Flow<List<AppNotification>> =
        observeByCategory(uid, NotificationCategory.PERSONAL)

    override fun observeReviewerTaskNotifications(uid: String): Flow<List<AppNotification>> =
        observeByCategory(uid, NotificationCategory.REVIEW_TASK)

    private fun observeByCategory(
        uid: String,
        category: NotificationCategory
    ): Flow<List<AppNotification>> = callbackFlow {
        if (uid.isBlank() || uid.startsWith("dev_")) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }

        val registration = itemsRef(uid)
            .whereEqualTo("category", category.wireValue)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot.documents.map { it.toAppNotification(uid) }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    override fun observeUnreadCount(uid: String, isReviewer: Boolean): Flow<Int> = callbackFlow {
        if (uid.isBlank() || uid.startsWith("dev_")) {
            trySend(0)
            awaitClose {}
            return@callbackFlow
        }

        val registration = itemsRef(uid)
            .whereEqualTo("read", false)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(0)
                    return@addSnapshotListener
                }
                val count = if (isReviewer) {
                    snapshot.size()
                } else {
                    snapshot.documents.count {
                        it.getString("category") != NotificationCategory.REVIEW_TASK.wireValue
                    }
                }
                trySend(count)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun markAsRead(uid: String, notificationId: String): AppResult<Unit> {
        if (uid.isBlank() || uid.startsWith("dev_")) return AppResult.Success(Unit)
        return try {
            itemsRef(uid).document(notificationId).update("read", true).await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    override suspend fun markAllAsRead(uid: String): AppResult<Unit> {
        if (uid.isBlank() || uid.startsWith("dev_")) return AppResult.Success(Unit)
        return try {
            val unreadDocs = itemsRef(uid).whereEqualTo("read", false).get().await()
            if (unreadDocs.isEmpty) return AppResult.Success(Unit)
            val batch = firestore.batch()
            unreadDocs.documents.forEach { doc ->
                batch.update(doc.reference, "read", true)
            }
            batch.commit().await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    private fun DocumentSnapshot.toAppNotification(uid: String): AppNotification = AppNotification(
        id = id,
        userId = uid,
        category = NotificationCategory.fromWire(getString("category")),
        type = NotificationType.fromWire(getString("type")),
        title = getString("title").orEmpty(),
        body = getString("body").orEmpty(),
        locationId = getString("locationId"),
        read = getBoolean("read") ?: false,
        createdAt = getLong("createdAt") ?: 0L
    )
}
