package com.restroomfinder.app

import app.cash.turbine.test
import com.restroomfinder.app.domain.model.AppNotification
import com.restroomfinder.app.domain.model.NotificationCategory
import com.restroomfinder.app.domain.model.NotificationType
import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.domain.repository.NotificationRepository
import com.restroomfinder.app.domain.repository.ThemePreferencesRepository
import com.restroomfinder.app.domain.repository.UserRepository
import com.restroomfinder.app.ui.MainViewModel
import com.restroomfinder.app.ui.notifications.AlertsTab
import com.restroomfinder.app.ui.notifications.NotificationsViewModel
import com.restroomfinder.app.util.AppResult
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase8NotificationsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeNotificationRepository : NotificationRepository {
        val items = MutableStateFlow<List<AppNotification>>(emptyList())

        fun push(notif: AppNotification) {
            items.value = listOf(notif) + items.value
        }

        override fun observePersonalNotifications(uid: String): Flow<List<AppNotification>> =
            items.map { list -> list.filter { it.userId == uid && it.category == NotificationCategory.PERSONAL } }

        override fun observeReviewerTaskNotifications(uid: String): Flow<List<AppNotification>> =
            items.map { list -> list.filter { it.userId == uid && it.category == NotificationCategory.REVIEW_TASK } }

        override fun observeUnreadCount(uid: String, isReviewer: Boolean): Flow<Int> =
            items.map { list ->
                list.count {
                    it.userId == uid && !it.read && (isReviewer || it.category == NotificationCategory.PERSONAL)
                }
            }

        override suspend fun markAsRead(uid: String, notificationId: String): AppResult<Unit> {
            items.value = items.value.map { if (it.id == notificationId) it.copy(read = true) else it }
            return AppResult.Success(Unit)
        }

        override suspend fun markAllAsRead(uid: String): AppResult<Unit> {
            items.value = items.value.map { if (it.userId == uid) it.copy(read = true) else it }
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun `Unread badge increments on new submissions and approval or rejection notices and decrements on read`() = runTest {
        val reviewer = User(uid = "rev_1", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)
        val notifRepo = FakeNotificationRepository()
        val authRepo = mockk<AuthRepository>(relaxed = true) {
            io.mockk.every { sessionState } returns flowOf(SessionState.Authenticated(reviewer))
        }
        val themeRepo = mockk<ThemePreferencesRepository>(relaxed = true) {
            io.mockk.every { themePreference } returns flowOf(ThemePreference.SYSTEM)
        }

        val mainVm = MainViewModel(themeRepo, authRepo, notifRepo, mockk<UserRepository>(relaxed = true))
        val notifVm = NotificationsViewModel(notifRepo)
        notifVm.bindUser(reviewer.uid, isReviewer = true)

        mainVm.unreadAlertsCount.test {
            assertEquals(0, awaitItem())

            // New pending submission arrives for reviewer
            notifRepo.push(
                AppNotification(
                    id = "n1",
                    userId = reviewer.uid,
                    category = NotificationCategory.REVIEW_TASK,
                    type = NotificationType.PENDING_REVIEW,
                    title = "New pending location",
                    body = "Gulshan Park needs review",
                    locationId = "loc_1",
                    read = false
                )
            )
            assertEquals(1, awaitItem())

            // Personal rejection notification with reasons arrives
            notifRepo.push(
                AppNotification(
                    id = "n2",
                    userId = reviewer.uid,
                    category = NotificationCategory.PERSONAL,
                    type = NotificationType.LOCATION_REJECTED,
                    title = "Your location was rejected",
                    body = "Reasons: duplicate: Already mapped 30m away",
                    locationId = "loc_2",
                    read = false
                )
            )
            assertEquals(2, awaitItem())

            // Tapping n1 marks it read -> badge decrements to 1
            notifVm.markAsRead(reviewer.uid, "n1")
            assertEquals(1, awaitItem())

            // Mark all read -> badge reaches 0
            notifVm.markAllAsRead(reviewer.uid)
            assertEquals(0, awaitItem())

            cancelAndIgnoreRemainingEvents()
        }

        notifVm.uiState.test {
            val state = awaitItem()
            assertEquals(AlertsTab.REVIEW_TASKS, state.selectedTab)
            assertEquals(1, state.reviewTasks.size)
            assertEquals(1, state.personalNotifications.size)
            assertTrue(state.personalNotifications.first().body.contains("duplicate"))
            cancelAndIgnoreRemainingEvents()
        }
    }
}
