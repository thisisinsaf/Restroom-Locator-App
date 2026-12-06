package com.restroomfinder.app.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationDraft
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.repository.DraftRepository
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.GeoUtils
import com.restroomfinder.app.util.LocationValidator
import com.restroomfinder.app.util.LocationValidator.LocationFieldError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class AddLocationUiState(
    val userId: String = "",
    val name: String = "",
    val region: String = "",
    val category: String = "",
    val gender: GenderType = GenderType.UNISEX,
    val accessibility: Set<AccessibilityFeature> = emptySet(),
    val features: Set<String> = emptySet(),
    val directionsNote: String = "",
    val address: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val photoPaths: List<String> = emptyList(),
    val nameError: LocationFieldError? = null,
    val regionError: LocationFieldError? = null,
    val categoryError: LocationFieldError? = null,
    val generalError: String? = null,
    val draftRestored: Boolean = false,
    val isSubmitting: Boolean = false,
    val duplicateWarning: RestroomLocation? = null,
    val submittedSuccess: Boolean = false,
    val queuedOfflineSuccess: Boolean = false
) {
    val canSubmit: Boolean
        get() = !isSubmitting && LocationValidator.isFormValid(name, region, category)
}

@HiltViewModel
class AddLocationViewModel @Inject constructor(
    private val locationRepository: LocationRepository,
    private val draftRepository: DraftRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddLocationUiState())
    val uiState: StateFlow<AddLocationUiState> = _uiState.asStateFlow()

    private var loadedUserId: String? = null

    fun initializeForUser(userId: String) {
        if (userId.isBlank() || loadedUserId == userId) return
        loadedUserId = userId
        _uiState.update { it.copy(userId = userId) }

        viewModelScope.launch {
            val saved = draftRepository.loadDraft(userId)
            if (saved != null) {
                _uiState.update {
                    it.copy(
                        userId = userId,
                        name = saved.name,
                        region = saved.region,
                        category = saved.category,
                        gender = saved.gender,
                        accessibility = saved.accessibility,
                        features = saved.features.toSet(),
                        directionsNote = saved.directionsNote,
                        address = saved.address,
                        lat = saved.lat,
                        lng = saved.lng,
                        photoPaths = saved.photoPaths,
                        draftRestored = true
                    )
                }
            }
        }
    }

    fun onNameChanged(name: String) {
        _uiState.update {
            val err = if (name.isBlank()) LocationFieldError.NAME_REQUIRED else LocationValidator.validateName(name)
            it.copy(name = name, nameError = err, generalError = null)
        }
        autosaveDraft()
    }

    fun onRegionSelected(region: String) {
        _uiState.update {
            it.copy(region = region, regionError = LocationValidator.validateRegion(region), generalError = null)
        }
        autosaveDraft()
    }

    fun onCategorySelected(category: String) {
        _uiState.update {
            it.copy(category = category, categoryError = LocationValidator.validateCategory(category), generalError = null)
        }
        autosaveDraft()
    }

    fun onGenderSelected(gender: GenderType) {
        _uiState.update { it.copy(gender = gender) }
        autosaveDraft()
    }

    fun onToggleAccessibility(feature: AccessibilityFeature) {
        _uiState.update { state ->
            val updated = if (feature in state.accessibility) {
                state.accessibility - feature
            } else {
                state.accessibility + feature
            }
            state.copy(accessibility = updated)
        }
        autosaveDraft()
    }

    fun onToggleFeature(feature: String) {
        _uiState.update { state ->
            val updated = if (feature in state.features) {
                state.features - feature
            } else {
                state.features + feature
            }
            state.copy(features = updated)
        }
        autosaveDraft()
    }

    fun onDirectionsNoteChanged(note: String) {
        _uiState.update { it.copy(directionsNote = note) }
        autosaveDraft()
    }

    fun onAddressChanged(address: String) {
        _uiState.update { it.copy(address = address) }
        autosaveDraft()
    }

    fun onCoordinatesUpdated(lat: Double, lng: Double) {
        _uiState.update { it.copy(lat = lat, lng = lng, generalError = null) }
        autosaveDraft()
    }

    fun onPhotoAdded(localFilePath: String) {
        _uiState.update { state ->
            if (state.photoPaths.size >= LocationValidator.MAX_PHOTOS) return@update state
            state.copy(photoPaths = state.photoPaths + localFilePath)
        }
        autosaveDraft()
    }

    fun onPhotoRemoved(localFilePath: String) {
        _uiState.update { state ->
            state.copy(photoPaths = state.photoPaths - localFilePath)
        }
        autosaveDraft()
    }

    fun dismissDuplicateWarning() {
        _uiState.update { it.copy(duplicateWarning = null) }
    }

    fun submit(submitterName: String, isOnline: Boolean) {
        val state = _uiState.value
        if (state.isSubmitting) return

        val nameErr = LocationValidator.validateName(state.name)
        val regionErr = LocationValidator.validateRegion(state.region)
        val catErr = LocationValidator.validateCategory(state.category)

        if (nameErr != null || regionErr != null || catErr != null) {
            _uiState.update {
                it.copy(nameError = nameErr, regionError = regionErr, categoryError = catErr)
            }
            return
        }

        if (!isOnline) {
            queueOffline(state, possibleDuplicateOf = null)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, generalError = null) }

            val targetLat = state.lat ?: GeoUtils.DEFAULT_DHAKA_LAT
            val targetLng = state.lng ?: GeoUtils.DEFAULT_DHAKA_LNG
            val duplicates = locationRepository.findPotentialDuplicates(state.name, targetLat, targetLng)
            if (duplicates.isNotEmpty()) {
                _uiState.update {
                    it.copy(isSubmitting = false, duplicateWarning = duplicates.first())
                }
                return@launch
            }

            performOnlineSubmit(state, submitterName, possibleDuplicateOf = null)
        }
    }

    fun confirmSubmitWithDuplicate(submitterName: String) {
        val state = _uiState.value
        val duplicateId = state.duplicateWarning?.id
        _uiState.update { it.copy(duplicateWarning = null, isSubmitting = true, generalError = null) }
        viewModelScope.launch {
            performOnlineSubmit(state, submitterName, possibleDuplicateOf = duplicateId)
        }
    }

    fun resetAfterSuccess() {
        val uid = _uiState.value.userId
        _uiState.value = AddLocationUiState(userId = uid)
    }

    private suspend fun performOnlineSubmit(
        state: AddLocationUiState,
        submitterName: String,
        possibleDuplicateOf: String?
    ) {
        val photoBytes = state.photoPaths.mapNotNull { path ->
            val file = File(path)
            if (file.exists()) runCatching { file.readBytes() }.getOrNull() else null
        }

        val location = RestroomLocation(
            name = state.name.trim(),
            region = state.region.trim(),
            category = state.category.trim(),
            gender = state.gender,
            accessibility = state.accessibility,
            features = state.features.toList(),
            directionsNote = state.directionsNote.trim(),
            address = state.address.trim(),
            lat = state.lat ?: GeoUtils.DEFAULT_DHAKA_LAT,
            lng = state.lng ?: GeoUtils.DEFAULT_DHAKA_LNG,
            status = LocationStatus.PENDING,
            possibleDuplicateOf = possibleDuplicateOf,
            submittedBy = state.userId,
            submitterName = submitterName
        )

        when (val result = locationRepository.submitLocation(location, photoBytes)) {
            is AppResult.Success -> {
                if (state.userId.isNotBlank()) {
                    draftRepository.clearDraft(state.userId)
                }
                _uiState.update {
                    it.copy(isSubmitting = false, submittedSuccess = true)
                }
            }
            is AppResult.Error -> {
                if (result.message == AuthErrorMapper.NETWORK_ERROR_MESSAGE) {
                    queueOffline(state, possibleDuplicateOf)
                } else {
                    _uiState.update {
                        it.copy(isSubmitting = false, generalError = result.message)
                    }
                }
            }
        }
    }

    private fun queueOffline(state: AddLocationUiState, possibleDuplicateOf: String?) {
        viewModelScope.launch {
            draftRepository.enqueueOfflineSubmission(state.toDraft(possibleDuplicateOf))
            _uiState.update {
                it.copy(isSubmitting = false, queuedOfflineSuccess = true)
            }
        }
    }

    private fun autosaveDraft() {
        val state = _uiState.value
        if (state.userId.isBlank()) return
        viewModelScope.launch {
            draftRepository.saveDraft(state.toDraft(possibleDuplicateOf = null))
        }
    }

    private fun AddLocationUiState.toDraft(possibleDuplicateOf: String?): LocationDraft =
        LocationDraft(
            userId = userId,
            name = name,
            region = region,
            category = category,
            gender = gender,
            accessibility = accessibility,
            features = features.toList(),
            directionsNote = directionsNote,
            address = address,
            lat = lat,
            lng = lng,
            photoPaths = photoPaths,
            possibleDuplicateOf = possibleDuplicateOf
        )
}
