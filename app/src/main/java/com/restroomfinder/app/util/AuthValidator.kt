package com.restroomfinder.app.util

/**
 * Pure Kotlin field validator for Authentication forms.
 * Keeps JVM unit tests fast and deterministic without Android framework dependencies.
 */
object AuthValidator {

    private val EMAIL_REGEX = Regex(
        "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    )
    const val MIN_PASSWORD_LENGTH = 8
    const val MIN_NAME_LENGTH = 2

    enum class ValidationError {
        NAME_REQUIRED,
        NAME_TOO_SHORT,
        EMAIL_REQUIRED,
        EMAIL_INVALID,
        PASSWORD_REQUIRED,
        PASSWORD_TOO_SHORT,
        CONFIRM_PASSWORD_REQUIRED,
        PASSWORDS_DO_NOT_MATCH,
        TERMS_NOT_ACCEPTED
    }

    fun validateName(name: String): ValidationError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> ValidationError.NAME_REQUIRED
            trimmed.length < MIN_NAME_LENGTH -> ValidationError.NAME_TOO_SHORT
            else -> null
        }
    }

    fun validateEmail(email: String): ValidationError? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> ValidationError.EMAIL_REQUIRED
            !EMAIL_REGEX.matches(trimmed) -> ValidationError.EMAIL_INVALID
            else -> null
        }
    }

    fun validateLoginPassword(password: String): ValidationError? {
        return if (password.isEmpty()) ValidationError.PASSWORD_REQUIRED else null
    }

    fun validateRegistrationPassword(password: String): ValidationError? {
        return when {
            password.isEmpty() -> ValidationError.PASSWORD_REQUIRED
            password.length < MIN_PASSWORD_LENGTH -> ValidationError.PASSWORD_TOO_SHORT
            else -> null
        }
    }

    fun validateConfirmPassword(password: String, confirmPassword: String): ValidationError? {
        return when {
            confirmPassword.isEmpty() -> ValidationError.CONFIRM_PASSWORD_REQUIRED
            password != confirmPassword -> ValidationError.PASSWORDS_DO_NOT_MATCH
            else -> null
        }
    }

    fun validateTerms(accepted: Boolean): ValidationError? {
        return if (!accepted) ValidationError.TERMS_NOT_ACCEPTED else null
    }
}
