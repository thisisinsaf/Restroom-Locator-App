package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUser: Flow<User?>
    val isAuthenticated: Boolean
    val currentUserId: String?

    suspend fun login(email: String, password: String): AppResult<User>
    suspend fun register(name: String, email: String, password: String): AppResult<User>
    suspend fun sendPasswordResetEmail(email: String): AppResult<Unit>
    suspend fun sendEmailVerification(): AppResult<Unit>
    suspend fun logout()
}
