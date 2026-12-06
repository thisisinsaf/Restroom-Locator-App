package com.restroomfinder.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.domain.repository.ThemePreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val authRepository: AuthRepository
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
