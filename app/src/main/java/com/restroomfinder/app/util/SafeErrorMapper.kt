package com.restroomfinder.app.util

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Phase 11: Backend-agnostic error sanitizer ensuring no screen ever displays raw
 * backend vendor names, stack traces, or internal error codes.
 */
object SafeErrorMapper {

    const val NETWORK_ERROR =
        "Unable to connect. Please check your internet connection and try again."
    const val PERMISSION_ERROR =
        "You don't have permission to perform this action."
    const val RATE_LIMIT_ERROR =
        "Too many requests. Please wait a moment and try again."
    const val GENERIC_ERROR =
        "Something went wrong. Please try again."

    private val FORBIDDEN_TOKENS = listOf(
        "firebase",
        "firestore",
        "grpc",
        "mapbox",
        "com.google.",
        "java.lang.",
        "kotlinx.",
        "http 4",
        "http 5",
        "exception",
        "permission_denied",
        "unavailable:"
    )

    fun sanitize(throwable: Throwable?, fallback: String = GENERIC_ERROR): String {
        if (throwable == null) return fallback
        if (hasNetworkCause(throwable)) return NETWORK_ERROR

        val raw = throwable.message?.trim().orEmpty()
        val lower = raw.lowercase()
        return when {
            lower.contains("resource-exhausted") || lower.contains("too many requests") -> RATE_LIMIT_ERROR
            lower.contains("permission-denied") || lower.contains("permission_denied") -> PERMISSION_ERROR
            isSafeUserMessage(raw) -> raw
            else -> fallback
        }
    }

    fun isSafeUserMessage(message: String): Boolean {
        val trimmed = message.trim()
        if (trimmed.isEmpty() || trimmed.length > 180) return false
        val lower = trimmed.lowercase()
        return FORBIDDEN_TOKENS.none { lower.contains(it) }
    }

    private fun hasNetworkCause(throwable: Throwable): Boolean {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 8) {
            if (current is IOException ||
                current is ConnectException ||
                current is SocketTimeoutException ||
                current is UnknownHostException
            ) {
                return true
            }
            val msg = current.message?.lowercase().orEmpty()
            if (msg.contains("unable to resolve host") ||
                msg.contains("failed to connect") ||
                msg.contains("network error") ||
                msg.contains("timeout")
            ) {
                return true
            }
            current = current.cause
            depth++
        }
        return false
    }
}
