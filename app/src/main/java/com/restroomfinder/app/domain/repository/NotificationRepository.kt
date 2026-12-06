package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.AppNotification
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    fun observePersonalNotifications(uid: String): Flow<List<AppNotification>>
    fun observeReviewerTaskNotifications(uid: String): Flow<List<AppNotification>>
    fun observeUnreadCount(uid: String, isReviewer: Boolean): Flow<Int>
    suspend fun markAsRead(uid: String, notificationId: String): AppResult<Unit>
    suspend fun markAllAsRead(uid: String): AppResult<Unit>
}
