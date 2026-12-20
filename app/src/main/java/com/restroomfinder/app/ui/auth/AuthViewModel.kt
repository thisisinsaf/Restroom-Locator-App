package com.restroomfinder.app.ui.auth

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.AuthValidator
import com.restroomfinder.app.util.AuthValidator.ValidationError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginFormState(
    val email: String = "",
    val password: String = "",
    val emailError: ValidationError? = null,
    val passwordError: ValidationError? = null,
    val generalError: String? = null,
    val isLoading: Boolean = false,
    val loginSucceeded: Boolean = false
)

data class RegisterFormState(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val termsAccepted: Boolean = false,
    val nameError: ValidationError? = null,
    val emailError: ValidationError? = null,
    val passwordError: ValidationError? = null,
    val confirmPasswordError: ValidationError? = null,
    val termsError: ValidationError? = null,
    val generalError: String? = null,
    val isLoading: Boolean = false,
    val registerSucceeded: Boolean = false
)

data class ForgotPasswordFormState(
    val email: String = "",
    val emailError: ValidationError? = null,
    val generalError: String? = null,
    val isLoading: Boolean = false,
    val isEmailSent: Boolean = false
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _loginState = MutableStateFlow(LoginFormState())
    val loginState: StateFlow<LoginFormState> = _loginState.asStateFlow()

    private val _registerState = MutableStateFlow(RegisterFormState())
    val registerState: StateFlow<RegisterFormState> = _registerState.asStateFlow()

    private val _forgotPasswordState = MutableStateFlow(ForgotPasswordFormState())
    val forgotPasswordState: StateFlow<ForgotPasswordFormState> = _forgotPasswordState.asStateFlow()

    // --- Login Handlers (with live inline validation) ---
    fun onLoginEmailChanged(email: String) {
        _loginState.update { state ->
            val liveError = if (email.isBlank()) {
                if (state.emailError != null) ValidationError.IDENTIFIER_REQUIRED else null
            } else {
                AuthValidator.validateIdentifier(email)
            }
            state.copy(email = email, emailError = liveError, generalError = null)
        }
    }

    fun onLoginPasswordChanged(password: String) {
        _loginState.update { state ->
            val liveError = if (password.isEmpty()) {
                if (state.passwordError != null) ValidationError.PASSWORD_REQUIRED else null
            } else {
                AuthValidator.validateLoginPassword(password)
            }
            state.copy(password = password, passwordError = liveError, generalError = null)
        }
    }

    fun submitLogin() {
        val current = _loginState.value
        if (current.isLoading) return

        val idErr = AuthValidator.validateIdentifier(current.email)
        val passErr = AuthValidator.validateLoginPassword(current.password)

        if (idErr != null || passErr != null) {
            _loginState.update {
                it.copy(emailError = idErr, passwordError = passErr, generalError = null)
            }
            return
        }

        val normalizedIdentifier = AuthValidator.parseIdentifier(current.email)?.normalized
            ?: current.email.trim()

        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, generalError = null) }
            when (val result = authRepository.login(normalizedIdentifier, current.password)) {
                is AppResult.Success -> {
                    _loginState.update {
                        it.copy(isLoading = false, password = "", loginSucceeded = true)
                    }
                }
                is AppResult.Error -> {
                    _loginState.update {
                        it.copy(isLoading = false, generalError = result.message)
                    }
                }
            }
        }
    }

    fun continueAsGuest(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            authRepository.continueAsGuest()
            onComplete()
        }
    }

    fun consumeLoginSuccess() {
        _loginState.update { it.copy(loginSucceeded = false) }
    }

    fun onGoogleIdTokenReceived(idToken: String, fromRegister: Boolean = false) {
        if (fromRegister && _registerState.value.isLoading) return
        if (!fromRegister && _loginState.value.isLoading) return

        viewModelScope.launch {
            if (fromRegister) {
                _registerState.update { it.copy(isLoading = true, generalError = null) }
            } else {
                _loginState.update { it.copy(isLoading = true, generalError = null) }
            }

            when (val result = authRepository.loginWithGoogle(idToken)) {
                is AppResult.Success -> {
                    if (fromRegister) {
                        _registerState.update {
                            it.copy(
                                isLoading = false,
                                password = "",
                                confirmPassword = "",
                                registerSucceeded = true
                            )
                        }
                    } else {
                        _loginState.update {
                            it.copy(isLoading = false, password = "", loginSucceeded = true)
                        }
                    }
                }
                is AppResult.Error -> {
                    if (fromRegister) {
                        _registerState.update { it.copy(isLoading = false, generalError = result.message) }
                    } else {
                        _loginState.update { it.copy(isLoading = false, generalError = result.message) }
                    }
                }
            }
        }
    }

    fun onGoogleSignInError(message: String, fromRegister: Boolean = false) {
        if (fromRegister) {
            _registerState.update { it.copy(isLoading = false, generalError = message) }
        } else {
            _loginState.update { it.copy(isLoading = false, generalError = message) }
        }
    }

    // --- Register Handlers (with live inline validation) ---
    fun onRegisterNameChanged(name: String) {
        _registerState.update { state ->
            val liveError = if (name.isBlank()) {
                if (state.nameError != null) ValidationError.NAME_REQUIRED else null
            } else {
                AuthValidator.validateName(name)
            }
            state.copy(name = name, nameError = liveError, generalError = null)
        }
    }

    fun onRegisterEmailChanged(email: String) {
        _registerState.update { state ->
            val liveError = if (email.isBlank()) {
                if (state.emailError != null) ValidationError.IDENTIFIER_REQUIRED else null
            } else {
                AuthValidator.validateIdentifier(email)
            }
            state.copy(email = email, emailError = liveError, generalError = null)
        }
    }

    fun onRegisterPasswordChanged(password: String) {
        _registerState.update { state ->
            val passErr = if (password.isEmpty()) {
                if (state.passwordError != null) ValidationError.PASSWORD_REQUIRED else null
            } else {
                AuthValidator.validateRegistrationPassword(password)
            }
            // Live-revalidate confirm password whenever confirm password already has text
            val confirmErr = if (state.confirmPassword.isNotEmpty() || state.confirmPasswordError != null) {
                AuthValidator.validateConfirmPassword(password, state.confirmPassword)
            } else {
                null
            }
            state.copy(
                password = password,
                passwordError = passErr,
                confirmPasswordError = confirmErr,
                generalError = null
            )
        }
    }

    fun onRegisterConfirmPasswordChanged(confirmPassword: String) {
        _registerState.update { state ->
            val confirmErr = if (confirmPassword.isEmpty()) {
                if (state.confirmPasswordError != null) ValidationError.CONFIRM_PASSWORD_REQUIRED else null
            } else {
                AuthValidator.validateConfirmPassword(state.password, confirmPassword)
            }
            state.copy(
                confirmPassword = confirmPassword,
                confirmPasswordError = confirmErr,
                generalError = null
            )
        }
    }

    fun onRegisterTermsChanged(accepted: Boolean) {
        _registerState.update { it.copy(termsAccepted = accepted, termsError = null, generalError = null) }
    }

    fun submitRegister() {
        val current = _registerState.value
        if (current.isLoading) return

        val nameErr = AuthValidator.validateName(current.name)
        val idErr = AuthValidator.validateIdentifier(current.email)
        val passErr = AuthValidator.validateRegistrationPassword(current.password)
        val confirmErr = AuthValidator.validateConfirmPassword(current.password, current.confirmPassword)
        val termsErr = AuthValidator.validateTerms(current.termsAccepted)

        if (nameErr != null || idErr != null || passErr != null || confirmErr != null || termsErr != null) {
            _registerState.update {
                it.copy(
                    nameError = nameErr,
                    emailError = idErr,
                    passwordError = passErr,
                    confirmPasswordError = confirmErr,
                    termsError = termsErr,
                    generalError = null
                )
            }
            return
        }

        val normalizedIdentifier = AuthValidator.parseIdentifier(current.email)?.normalized
            ?: current.email.trim()

        viewModelScope.launch {
            _registerState.update { it.copy(isLoading = true, generalError = null) }
            when (val result = authRepository.register(current.name, normalizedIdentifier, current.password)) {
                is AppResult.Success -> {
                    _registerState.update {
                        it.copy(
                            isLoading = false,
                            password = "",
                            confirmPassword = "",
                            registerSucceeded = true
                        )
                    }
                }
                is AppResult.Error -> {
                    _registerState.update {
                        it.copy(isLoading = false, generalError = result.message)
                    }
                }
            }
        }
    }

    fun consumeRegisterSuccess() {
        _registerState.update { it.copy(registerSucceeded = false) }
    }

    // --- Forgot Password Handlers (with live inline validation) ---
    fun onForgotPasswordEmailChanged(email: String) {
        _forgotPasswordState.update { state ->
            val liveError = if (email.isBlank()) {
                if (state.emailError != null) ValidationError.EMAIL_REQUIRED else null
            } else {
                AuthValidator.validateEmail(email)
            }
            state.copy(email = email, emailError = liveError, generalError = null)
        }
    }

    fun submitForgotPassword() {
        val current = _forgotPasswordState.value
        if (current.isLoading) return

        val emailErr = AuthValidator.validateEmail(current.email)
        if (emailErr != null) {
            _forgotPasswordState.update { it.copy(emailError = emailErr, generalError = null) }
            return
        }

        viewModelScope.launch {
            _forgotPasswordState.update { it.copy(isLoading = true, generalError = null) }
            when (val result = authRepository.sendPasswordResetEmail(current.email)) {
                is AppResult.Success -> {
                    _forgotPasswordState.update {
                        it.copy(isLoading = false, isEmailSent = true)
                    }
                }
                is AppResult.Error -> {
                    _forgotPasswordState.update {
                        it.copy(isLoading = false, generalError = result.message)
                    }
                }
            }
        }
    }

    fun resetForgotPasswordState() {
        _forgotPasswordState.value = ForgotPasswordFormState()
    }
}

@Composable
fun ValidationError.toLocalizedMessage(): String {
    @StringRes val resId = when (this) {
        ValidationError.NAME_REQUIRED -> R.string.err_name_required
        ValidationError.NAME_TOO_SHORT -> R.string.err_name_too_short
        ValidationError.NAME_INVALID_CHARS -> R.string.err_name_invalid_chars
        ValidationError.IDENTIFIER_REQUIRED -> R.string.err_identifier_required
        ValidationError.EMAIL_REQUIRED -> R.string.err_email_required
        ValidationError.EMAIL_INVALID -> R.string.err_email_invalid
        ValidationError.BD_PHONE_INVALID -> R.string.err_bd_phone_invalid
        ValidationError.PASSWORD_REQUIRED -> R.string.err_password_required
        ValidationError.PASSWORD_TOO_SHORT -> R.string.err_password_too_short
        ValidationError.PASSWORD_MISSING_LETTER_OR_DIGIT -> R.string.err_password_missing_letter_or_digit
        ValidationError.CONFIRM_PASSWORD_REQUIRED -> R.string.err_confirm_password_required
        ValidationError.PASSWORDS_DO_NOT_MATCH -> R.string.err_passwords_mismatch
        ValidationError.TERMS_NOT_ACCEPTED -> R.string.err_terms_required
    }
    return stringResource(resId)
}
