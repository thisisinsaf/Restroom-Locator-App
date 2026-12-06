package com.restroomfinder.app.util

/**
 * Pure Kotlin validator & identifier normalizer for Authentication forms.
 * Supports Email OR Bangladesh mobile numbers (01[3-9]XXXXXXXX, 8801[3-9]XXXXXXXX, +8801[3-9]XXXXXXXX).
 */
object AuthValidator {

    private val EMAIL_REGEX = Regex(
        "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    )

    // Allows Unicode letters + combining marks (English + Bangla vowel signs), spaces, and dots only
    private val NAME_ALLOWED_REGEX = Regex("^[\\p{L}\\p{M} .]+$")
    private val HAS_LETTER_REGEX = Regex("\\p{L}")

    // Bangladesh mobile operator prefixes: 013, 014, 015, 016, 017, 018, 019 + 8 digits
    private val BD_LOCAL_PHONE_REGEX = Regex("^01[3-9]\\d{8}$")
    private val BD_INTL_NO_PLUS_REGEX = Regex("^8801[3-9]\\d{8}$")
    private val BD_INTL_PLUS_REGEX = Regex("^\\+8801[3-9]\\d{8}$")

    private val PHONE_LIKE_CHARS_REGEX = Regex("^[+\\d\\s-]+$")

    const val MIN_PASSWORD_LENGTH = 8
    const val MIN_NAME_LENGTH = 2
    private const val PHONE_AUTH_EMAIL_DOMAIN = "phone.restroomfinder.app"

    enum class ValidationError {
        NAME_REQUIRED,
        NAME_TOO_SHORT,
        NAME_INVALID_CHARS,
        IDENTIFIER_REQUIRED,
        EMAIL_REQUIRED,
        EMAIL_INVALID,
        BD_PHONE_INVALID,
        PASSWORD_REQUIRED,
        PASSWORD_TOO_SHORT,
        PASSWORD_MISSING_LETTER_OR_DIGIT,
        CONFIRM_PASSWORD_REQUIRED,
        PASSWORDS_DO_NOT_MATCH,
        TERMS_NOT_ACCEPTED
    }

    sealed interface AuthIdentifier {
        val normalized: String
        val authEmailForFirebase: String

        data class Email(override val normalized: String) : AuthIdentifier {
            override val authEmailForFirebase: String get() = normalized
        }

        data class BangladeshPhone(override val normalized: String) : AuthIdentifier {
            // Deterministic internal Firebase Auth email for phone+password sign-in without SMS quota
            override val authEmailForFirebase: String
                get() = "${normalized.removePrefix("+")}@$PHONE_AUTH_EMAIL_DOMAIN"
        }
    }

    fun validateName(name: String): ValidationError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> ValidationError.NAME_REQUIRED
            trimmed.length < MIN_NAME_LENGTH -> ValidationError.NAME_TOO_SHORT
            !NAME_ALLOWED_REGEX.matches(trimmed) || !HAS_LETTER_REGEX.containsMatchIn(trimmed) ->
                ValidationError.NAME_INVALID_CHARS
            else -> null
        }
    }

    fun isPhoneLikeInput(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains('@')) return false
        val compact = trimmed.replace(" ", "").replace("-", "")
        return compact.startsWith("+") ||
            compact.startsWith("88") ||
            compact.startsWith("01") ||
            PHONE_LIKE_CHARS_REGEX.matches(trimmed)
    }

    /**
     * Normalizes a valid Bangladesh mobile number into canonical `+8801XXXXXXXXX` form.
     * Returns null if the input is not a valid BD mobile number.
     */
    fun normalizeBangladeshPhone(raw: String): String? {
        val compact = raw.trim().replace(" ", "").replace("-", "")
        return when {
            BD_LOCAL_PHONE_REGEX.matches(compact) -> "+88$compact"
            BD_INTL_NO_PLUS_REGEX.matches(compact) -> "+$compact"
            BD_INTL_PLUS_REGEX.matches(compact) -> compact
            else -> null
        }
    }

    /**
     * Parses a valid Email OR Bangladesh mobile number into a normalized [AuthIdentifier].
     */
    fun parseIdentifier(raw: String): AuthIdentifier? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val normalizedPhone = normalizeBangladeshPhone(trimmed)
        if (normalizedPhone != null) {
            return AuthIdentifier.BangladeshPhone(normalizedPhone)
        }
        val lowerEmail = trimmed.lowercase()
        if (EMAIL_REGEX.matches(lowerEmail)) {
            return AuthIdentifier.Email(lowerEmail)
        }
        return null
    }

    fun validateIdentifier(raw: String): ValidationError? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ValidationError.IDENTIFIER_REQUIRED
        if (parseIdentifier(trimmed) != null) return null
        return if (isPhoneLikeInput(trimmed)) {
            ValidationError.BD_PHONE_INVALID
        } else {
            ValidationError.EMAIL_INVALID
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
        return when {
            password.isEmpty() -> ValidationError.PASSWORD_REQUIRED
            password.length < MIN_PASSWORD_LENGTH -> ValidationError.PASSWORD_TOO_SHORT
            else -> null
        }
    }

    fun validateRegistrationPassword(password: String): ValidationError? {
        return when {
            password.isEmpty() -> ValidationError.PASSWORD_REQUIRED
            password.length < MIN_PASSWORD_LENGTH -> ValidationError.PASSWORD_TOO_SHORT
            !password.any { it.isLetter() } || !password.any { it.isDigit() } ->
                ValidationError.PASSWORD_MISSING_LETTER_OR_DIGIT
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
