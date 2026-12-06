package com.restroomfinder.app.data.remote

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

/**
 * Maps ALL backend exceptions to strictly generic, user-safe messages.
 *
 * Security invariants:
 * 1. NEVER expose backend/provider names ("Firebase", "Firestore", error codes, stack traces).
 * 2. Wrong password and unregistered email MUST return the exact same message so attackers
 *    cannot enumerate registered email addresses.
 */
object AuthErrorMapper {

    const val INVALID_CREDENTIALS_MESSAGE = "Incorrect email or password"
    const val GENERIC_ERROR_MESSAGE = "Something went wrong, try again"
    const val NETWORK_ERROR_MESSAGE = "Network connection error. Please check your internet and try again"
    const val TOO_MANY_ATTEMPTS_MESSAGE = "Too many attempts. Please wait a moment and try again"
    const val REGISTRATION_CONFLICT_MESSAGE = "Unable to create account with these details. Try logging in or resetting your password"
    const val WEAK_PASSWORD_MESSAGE = "Password must be at least 8 characters long"

    fun mapLoginException(throwable: Throwable): String = when (throwable) {
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> INVALID_CREDENTIALS_MESSAGE
        is FirebaseNetworkException -> NETWORK_ERROR_MESSAGE
        is FirebaseTooManyRequestsException -> TOO_MANY_ATTEMPTS_MESSAGE
        else -> GENERIC_ERROR_MESSAGE
    }

    fun mapRegisterException(throwable: Throwable): String = when (throwable) {
        is FirebaseAuthUserCollisionException -> REGISTRATION_CONFLICT_MESSAGE
        is FirebaseAuthWeakPasswordException -> WEAK_PASSWORD_MESSAGE
        is FirebaseAuthInvalidCredentialsException -> INVALID_CREDENTIALS_MESSAGE
        is FirebaseNetworkException -> NETWORK_ERROR_MESSAGE
        is FirebaseTooManyRequestsException -> TOO_MANY_ATTEMPTS_MESSAGE
        else -> GENERIC_ERROR_MESSAGE
    }

    /**
     * For password reset, unknown emails (`FirebaseAuthInvalidUserException`) are intentionally
     * treated as non-errors by the caller so we never reveal whether an email is registered.
     */
    fun shouldSwallowPasswordResetError(throwable: Throwable): Boolean =
        throwable is FirebaseAuthInvalidUserException

    fun mapPasswordResetException(throwable: Throwable): String = when (throwable) {
        is FirebaseNetworkException -> NETWORK_ERROR_MESSAGE
        is FirebaseTooManyRequestsException -> TOO_MANY_ATTEMPTS_MESSAGE
        else -> GENERIC_ERROR_MESSAGE
    }
}
