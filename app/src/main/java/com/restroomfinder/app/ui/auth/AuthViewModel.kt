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

    // --- Login Handlers ---
    fun onLoginEmailChanged(email: String) {
        _loginState.update {
            it.copy(email = email, emailError = null, generalError = null)
        }
    }

    fun onLoginPasswordChanged(password: String) {
        _loginState.update {
            it.copy(password = password, passwordError = null, generalError = null)
        }
    }

    fun submitLogin() {
        val current = _loginState.value
        if (current.isLoading) return

        val emailErr = AuthValidator.validateEmail(current.email)
        val passErr = AuthValidator.validateLoginPassword(current.password)

        if (emailErr != null || passErr != null) {
            _loginState.update {
                it.copy(emailError = emailErr, passwordError = passErr, generalError = null)
            }
            return
        }

        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, generalError = null) }
            when (val result = authRepository.login(current.email, current.password)) {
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

    // --- Register Handlers ---
    fun onRegisterNameChanged(name: String) {
        _registerState.update { it.copy(name = name, nameError = null, generalError = null) }
    }

    fun onRegisterEmailChanged(email: String) {
        _registerState.update { it.copy(email = email, emailError = null, generalError = null) }
    }

    fun onRegisterPasswordChanged(password: String) {
        _registerState.update { it.copy(password = password, passwordError = null, generalError = null) }
    }

    fun onRegisterConfirmPasswordChanged(confirmPassword: String) {
        _registerState.update {
            it.copy(confirmPassword = confirmPassword, confirmPasswordError = null, generalError = null)
        }
    }

    fun onRegisterTermsChanged(accepted: Boolean) {
        _registerState.update { it.copy(termsAccepted = accepted, termsError = null, generalError = null) }
    }

    fun submitRegister() {
        val current = _registerState.value
        if (current.isLoading) return

        val nameErr = AuthValidator.validateName(current.name)
        val emailErr = AuthValidator.validateEmail(current.email)
        val passErr = AuthValidator.validateRegistrationPassword(current.password)
        val confirmErr = AuthValidator.validateConfirmPassword(current.password, current.confirmPassword)
        val termsErr = AuthValidator.validateTerms(current.termsAccepted)

        if (nameErr != null || emailErr != null || passErr != null || confirmErr != null || termsErr != null) {
            _registerState.update {
                it.copy(
                    nameError = nameErr,
                    emailError = emailErr,
                    passwordError = passErr,
                    confirmPasswordError = confirmErr,
                    termsError = termsErr,
                    generalError = null
                )
            }
            return
        }

        viewModelScope.launch {
            _registerState.update { it.copy(isLoading = true, generalError = null) }
            when (val result = authRepository.register(current.name, current.email, current.password)) {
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

    // --- Forgot Password Handlers ---
    fun onForgotPasswordEmailChanged(email: String) {
        _forgotPasswordState.update {
            it.copy(email = email, emailError = null, generalError = null)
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
        ValidationError.EMAIL_REQUIRED -> R.string.err_email_required
        ValidationError.EMAIL_INVALID -> R.string.err_email_invalid
        ValidationError.PASSWORD_REQUIRED -> R.string.err_password_required
        ValidationError.PASSWORD_TOO_SHORT -> R.string.err_password_too_short
        ValidationError.CONFIRM_PASSWORD_REQUIRED -> R.string.err_confirm_password_required
        ValidationError.PASSWORDS_DO_NOT_MATCH -> R.string.err_passwords_mismatch
        ValidationError.TERMS_NOT_ACCEPTED -> R.string.err_terms_required
    }
    return stringResource(resId)
}
