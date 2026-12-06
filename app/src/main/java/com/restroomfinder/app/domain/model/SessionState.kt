package com.restroomfinder.app.domain.model

sealed interface SessionState {
    data object Initializing : SessionState
    data class Authenticated(val user: User) : SessionState
    data object Guest : SessionState
    data object Unauthenticated : SessionState
}
