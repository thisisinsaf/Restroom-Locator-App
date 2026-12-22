package com.restroomfinder.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.domain.repository.UserRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.AuthValidator
import com.restroomfinder.app.util.AuthValidator.ValidationError
import com.restroomfinder.app.util.ImageUploadValidator.ImageValidationError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditProfileUiState(
    val name: String = "",
    val avatarUrl: String? = null,
    val nameError: ValidationError? = null,
    val avatarValidationError: ImageValidationError? = null,
    val generalError: String? = null,
    val isSaving: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val saveSucceeded: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository
) : ViewModel() {

    val currentUser: StateFlow<User?> =
        authRepository.currentUser.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )

    private val refreshTick = MutableStateFlow(0)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /**
     * `null` = still loading (first snapshot not received yet), so the UI never flashes
     * "No contributions yet" before real data arrives.
     *
     * We key the Firestore listener on the user's UID only (`distinctUntilChanged`). Previously,
     * every `users/{uid}` update (points, `locationsAdded` increment from the Cloud Function,
     * FCM token sync, etc.) re-emitted the user object and tore down + recreated the
     * contributions listener, causing a visible flicker.
     */
    val contributions: StateFlow<List<RestroomLocation>?> =
        combine(
            authRepository.currentUser
                .map { user -> user?.uid?.takeIf { it.isNotBlank() } }
                .distinctUntilChanged(),
            refreshTick
        ) { uid, _ -> uid }
            .flatMapLatest { uid ->
                if (uid == null) {
                    flowOf(emptyList())
                } else {
                    userRepository.observeUserContributions(uid)
                }
            }
            .distinctUntilChanged()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = null
            )

    fun refreshContributions() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            refreshTick.update { it + 1 }
            delay(450L)
            _isRefreshing.value = false
        }
    }

    private val _editState = MutableStateFlow(EditProfileUiState())
    val editState: StateFlow<EditProfileUiState> = _editState.asStateFlow()

    fun loadForEdit(user: User) {
        _editState.value = EditProfileUiState(
            name = user.name,
            avatarUrl = user.avatarUrl
        )
    }

    fun onEditNameChanged(name: String) {
        _editState.update { state ->
            val liveError = if (name.isBlank()) {
                ValidationError.NAME_REQUIRED
            } else {
                AuthValidator.validateName(name)
            }
            state.copy(name = name, nameError = liveError, generalError = null)
        }
    }

    fun saveProfile(uid: String) {
        val current = _editState.value
        if (current.isSaving || current.isUploadingAvatar) return

        val nameErr = AuthValidator.validateName(current.name)
        if (nameErr != null) {
            _editState.update { it.copy(nameError = nameErr, generalError = null) }
            return
        }

        viewModelScope.launch {
            _editState.update { it.copy(isSaving = true, generalError = null) }
            when (val result = userRepository.updateProfile(uid, current.name.trim())) {
                is AppResult.Success -> {
                    _editState.update { it.copy(isSaving = false, saveSucceeded = true) }
                }
                is AppResult.Error -> {
                    _editState.update { it.copy(isSaving = false, generalError = result.message) }
                }
            }
        }
    }

    fun onAvatarValidationFailed(error: ImageValidationError) {
        _editState.update {
            it.copy(avatarValidationError = error, generalError = null)
        }
    }

    fun onAvatarDecodeFailed(message: String) {
        _editState.update {
            it.copy(avatarValidationError = null, generalError = message)
        }
    }

    fun uploadCompressedAvatar(uid: String, bytes: ByteArray, mimeType: String) {
        if (_editState.value.isUploadingAvatar) return
        viewModelScope.launch {
            _editState.update {
                it.copy(
                    isUploadingAvatar = true,
                    avatarValidationError = null,
                    generalError = null
                )
            }
            when (val result = userRepository.uploadAvatar(uid, bytes, mimeType)) {
                is AppResult.Success -> {
                    _editState.update {
                        it.copy(isUploadingAvatar = false, avatarUrl = result.data)
                    }
                }
                is AppResult.Error -> {
                    _editState.update {
                        it.copy(isUploadingAvatar = false, generalError = result.message)
                    }
                }
            }
        }
    }

    fun removeAvatar(uid: String) {
        if (_editState.value.isUploadingAvatar) return
        viewModelScope.launch {
            _editState.update {
                it.copy(
                    isUploadingAvatar = true,
                    avatarValidationError = null,
                    generalError = null
                )
            }
            when (val result = userRepository.removeAvatar(uid)) {
                is AppResult.Success -> {
                    _editState.update { it.copy(isUploadingAvatar = false, avatarUrl = null) }
                }
                is AppResult.Error -> {
                    _editState.update { it.copy(isUploadingAvatar = false, generalError = result.message) }
                }
            }
        }
    }

    fun consumeSaveSuccess() {
        _editState.update { it.copy(saveSucceeded = false) }
    }
}
