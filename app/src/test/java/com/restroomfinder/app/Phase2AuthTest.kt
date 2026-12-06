package com.restroomfinder.app

import app.cash.turbine.test
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.domain.repository.ThemePreferencesRepository
import com.restroomfinder.app.ui.MainViewModel
import com.restroomfinder.app.ui.auth.AuthViewModel
import com.restroomfinder.app.ui.navigation.RouteGuard
import com.restroomfinder.app.ui.navigation.Routes
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.AuthValidator
import com.restroomfinder.app.util.AuthValidator.ValidationError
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase2AuthTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeAuthRepository : AuthRepository {
        private val registeredUsers = mutableMapOf<String, Pair<String, User>>()
        private val session = MutableStateFlow<SessionState>(SessionState.Unauthenticated)
        var loginCalls = 0
            private set

        override val sessionState: Flow<SessionState> = session
        override val currentUser: Flow<User?> = session.map { (it as? SessionState.Authenticated)?.user }
        override val isAuthenticated: Boolean get() = session.value is SessionState.Authenticated
        override val currentUserId: String? get() = (session.value as? SessionState.Authenticated)?.user?.uid

        override suspend fun login(email: String, password: String): AppResult<User> {
            loginCalls++
            val entry = registeredUsers[email.trim().lowercase()]
                ?: return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)
            if (entry.first != password) {
                return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)
            }
            session.value = SessionState.Authenticated(entry.second)
            return AppResult.Success(entry.second)
        }

        override suspend fun register(name: String, email: String, password: String): AppResult<User> {
            val normalized = email.trim().lowercase()
            if (registeredUsers.containsKey(normalized)) {
                return AppResult.Error(AuthErrorMapper.REGISTRATION_CONFLICT_MESSAGE)
            }
            val user = User(
                uid = "uid_${registeredUsers.size + 1}",
                name = name.trim(),
                email = normalized,
                points = 0,
                rank = RankLevel.EXPLORER,
                role = UserRole.USER
            )
            registeredUsers[normalized] = password to user
            session.value = SessionState.Authenticated(user)
            return AppResult.Success(user)
        }

        override suspend fun sendPasswordResetEmail(email: String): AppResult<Unit> {
            // Never reveal whether email exists
            return AppResult.Success(Unit)
        }

        override suspend fun sendEmailVerification(): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun continueAsGuest() {
            session.value = SessionState.Guest
        }

        override suspend fun logout() {
            session.value = SessionState.Unauthenticated
        }
    }

    @Test
    fun `AuthValidator validates empty fields, email format, password length, and terms`() {
        assertEquals(ValidationError.NAME_REQUIRED, AuthValidator.validateName("   "))
        assertEquals(ValidationError.NAME_TOO_SHORT, AuthValidator.validateName("A"))
        assertNull(AuthValidator.validateName("Insaf Ali"))

        assertEquals(ValidationError.EMAIL_REQUIRED, AuthValidator.validateEmail(""))
        assertEquals(ValidationError.EMAIL_INVALID, AuthValidator.validateEmail("not-an-email"))
        assertNull(AuthValidator.validateEmail("user@example.com"))

        assertEquals(ValidationError.PASSWORD_REQUIRED, AuthValidator.validateRegistrationPassword(""))
        assertEquals(ValidationError.PASSWORD_TOO_SHORT, AuthValidator.validateRegistrationPassword("1234567"))
        assertNull(AuthValidator.validateRegistrationPassword("12345678"))

        assertEquals(
            ValidationError.PASSWORDS_DO_NOT_MATCH,
            AuthValidator.validateConfirmPassword("secret123", "secret999")
        )
        assertNull(AuthValidator.validateConfirmPassword("secret123", "secret123"))

        assertEquals(ValidationError.TERMS_NOT_ACCEPTED, AuthValidator.validateTerms(false))
        assertNull(AuthValidator.validateTerms(true))
    }

    @Test
    fun `AuthErrorMapper maps wrong password and unknown email to identical generic message without backend names`() {
        val unknownUserEx = mockk<FirebaseAuthInvalidUserException>(relaxed = true)
        val wrongPasswordEx = mockk<FirebaseAuthInvalidCredentialsException>(relaxed = true)
        val rawRuntimeEx = RuntimeException("FirebaseFirestoreException: PERMISSION_DENIED")

        val msgUnknown = AuthErrorMapper.mapLoginException(unknownUserEx)
        val msgWrongPass = AuthErrorMapper.mapLoginException(wrongPasswordEx)
        val msgUnexpected = AuthErrorMapper.mapLoginException(rawRuntimeEx)

        assertEquals("Incorrect email or password", msgUnknown)
        assertEquals(msgUnknown, msgWrongPass)
        assertEquals("Something went wrong, try again", msgUnexpected)

        listOf(msgUnknown, msgWrongPass, msgUnexpected).forEach { msg ->
            assertFalse(msg.contains("Firebase", ignoreCase = true))
            assertFalse(msg.contains("Firestore", ignoreCase = true))
            assertFalse(msg.contains("PERMISSION_DENIED", ignoreCase = true))
        }

        assertTrue(AuthErrorMapper.shouldSwallowPasswordResetError(unknownUserEx))
    }

    @Test
    fun `AuthViewModel blocks invalid login and returns identical error for unknown email vs wrong password`() = runTest {
        val repo = FakeAuthRepository()
        repo.register("Rahim", "rahim@example.com", "password123")
        repo.logout()

        val vm = AuthViewModel(repo)

        // 1. Empty fields blocked locally without hitting repository
        vm.submitLogin()
        assertEquals(ValidationError.EMAIL_REQUIRED, vm.loginState.value.emailError)
        assertEquals(ValidationError.PASSWORD_REQUIRED, vm.loginState.value.passwordError)
        assertEquals(0, repo.loginCalls)

        // 2. Unregistered email
        vm.onLoginEmailChanged("nobody@example.com")
        vm.onLoginPasswordChanged("password123")
        vm.submitLogin()
        val unknownEmailError = vm.loginState.value.generalError

        // 3. Wrong password on registered email
        vm.onLoginEmailChanged("rahim@example.com")
        vm.onLoginPasswordChanged("wrongpass")
        vm.submitLogin()
        val wrongPasswordError = vm.loginState.value.generalError

        assertEquals("Incorrect email or password", unknownEmailError)
        assertEquals(unknownEmailError, wrongPasswordError)

        // 4. Valid credentials succeed
        vm.onLoginPasswordChanged("password123")
        vm.submitLogin()
        assertTrue(vm.loginState.value.loginSucceeded)
        assertTrue(repo.isAuthenticated)
    }

    @Test
    fun `Register creates default user with role user and 0 points, and logout clears session`() = runTest {
        val repo = FakeAuthRepository()
        val themeRepo = object : ThemePreferencesRepository {
            override val themePreference: Flow<ThemePreference> = MutableStateFlow(ThemePreference.SYSTEM)
            override suspend fun setThemePreference(preference: ThemePreference) {}
        }
        val authVm = AuthViewModel(repo)
        val mainVm = MainViewModel(themeRepo, repo)

        authVm.onRegisterNameChanged("Nadia")
        authVm.onRegisterEmailChanged("nadia@example.com")
        authVm.onRegisterPasswordChanged("securePass1")
        authVm.onRegisterConfirmPasswordChanged("securePass1")
        authVm.onRegisterTermsChanged(true)
        authVm.submitRegister()

        assertTrue(authVm.registerState.value.registerSucceeded)

        mainVm.sessionState.test {
            val state = awaitItem() as SessionState.Authenticated
            assertEquals("Nadia", state.user.name)
            assertEquals(UserRole.USER, state.user.role)
            assertEquals(0, state.user.points)

            mainVm.logout()
            assertEquals(SessionState.Unauthenticated, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Forgot password validates email and transitions to sent confirmation without leaking account existence`() = runTest {
        val repo = FakeAuthRepository()
        val vm = AuthViewModel(repo)

        vm.onForgotPasswordEmailChanged("bad-email")
        vm.submitForgotPassword()
        assertEquals(ValidationError.EMAIL_INVALID, vm.forgotPasswordState.value.emailError)
        assertFalse(vm.forgotPasswordState.value.isEmailSent)

        vm.onForgotPasswordEmailChanged("unknown@example.com")
        vm.submitForgotPassword()
        assertTrue(vm.forgotPasswordState.value.isEmailSent)
        assertNull(vm.forgotPasswordState.value.generalError)
    }

    @Test
    fun `RouteGuard enforces protected routes for guests, unauthenticated users, and non-reviewers`() {
        val normalUser = User(uid = "u1", role = UserRole.USER, rank = RankLevel.EXPLORER)
        val reviewerUser = User(uid = "u2", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)

        // Unauthenticated -> redirected to Login from Map or Add
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.MAP, SessionState.Unauthenticated))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.ADD_LOCATION, SessionState.Unauthenticated))
        assertNull(RouteGuard.resolveRedirect(Routes.LOGIN, SessionState.Unauthenticated))

        // Guest -> allowed on Map, redirected to Login on protected screens
        assertNull(RouteGuard.resolveRedirect(Routes.MAP, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.ADD_LOCATION, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.PROFILE, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Guest))

        // Authenticated normal user -> redirected away from Login to Map, blocked from ReviewQueue
        assertEquals(Routes.MAP, RouteGuard.resolveRedirect(Routes.LOGIN, SessionState.Authenticated(normalUser)))
        assertNull(RouteGuard.resolveRedirect(Routes.ADD_LOCATION, SessionState.Authenticated(normalUser)))
        assertEquals(Routes.MAP, RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Authenticated(normalUser)))

        // Reviewer -> allowed on ReviewQueue
        assertNull(RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Authenticated(reviewerUser)))
    }
}
