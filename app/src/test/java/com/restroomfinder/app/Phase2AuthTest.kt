package com.restroomfinder.app

import app.cash.turbine.test
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.restroomfinder.app.data.remote.AuthErrorMapper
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
import com.restroomfinder.app.ui.auth.AuthViewModel
import com.restroomfinder.app.ui.navigation.RouteGuard
import com.restroomfinder.app.ui.navigation.Routes
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.AuthValidator
import com.restroomfinder.app.util.AuthValidator.AuthIdentifier
import com.restroomfinder.app.util.AuthValidator.ValidationError
import io.mockk.every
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
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException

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
            val parsed = AuthValidator.parseIdentifier(email)
                ?: return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)
            val entry = registeredUsers[parsed.normalized]
                ?: return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)
            if (entry.first != password) {
                return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)
            }
            session.value = SessionState.Authenticated(entry.second)
            return AppResult.Success(entry.second)
        }

        override suspend fun loginWithGoogle(idToken: String): AppResult<User> {
            if (idToken.isBlank()) {
                return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)
            }
            if (idToken == "conflict_token") {
                return AppResult.Error(AuthErrorMapper.ACCOUNT_EXISTS_DIFFERENT_METHOD_MESSAGE)
            }
            val user = User(
                uid = "google_uid_1",
                name = "Google User",
                email = "google.user@example.com",
                points = 0,
                rank = RankLevel.EXPLORER,
                role = UserRole.USER
            )
            session.value = SessionState.Authenticated(user)
            return AppResult.Success(user)
        }

        override suspend fun register(name: String, email: String, password: String): AppResult<User> {
            val parsed = AuthValidator.parseIdentifier(email)
                ?: return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)
            if (registeredUsers.containsKey(parsed.normalized)) {
                return AppResult.Error(AuthErrorMapper.REGISTRATION_CONFLICT_MESSAGE)
            }
            val user = User(
                uid = "uid_${registeredUsers.size + 1}",
                name = name.trim(),
                email = if (parsed is AuthIdentifier.Email) parsed.normalized else "",
                phone = if (parsed is AuthIdentifier.BangladeshPhone) parsed.normalized else null,
                points = 0,
                rank = RankLevel.EXPLORER,
                role = UserRole.USER
            )
            registeredUsers[parsed.normalized] = password to user
            session.value = SessionState.Authenticated(user)
            return AppResult.Success(user)
        }

        override suspend fun sendPasswordResetEmail(email: String): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun sendEmailVerification(): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun continueAsGuest() {
            session.value = SessionState.Guest
        }

        override suspend fun logout() {
            session.value = SessionState.Unauthenticated
        }
    }

    @Test
    fun `AuthValidator validates name rules including empty, short, invalid chars, and Bangla letters`() {
        assertEquals(ValidationError.NAME_REQUIRED, AuthValidator.validateName("   "))
        assertEquals(ValidationError.NAME_TOO_SHORT, AuthValidator.validateName("A"))
        assertEquals(ValidationError.NAME_INVALID_CHARS, AuthValidator.validateName("Insaf123"))
        assertEquals(ValidationError.NAME_INVALID_CHARS, AuthValidator.validateName("Insaf@Ali"))
        assertNull(AuthValidator.validateName("Dr. Insaf Ali"))
        assertNull(AuthValidator.validateName("ইনসাফ আলী"))
    }

    @Test
    fun `AuthValidator validates and normalizes Email and Bangladesh mobile numbers`() {
        assertEquals(ValidationError.IDENTIFIER_REQUIRED, AuthValidator.validateIdentifier(""))
        assertEquals(ValidationError.EMAIL_INVALID, AuthValidator.validateIdentifier("not-an-email"))
        assertEquals(ValidationError.BD_PHONE_INVALID, AuthValidator.validateIdentifier("01212345678"))
        assertEquals(ValidationError.BD_PHONE_INVALID, AuthValidator.validateIdentifier("01712345"))
        assertEquals(ValidationError.BD_PHONE_INVALID, AuthValidator.validateIdentifier("+88017123456789"))

        assertNull(AuthValidator.validateIdentifier("user@example.com"))
        assertNull(AuthValidator.validateIdentifier("01712345678"))
        assertNull(AuthValidator.validateIdentifier("8801812345678"))
        assertNull(AuthValidator.validateIdentifier("+8801912345678"))
        assertNull(AuthValidator.validateIdentifier("+880 1712-345678"))

        // All BD phone formats normalize to +8801XXXXXXXXX
        assertEquals("+8801712345678", AuthValidator.normalizeBangladeshPhone("01712345678"))
        assertEquals("+8801712345678", AuthValidator.normalizeBangladeshPhone("8801712345678"))
        assertEquals("+8801712345678", AuthValidator.normalizeBangladeshPhone("+8801712345678"))
        assertEquals("+8801712345678", AuthValidator.normalizeBangladeshPhone("01712-345 678"))

        val parsedPhone = AuthValidator.parseIdentifier("01712345678") as AuthIdentifier.BangladeshPhone
        assertEquals("+8801712345678", parsedPhone.normalized)
        assertEquals("8801712345678@phone.restroomfinder.app", parsedPhone.authEmailForFirebase)
    }

    @Test
    fun `AuthValidator validates password length, letter+digit complexity, and confirm mismatch`() {
        assertEquals(ValidationError.PASSWORD_REQUIRED, AuthValidator.validateRegistrationPassword(""))
        assertEquals(ValidationError.PASSWORD_TOO_SHORT, AuthValidator.validateRegistrationPassword("abc1234"))
        assertEquals(ValidationError.PASSWORD_MISSING_LETTER_OR_DIGIT, AuthValidator.validateRegistrationPassword("abcdefgh"))
        assertEquals(ValidationError.PASSWORD_MISSING_LETTER_OR_DIGIT, AuthValidator.validateRegistrationPassword("12345678"))
        assertNull(AuthValidator.validateRegistrationPassword("Secure123"))

        assertEquals(ValidationError.CONFIRM_PASSWORD_REQUIRED, AuthValidator.validateConfirmPassword("Secure123", ""))
        assertEquals(ValidationError.PASSWORDS_DO_NOT_MATCH, AuthValidator.validateConfirmPassword("Secure123", "Secure999"))
        assertNull(AuthValidator.validateConfirmPassword("Secure123", "Secure123"))
    }

    @Test
    fun `AuthErrorMapper maps network exceptions, wrapped causes, and FirebaseAuth error codes cleanly`() {
        val fbNetworkEx = mockk<FirebaseNetworkException>(relaxed = true)
        val wrappedConnectEx = RuntimeException("wrapper", ConnectException("Connection refused"))
        val timeoutEx = SocketTimeoutException("timed out")
        val ioEx = IOException("failed to connect to /10.0.2.2")

        listOf(fbNetworkEx, wrappedConnectEx, timeoutEx, ioEx).forEach { ex ->
            assertTrue(AuthErrorMapper.isNetworkOrConnectionError(ex))
            assertEquals(AuthErrorMapper.NETWORK_ERROR_MESSAGE, AuthErrorMapper.mapLoginException(ex))
            assertEquals(AuthErrorMapper.NETWORK_ERROR_MESSAGE, AuthErrorMapper.mapRegisterException(ex))
        }

        val unknownUserEx = mockk<FirebaseAuthInvalidUserException>(relaxed = true)
        val wrongPasswordEx = mockk<FirebaseAuthInvalidCredentialsException>(relaxed = true)
        val invalidCredCodeEx = mockk<FirebaseAuthException>(relaxed = true) {
            every { errorCode } returns "ERROR_INVALID_CREDENTIAL"
        }
        val collisionCodeEx = mockk<FirebaseAuthException>(relaxed = true) {
            every { errorCode } returns "ERROR_EMAIL_ALREADY_IN_USE"
        }
        val weakPassCodeEx = mockk<FirebaseAuthException>(relaxed = true) {
            every { errorCode } returns "ERROR_WEAK_PASSWORD"
        }
        val rawRuntimeEx = RuntimeException("FirebaseFirestoreException: PERMISSION_DENIED")

        val msgUnknown = AuthErrorMapper.mapLoginException(unknownUserEx)
        val msgWrongPass = AuthErrorMapper.mapLoginException(wrongPasswordEx)
        val msgInvalidCode = AuthErrorMapper.mapLoginException(invalidCredCodeEx)
        val msgCollision = AuthErrorMapper.mapRegisterException(collisionCodeEx)
        val msgWeak = AuthErrorMapper.mapRegisterException(weakPassCodeEx)
        val msgUnexpected = AuthErrorMapper.mapLoginException(rawRuntimeEx)

        assertEquals("Incorrect email or password", msgUnknown)
        assertEquals(msgUnknown, msgWrongPass)
        assertEquals(msgUnknown, msgInvalidCode)
        assertEquals(AuthErrorMapper.REGISTRATION_CONFLICT_MESSAGE, msgCollision)
        assertEquals(AuthErrorMapper.WEAK_PASSWORD_MESSAGE, msgWeak)
        assertEquals("Something went wrong, try again", msgUnexpected)

        listOf(msgUnknown, msgWrongPass, msgInvalidCode, msgCollision, msgWeak, msgUnexpected).forEach { msg ->
            assertFalse(msg.contains("Firebase", ignoreCase = true))
            assertFalse(msg.contains("Firestore", ignoreCase = true))
            assertFalse(msg.contains("ERROR_", ignoreCase = false))
        }

        assertTrue(AuthErrorMapper.shouldSwallowPasswordResetError(unknownUserEx))
    }

    @Test
    fun `AuthViewModel validates live on typing and supports BD phone register and cross-format login`() = runTest {
        val repo = FakeAuthRepository()
        val vm = AuthViewModel(repo)

        // Live name invalid characters
        vm.onRegisterNameChanged("Rahim123")
        assertEquals(ValidationError.NAME_INVALID_CHARS, vm.registerState.value.nameError)
        vm.onRegisterNameChanged("Md. Rahim")
        assertNull(vm.registerState.value.nameError)

        // Live BD phone validation
        vm.onRegisterEmailChanged("017123")
        assertEquals(ValidationError.BD_PHONE_INVALID, vm.registerState.value.emailError)
        vm.onRegisterEmailChanged("01712345678")
        assertNull(vm.registerState.value.emailError)

        // Live password & confirm password mismatch
        vm.onRegisterPasswordChanged("onlyletters")
        assertEquals(ValidationError.PASSWORD_MISSING_LETTER_OR_DIGIT, vm.registerState.value.passwordError)
        vm.onRegisterPasswordChanged("Pass1234")
        assertNull(vm.registerState.value.passwordError)

        vm.onRegisterConfirmPasswordChanged("Pass1235")
        assertEquals(ValidationError.PASSWORDS_DO_NOT_MATCH, vm.registerState.value.confirmPasswordError)
        // Editing password live-updates confirm mismatch
        vm.onRegisterPasswordChanged("Pass1235")
        assertNull(vm.registerState.value.confirmPasswordError)

        vm.onRegisterTermsChanged(true)
        vm.submitRegister()
        assertTrue(vm.registerState.value.registerSucceeded)
        assertTrue(repo.isAuthenticated)

        // Log out and log back in using +880 format of the same BD mobile number
        repo.logout()
        vm.onLoginEmailChanged("+8801712345678")
        vm.onLoginPasswordChanged("Pass1235")
        vm.submitLogin()
        assertTrue(vm.loginState.value.loginSucceeded)
        assertTrue(repo.isAuthenticated)
    }

    @Test
    fun `AuthViewModel blocks invalid login and returns identical error for unknown email vs wrong password`() = runTest {
        val repo = FakeAuthRepository()
        repo.register("Rahim", "rahim@example.com", "password123")
        repo.logout()

        val vm = AuthViewModel(repo)

        vm.submitLogin()
        assertEquals(ValidationError.IDENTIFIER_REQUIRED, vm.loginState.value.emailError)
        assertEquals(ValidationError.PASSWORD_REQUIRED, vm.loginState.value.passwordError)
        assertEquals(0, repo.loginCalls)

        vm.onLoginEmailChanged("nobody@example.com")
        vm.onLoginPasswordChanged("password123")
        vm.submitLogin()
        val unknownEmailError = vm.loginState.value.generalError

        vm.onLoginEmailChanged("rahim@example.com")
        vm.onLoginPasswordChanged("wrongpass1")
        vm.submitLogin()
        val wrongPasswordError = vm.loginState.value.generalError

        assertEquals("Incorrect email or password", unknownEmailError)
        assertEquals(unknownEmailError, wrongPasswordError)
    }

    @Test
    fun `Register creates default user with role user and 0 points, and logout clears session`() = runTest {
        val repo = FakeAuthRepository()
        val themeRepo = object : ThemePreferencesRepository {
            override val themePreference: Flow<ThemePreference> = MutableStateFlow(ThemePreference.SYSTEM)
            override suspend fun setThemePreference(preference: ThemePreference) {}
        }
        val authVm = AuthViewModel(repo)
        val mainVm = MainViewModel(
            themeRepo,
            repo,
            mockk<NotificationRepository>(relaxed = true),
            mockk<UserRepository>(relaxed = true)
        )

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
    fun `RouteGuard enforces protected routes for guests, unauthenticated users, and non-reviewers`() {
        val normalUser = User(uid = "u1", role = UserRole.USER, rank = RankLevel.EXPLORER)
        val reviewerUser = User(uid = "u2", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)

        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.MAP, SessionState.Unauthenticated))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.ADD_LOCATION, SessionState.Unauthenticated))
        assertNull(RouteGuard.resolveRedirect(Routes.LOGIN, SessionState.Unauthenticated))

        assertNull(RouteGuard.resolveRedirect(Routes.MAP, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.ADD_LOCATION, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.PROFILE, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Guest))

        assertEquals(Routes.MAP, RouteGuard.resolveRedirect(Routes.LOGIN, SessionState.Authenticated(normalUser)))
        assertNull(RouteGuard.resolveRedirect(Routes.ADD_LOCATION, SessionState.Authenticated(normalUser)))
        assertEquals(Routes.MAP, RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Authenticated(normalUser)))

        assertNull(RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Authenticated(reviewerUser)))
    }

    @Test
    fun `Google sign-in succeeds from Login and Register screens`() = runTest {
        val repo = FakeAuthRepository()
        val vm = AuthViewModel(repo)

        vm.onGoogleIdTokenReceived("valid_google_id_token", fromRegister = false)
        assertTrue(vm.loginState.value.loginSucceeded)
        assertNull(vm.loginState.value.generalError)

        vm.onGoogleIdTokenReceived("valid_google_id_token", fromRegister = true)
        assertTrue(vm.registerState.value.registerSucceeded)
        assertNull(vm.registerState.value.generalError)
    }

    @Test
    fun `Google sign-in maps credential collision and network errors without leaking provider names`() = runTest {
        val repo = FakeAuthRepository()
        val vm = AuthViewModel(repo)

        vm.onGoogleIdTokenReceived("conflict_token", fromRegister = false)
        assertFalse(vm.loginState.value.loginSucceeded)
        assertEquals(AuthErrorMapper.ACCOUNT_EXISTS_DIFFERENT_METHOD_MESSAGE, vm.loginState.value.generalError)

        val collisionEx = mockk<FirebaseAuthException>(relaxed = true)
        every { collisionEx.errorCode } returns "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL"
        assertEquals(
            AuthErrorMapper.ACCOUNT_EXISTS_DIFFERENT_METHOD_MESSAGE,
            AuthErrorMapper.mapSocialLoginException(collisionEx)
        )

        val networkMsg = AuthErrorMapper.mapSocialLoginException(ConnectException("refused"))
        assertEquals(AuthErrorMapper.NETWORK_ERROR_MESSAGE, networkMsg)
        assertFalse(networkMsg.lowercase().contains("firebase"))

        val recentLoginEx = mockk<FirebaseAuthException>(relaxed = true)
        every { recentLoginEx.errorCode } returns "ERROR_REQUIRES_RECENT_LOGIN"
        val deleteMsg = AuthErrorMapper.mapDeleteAccountException(recentLoginEx)
        assertEquals(AuthErrorMapper.REQUIRES_RECENT_LOGIN_MESSAGE, deleteMsg)
        assertFalse(deleteMsg.lowercase().contains("firebase"))
    }
}
