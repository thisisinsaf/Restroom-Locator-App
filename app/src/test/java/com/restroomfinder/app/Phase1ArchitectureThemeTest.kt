package com.restroomfinder.app

import app.cash.turbine.test
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationStatus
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
import com.restroomfinder.app.util.AppResult
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase1ArchitectureThemeTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeThemePreferencesRepository(
        initial: ThemePreference = ThemePreference.SYSTEM
    ) : ThemePreferencesRepository {
        private val state = MutableStateFlow(initial)
        override val themePreference: Flow<ThemePreference> = state

        override suspend fun setThemePreference(preference: ThemePreference) {
            state.value = preference
        }
    }

    private class StubAuthRepository : AuthRepository {
        private val state = MutableStateFlow<SessionState>(SessionState.Unauthenticated)
        override val sessionState: Flow<SessionState> = state
        override val currentUser: Flow<User?> = state.map { (it as? SessionState.Authenticated)?.user }
        override val isAuthenticated: Boolean get() = state.value is SessionState.Authenticated
        override val currentUserId: String? get() = (state.value as? SessionState.Authenticated)?.user?.uid
        override suspend fun login(email: String, password: String): AppResult<User> = AppResult.Error("stub")
        override suspend fun loginWithGoogle(idToken: String): AppResult<User> = AppResult.Error("stub")
        override suspend fun register(name: String, email: String, password: String): AppResult<User> = AppResult.Error("stub")
        override suspend fun sendPasswordResetEmail(email: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun sendEmailVerification(): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun continueAsGuest() { state.value = SessionState.Guest }
        override suspend fun logout() { state.value = SessionState.Unauthenticated }
    }

    @Test
    fun `MainViewModel updates theme preference and restores persisted value on restart`() = runTest {
        val repo = FakeThemePreferencesRepository()
        val authRepo = StubAuthRepository()
        val notifRepo = mockk<NotificationRepository>(relaxed = true)
        val userRepo = mockk<UserRepository>(relaxed = true)
        val viewModel = MainViewModel(repo, authRepo, notifRepo, userRepo)

        viewModel.themePreference.test {
            assertEquals(ThemePreference.SYSTEM, awaitItem())

            viewModel.setThemePreference(ThemePreference.DARK)
            assertEquals(ThemePreference.DARK, awaitItem())

            viewModel.setThemePreference(ThemePreference.LIGHT)
            assertEquals(ThemePreference.LIGHT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        // Simulate app restart with a fresh ViewModel reading from persisted storage
        val restartedViewModel = MainViewModel(repo, authRepo, notifRepo, userRepo)
        restartedViewModel.themePreference.test {
            assertEquals(ThemePreference.LIGHT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `RankLevel thresholds and reviewer access match specification`() {
        assertEquals(RankLevel.EXPLORER, RankLevel.fromPoints(0))
        assertEquals(RankLevel.CONTRIBUTOR, RankLevel.fromPoints(50))
        assertEquals(RankLevel.TRUSTED, RankLevel.fromPoints(200))
        assertEquals(RankLevel.GUARDIAN, RankLevel.fromPoints(500))

        assertEquals(0.5f, RankLevel.EXPLORER.progressToNext(25), 0.001f)
        assertEquals(1.0f, RankLevel.GUARDIAN.progressToNext(800), 0.001f)

        val standardUser = User(uid = "u1", points = 60, rank = RankLevel.CONTRIBUTOR, role = UserRole.USER)
        val trustedUser = User(uid = "u2", points = 220, rank = RankLevel.TRUSTED, role = UserRole.USER)
        val reviewerRoleUser = User(uid = "u3", points = 10, rank = RankLevel.EXPLORER, role = UserRole.REVIEWER)

        assertFalse(standardUser.canAccessReviewQueue)
        assertTrue(trustedUser.canAccessReviewQueue)
        assertTrue(reviewerRoleUser.canAccessReviewQueue)
    }

    @Test
    fun `Enum wire values parse safely with fallbacks`() {
        assertEquals(ThemePreference.DARK, ThemePreference.fromStorage("dark"))
        assertEquals(ThemePreference.SYSTEM, ThemePreference.fromStorage("unknown"))
        assertEquals(GenderType.FEMALE, GenderType.fromWire("FEMALE"))
        assertEquals(LocationStatus.APPROVED, LocationStatus.fromWire("approved"))
    }
}
