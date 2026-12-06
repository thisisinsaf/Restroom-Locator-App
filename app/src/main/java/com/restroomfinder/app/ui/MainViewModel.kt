package com.restroomfinder.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.messaging.FirebaseMessaging
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.domain.repository.NotificationRepository
import com.restroomfinder.app.domain.repository.ThemePreferencesRepository
import com.restroomfinder.app.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val authRepository: AuthRepository,
    private val notificationRepository: NotificationRepository,
    private val userRepository: UserRepository
) : ViewModel() {

    val themePreference: StateFlow<ThemePreference> =
        themePreferencesRepository.themePreference.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ThemePreference.SYSTEM
        )

    val sessionState: StateFlow<SessionState> =
        authRepository.sessionState.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SessionState.Initializing
        )

    val unreadAlertsCount: StateFlow<Int> =
        authRepository.sessionState
            .flatMapLatest { state ->
                if (state is SessionState.Authenticated) {
                    notificationRepository.observeUnreadCount(
                        uid = state.user.uid,
                        isReviewer = state.user.canAccessReviewQueue
                    )
                } else {
                    flowOf(0)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = 0
            )

    fun syncFcmToken(uid: String) {
        if (uid.isBlank() || uid.startsWith("dev_")) return
        viewModelScope.launch {
            val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
            if (!token.isNullOrBlank()) {
                userRepository.updateFcmToken(uid, token)
            }
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            themePreferencesRepository.setThemePreference(preference)
        }
    }

    fun sendVerificationEmail() {
        viewModelScope.launch {
            authRepository.sendEmailVerification()
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }
}
