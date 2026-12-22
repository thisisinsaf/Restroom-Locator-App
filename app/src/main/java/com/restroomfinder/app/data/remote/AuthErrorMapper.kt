package com.restroomfinder.app.data.remote

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Maps ALL backend exceptions to strictly generic, user-safe messages.
 *
 * Security invariants:
 * 1. NEVER expose backend/provider names ("Firebase", "Firestore", error codes, stack traces).
 * 2. Wrong password and unregistered email/phone MUST return the exact same message so attackers
 *    cannot enumerate registered accounts.
 */
object AuthErrorMapper {

    const val INVALID_CREDENTIALS_MESSAGE = "Incorrect email or password"
    const val GENERIC_ERROR_MESSAGE = "Something went wrong, try again"
    const val NETWORK_ERROR_MESSAGE =
        "Unable to connect. Please check your internet connection and try again"
    const val TOO_MANY_ATTEMPTS_MESSAGE =
        "Too many attempts. Please wait a moment and try again"
    const val REGISTRATION_CONFLICT_MESSAGE =
        "An account with these details already exists. Try logging in or resetting your password"
    const val WEAK_PASSWORD_MESSAGE =
        "Password must be at least 8 characters long and include at least one letter and one number"
    const val ACCOUNT_EXISTS_DIFFERENT_METHOD_MESSAGE =
        "An account with this email already exists. Please sign in with your original login method"
    const val GOOGLE_SIGN_IN_NOT_CONFIGURED_MESSAGE =
        "Google sign-in is not configured yet. Please sign in with email or phone for now"
    const val REQUIRES_RECENT_LOGIN_MESSAGE =
        "For your security, please log out and log back in before deleting your account"

    private val LOGIN_INVALID_CODES = setOf(
        "ERROR_INVALID_CREDENTIAL",
        "ERROR_WRONG_PASSWORD",
        "ERROR_USER_NOT_FOUND",
        "ERROR_INVALID_EMAIL",
        "ERROR_USER_DISABLED",
        "INVALID_LOGIN_CREDENTIALS"
    )

    private fun causeChain(throwable: Throwable): List<Throwable> {
        val list = mutableListOf<Throwable>()
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 8 && current !in list) {
            list.add(current)
            current = current.cause
            depth++
        }
        return list
    }

    fun isNetworkOrConnectionError(throwable: Throwable): Boolean {
        return causeChain(throwable).any { err ->
            if (err is FirebaseNetworkException ||
                err is ConnectException ||
                err is SocketTimeoutException ||
                err is UnknownHostException ||
                err is IOException
            ) {
                return@any true
            }
            val msg = err.message.orEmpty().lowercase()
            msg.contains("network error") ||
                msg.contains("failed to connect") ||
                msg.contains("unable to resolve host") ||
                msg.contains("connection refused") ||
                msg.contains("timed out") ||
                msg.contains("timeout") ||
                msg.contains("unreachable")
        }
    }

    private fun findAuthErrorCode(throwable: Throwable): String? {
        return causeChain(throwable)
            .filterIsInstance<FirebaseAuthException>()
            .firstOrNull()
            ?.errorCode
            ?.uppercase()
    }

    private fun isTooManyRequests(throwable: Throwable): Boolean {
        return causeChain(throwable).any { it is FirebaseTooManyRequestsException } ||
            findAuthErrorCode(throwable) == "ERROR_TOO_MANY_REQUESTS"
    }

    fun mapLoginException(throwable: Throwable): String {
        if (isNetworkOrConnectionError(throwable)) return NETWORK_ERROR_MESSAGE
        if (isTooManyRequests(throwable)) return TOO_MANY_ATTEMPTS_MESSAGE

        val chain = causeChain(throwable)
        if (chain.any { it is FirebaseAuthInvalidUserException || it is FirebaseAuthInvalidCredentialsException }) {
            return INVALID_CREDENTIALS_MESSAGE
        }

        val code = findAuthErrorCode(throwable)
        if (code in LOGIN_INVALID_CODES) {
            return INVALID_CREDENTIALS_MESSAGE
        }

        return GENERIC_ERROR_MESSAGE
    }

    fun mapRegisterException(throwable: Throwable): String {
        if (isNetworkOrConnectionError(throwable)) return NETWORK_ERROR_MESSAGE
        if (isTooManyRequests(throwable)) return TOO_MANY_ATTEMPTS_MESSAGE

        val chain = causeChain(throwable)
        if (chain.any { it is FirebaseAuthUserCollisionException }) {
            return REGISTRATION_CONFLICT_MESSAGE
        }
        if (chain.any { it is FirebaseAuthWeakPasswordException }) {
            return WEAK_PASSWORD_MESSAGE
        }
        if (chain.any { it is FirebaseAuthInvalidCredentialsException }) {
            return INVALID_CREDENTIALS_MESSAGE
        }

        return when (findAuthErrorCode(throwable)) {
            "ERROR_EMAIL_ALREADY_IN_USE",
            "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> REGISTRATION_CONFLICT_MESSAGE
            "ERROR_WEAK_PASSWORD" -> WEAK_PASSWORD_MESSAGE
            "ERROR_INVALID_EMAIL",
            "ERROR_INVALID_CREDENTIAL" -> INVALID_CREDENTIALS_MESSAGE
            else -> GENERIC_ERROR_MESSAGE
        }
    }

    /**
     * For password reset, unknown emails (`FirebaseAuthInvalidUserException` / `ERROR_USER_NOT_FOUND`)
     * are intentionally treated as success so we never reveal whether an email is registered.
     */
    fun shouldSwallowPasswordResetError(throwable: Throwable): Boolean {
        if (causeChain(throwable).any { it is FirebaseAuthInvalidUserException }) return true
        return findAuthErrorCode(throwable) == "ERROR_USER_NOT_FOUND"
    }

    fun mapPasswordResetException(throwable: Throwable): String {
        if (isNetworkOrConnectionError(throwable)) return NETWORK_ERROR_MESSAGE
        if (isTooManyRequests(throwable)) return TOO_MANY_ATTEMPTS_MESSAGE
        return GENERIC_ERROR_MESSAGE
    }

    fun mapSocialLoginException(throwable: Throwable): String {
        if (isNetworkOrConnectionError(throwable)) return NETWORK_ERROR_MESSAGE
        if (isTooManyRequests(throwable)) return TOO_MANY_ATTEMPTS_MESSAGE

        val chain = causeChain(throwable)
        if (chain.any { it is FirebaseAuthUserCollisionException }) {
            return ACCOUNT_EXISTS_DIFFERENT_METHOD_MESSAGE
        }

        return when (findAuthErrorCode(throwable)) {
            "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
            "ERROR_EMAIL_ALREADY_IN_USE" -> ACCOUNT_EXISTS_DIFFERENT_METHOD_MESSAGE
            "ERROR_USER_DISABLED" -> INVALID_CREDENTIALS_MESSAGE
            else -> GENERIC_ERROR_MESSAGE
        }
    }

    fun mapDeleteAccountException(throwable: Throwable): String {
        if (isNetworkOrConnectionError(throwable)) return NETWORK_ERROR_MESSAGE
        if (isTooManyRequests(throwable)) return TOO_MANY_ATTEMPTS_MESSAGE
        if (findAuthErrorCode(throwable) == "ERROR_REQUIRES_RECENT_LOGIN") {
            return REQUIRES_RECENT_LOGIN_MESSAGE
        }
        return GENERIC_ERROR_MESSAGE
    }
}
