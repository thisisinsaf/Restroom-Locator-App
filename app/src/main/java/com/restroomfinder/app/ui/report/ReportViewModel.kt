package com.restroomfinder.app.ui.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.util.AppResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReportUiState(
    val selectedType: ReportIssueType = ReportIssueType.DIRTY,
    val description: String = "",
    val descriptionRequiredError: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val submittedSuccess: Boolean = false
)

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val locationRepository: LocationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportUiState())
    val uiState: StateFlow<ReportUiState> = _uiState.asStateFlow()

    fun onIssueTypeSelected(type: ReportIssueType) {
        _uiState.update {
            it.copy(
                selectedType = type,
                descriptionRequiredError = false,
                errorMessage = null
            )
        }
    }

    fun onDescriptionChanged(description: String) {
        _uiState.update {
            it.copy(
                description = description,
                descriptionRequiredError = false,
                errorMessage = null
            )
        }
    }

    fun submitReport(locationId: String, userId: String) {
        val current = _uiState.value
        if (current.isSubmitting) return

        // Require an explanation when "Other" is selected
        if (current.selectedType == ReportIssueType.OTHER && current.description.trim().isEmpty()) {
            _uiState.update { it.copy(descriptionRequiredError = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (
                val result = locationRepository.submitReport(
                    locationId = locationId,
                    uid = userId,
                    issueType = current.selectedType,
                    description = current.description
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isSubmitting = false, submittedSuccess = true) }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = result.message) }
                }
            }
        }
    }
}
