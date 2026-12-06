package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    fun observeUserProfile(uid: String): Flow<User?>
    fun observeUserContributions(uid: String): Flow<List<RestroomLocation>>
    suspend fun updateProfile(uid: String, name: String): AppResult<Unit>
    suspend fun uploadAvatar(uid: String, compressedImageBytes: ByteArray, mimeType: String): AppResult<String>
    suspend fun removeAvatar(uid: String): AppResult<Unit>
    suspend fun updateFcmToken(uid: String, token: String): AppResult<Unit>
}
