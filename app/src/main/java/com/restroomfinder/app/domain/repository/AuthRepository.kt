package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val sessionState: Flow<SessionState>
    val currentUser: Flow<User?>
    val isAuthenticated: Boolean
    val currentUserId: String?

    suspend fun login(email: String, password: String): AppResult<User>
    suspend fun loginWithGoogle(idToken: String): AppResult<User>
    suspend fun register(name: String, email: String, password: String): AppResult<User>
    suspend fun sendPasswordResetEmail(email: String): AppResult<Unit>
    suspend fun sendEmailVerification(): AppResult<Unit>
    suspend fun continueAsGuest()
    suspend fun logout()
    suspend fun deleteAccount(): AppResult<Unit> = AppResult.Success(Unit)
}
