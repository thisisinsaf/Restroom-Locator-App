package com.restroomfinder.app.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.domain.model.AppNotification
import com.restroomfinder.app.domain.repository.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AlertsTab {
    REVIEW_TASKS,
    PERSONAL
}

data class NotificationsUiState(
    val isLoading: Boolean = true,
    val selectedTab: AlertsTab = AlertsTab.PERSONAL,
    val reviewTasks: List<AppNotification> = emptyList(),
    val personalNotifications: List<AppNotification> = emptyList(),
    val isReviewer: Boolean = false
) {
    val unreadReviewCount: Int get() = reviewTasks.count { !it.read }
    val unreadPersonalCount: Int get() = personalNotifications.count { !it.read }
    val hasAnyUnread: Boolean get() = (isReviewer && unreadReviewCount > 0) || unreadPersonalCount > 0
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository
) : ViewModel() {

    private val userContext = MutableStateFlow<Pair<String, Boolean>>("" to false)
    private val selectedTab = MutableStateFlow(AlertsTab.PERSONAL)

    val uiState: StateFlow<NotificationsUiState> =
        combine(
            userContext.flatMapLatest { (uid, isRev) ->
                if (uid.isBlank() || !isRev) flowOf(emptyList())
                else notificationRepository.observeReviewerTaskNotifications(uid)
            },
            userContext.flatMapLatest { (uid, _) ->
                if (uid.isBlank()) flowOf(emptyList())
                else notificationRepository.observePersonalNotifications(uid)
            },
            selectedTab,
            userContext
        ) { reviewTasks, personal, tab, (_, isRev) ->
            val effectiveTab = if (!isRev && tab == AlertsTab.REVIEW_TASKS) AlertsTab.PERSONAL else tab
            NotificationsUiState(
                isLoading = false,
                selectedTab = effectiveTab,
                reviewTasks = reviewTasks,
                personalNotifications = personal,
                isReviewer = isRev
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = NotificationsUiState(isLoading = true)
        )

    fun bindUser(uid: String, isReviewer: Boolean) {
        val current = userContext.value
        if (current.first == uid && current.second == isReviewer) return
        userContext.value = uid to isReviewer
        if (isReviewer && current.first.isBlank()) {
            selectedTab.value = AlertsTab.REVIEW_TASKS
        }
    }

    fun selectTab(tab: AlertsTab) {
        selectedTab.value = tab
    }

    fun markAsRead(uid: String, notificationId: String) {
        viewModelScope.launch {
            notificationRepository.markAsRead(uid, notificationId)
        }
    }

    fun markAllAsRead(uid: String) {
        viewModelScope.launch {
            notificationRepository.markAllAsRead(uid)
        }
    }
}
