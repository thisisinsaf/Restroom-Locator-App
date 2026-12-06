package com.restroomfinder.app.util

/**
 * Safe wrapper for domain/repository outcomes.
 * Messages in [Error] must always be user-safe generic messages (never raw backend/Firebase errors).
 */
sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Error(val message: String) : AppResult<Nothing>
}

/**
 * Standard unidirectional UI state for screen-level StateFlows.
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data object Empty : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
