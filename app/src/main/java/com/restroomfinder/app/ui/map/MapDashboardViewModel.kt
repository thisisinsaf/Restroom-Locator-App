package com.restroomfinder.app.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.MapStyleOption
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.GeoUtils
import com.restroomfinder.app.util.MapFilterEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RateDialogUiState(
    val locationId: String = "",
    val locationName: String = "",
    val selectedStars: Int = 0,
    val existingStars: Int? = null,
    val comment: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class ManualStartPoint(
    val label: String,
    val lat: Double,
    val lng: Double
)

object DhakaStartPoints {
    val presets = listOf(
        ManualStartPoint("Gulshan 2 Circle", 23.7946, 90.4143),
        ManualStartPoint("Banani Road 11", 23.7937, 90.4066),
        ManualStartPoint("Badda Link Road", 23.7806, 90.4254),
        ManualStartPoint("Dhanmondi 27", 23.7561, 90.3752),
        ManualStartPoint("Uttara Sector 7", 23.8692, 90.4004)
    )
}

data class MapDashboardUiState(
    val isLoading: Boolean = true,
    val locations: List<RestroomLocation> = emptyList(),
    val filter: LocationFilter = LocationFilter(),
    val mapStyle: MapStyleOption = MapStyleOption.STREETS,
    val selectedLocation: RestroomLocation? = null,
    val userLat: Double? = null,
    val userLng: Double? = null,
    val manualStartPoint: ManualStartPoint? = null,
    val activeWalkingRoute: WalkingRoute? = null,
    val routeDestinationName: String? = null,
    val isRouteLoading: Boolean = false,
    val routeError: String? = null,
    val accessibilityFlagSubmitted: Boolean = false
) {
    val activeFilterCount: Int
        get() = listOf(
            filter.femaleFriendlyOnly,
            filter.accessibleOnly || filter.requiredAccessibility.isNotEmpty(),
            filter.selectedGenders.isNotEmpty(),
            !filter.category.isNullOrBlank(),
            filter.openNowOnly,
            filter.minRating > 0
        ).count { it }
}

@HiltViewModel
class MapDashboardViewModel @Inject constructor(
    private val locationRepository: LocationRepository
) : ViewModel() {

    private val filterState = MutableStateFlow(LocationFilter())
    private val mapStyleState = MutableStateFlow(MapStyleOption.STREETS)
    private val selectedLocationId = MutableStateFlow<String?>(null)
    private val userCoords = MutableStateFlow<Pair<Double, Double>?>(null)
    private val manualStartState = MutableStateFlow<ManualStartPoint?>(null)
    private val routeState = MutableStateFlow<RouteHolder>(RouteHolder())
    private val flagSubmittedState = MutableStateFlow(false)

    private data class RouteHolder(
        val route: WalkingRoute? = null,
        val destination: RestroomLocation? = null,
        val destinationName: String? = null,
        val isLoading: Boolean = false,
        val error: String? = null
    )

    private val _rateDialogState = MutableStateFlow<RateDialogUiState?>(null)
    val rateDialogState: StateFlow<RateDialogUiState?> = _rateDialogState.asStateFlow()

    private val _ratingSavedEvent = MutableStateFlow(false)
    val ratingSavedEvent: StateFlow<Boolean> = _ratingSavedEvent.asStateFlow()

    private val approvedLocationsFlow = locationRepository.observeApprovedLocations()

    val uiState: StateFlow<MapDashboardUiState> =
        combine(
            approvedLocationsFlow,
            filterState,
            mapStyleState,
            selectedLocationId,
            userCoords,
            manualStartState,
            routeState,
            flagSubmittedState
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val allApproved = values[0] as List<RestroomLocation>
            val filter = values[1] as LocationFilter
            val style = values[2] as MapStyleOption
            val selectedId = values[3] as String?
            @Suppress("UNCHECKED_CAST")
            val coords = values[4] as Pair<Double, Double>?
            val manualStart = values[5] as ManualStartPoint?
            val routeHolder = values[6] as RouteHolder
            val flagSubmitted = values[7] as Boolean

            val filtered = MapFilterEngine.filterApproved(allApproved, filter)
            val selected = selectedId?.let { id ->
                filtered.firstOrNull { it.id == id } ?: allApproved.firstOrNull { it.id == id }
            }

            MapDashboardUiState(
                isLoading = false,
                locations = filtered,
                filter = filter,
                mapStyle = style,
                selectedLocation = selected,
                userLat = coords?.first,
                userLng = coords?.second,
                manualStartPoint = manualStart,
                activeWalkingRoute = routeHolder.route,
                routeDestinationName = routeHolder.destinationName,
                isRouteLoading = routeHolder.isLoading,
                routeError = routeHolder.error,
                accessibilityFlagSubmitted = flagSubmitted
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MapDashboardUiState(isLoading = true)
        )

    fun onSearchQueryChanged(query: String) {
        filterState.update { it.copy(query = query) }
    }

    fun toggleFemaleFilter() {
        filterState.update { it.copy(femaleFriendlyOnly = !it.femaleFriendlyOnly) }
    }

    fun toggleAccessibleFilter() {
        filterState.update {
            val next = !it.accessibleOnly
            it.copy(
                accessibleOnly = next,
                requiredAccessibility = if (next) it.requiredAccessibility else emptySet()
            )
        }
    }

    fun toggleGenderFilter(gender: GenderType) {
        filterState.update { state ->
            val updated = if (gender in state.selectedGenders) {
                state.selectedGenders - gender
            } else {
                state.selectedGenders + gender
            }
            state.copy(selectedGenders = updated)
        }
    }

    fun toggleAccessibilitySubOption(feature: AccessibilityFeature) {
        filterState.update { state ->
            val updated = if (feature in state.requiredAccessibility) {
                state.requiredAccessibility - feature
            } else {
                state.requiredAccessibility + feature
            }
            state.copy(
                requiredAccessibility = updated,
                accessibleOnly = updated.isNotEmpty() || state.accessibleOnly
            )
        }
    }

    fun selectCategoryFilter(category: String?) {
        filterState.update { state ->
            val next = if (state.category == category) null else category
            state.copy(category = next)
        }
    }

    fun toggleOpenNowFilter() {
        filterState.update { it.copy(openNowOnly = !it.openNowOnly) }
    }

    fun setMinRatingFilter(minRating: Int) {
        filterState.update { it.copy(minRating = minRating.coerceIn(0, 5)) }
    }

    fun clearFilters() {
        filterState.value = LocationFilter()
    }

    fun setMapStyle(style: MapStyleOption) {
        mapStyleState.value = style
    }

    fun selectLocation(location: RestroomLocation?) {
        selectedLocationId.value = location?.id
        flagSubmittedState.value = false
    }

    fun updateUserLocation(lat: Double, lng: Double) {
        userCoords.value = lat to lng
    }

    fun setManualStartPoint(startPoint: ManualStartPoint?) {
        manualStartState.value = startPoint
        val activeDestination = routeState.value.destination
        if (activeDestination != null) {
            loadInAppWalkingRoute(activeDestination)
        }
    }

    fun selectNearestRestroom(): RestroomLocation? {
        val current = uiState.value
        val (originLat, originLng) = resolveOrigin()
        val nearest = GeoUtils.findNearest(originLat, originLng, current.locations)
        if (nearest != null) {
            selectedLocationId.value = nearest.id
        }
        return nearest
    }

    private fun resolveOrigin(): Pair<Double, Double> {
        val gps = userCoords.value
        if (gps != null) return gps
        val manual = manualStartState.value
        if (manual != null) return manual.lat to manual.lng
        return GeoUtils.DEFAULT_DHAKA_LAT to GeoUtils.DEFAULT_DHAKA_LNG
    }

    fun loadInAppWalkingRoute(destination: RestroomLocation) {
        val (originLat, originLng) = resolveOrigin()

        viewModelScope.launch {
            routeState.value = RouteHolder(
                destination = destination,
                destinationName = destination.name,
                isLoading = true
            )
            when (
                val result = locationRepository.getWalkingRoute(
                    originLat = originLat,
                    originLng = originLng,
                    destLat = destination.lat,
                    destLng = destination.lng
                )
            ) {
                is AppResult.Success -> {
                    routeState.value = RouteHolder(
                        route = result.data,
                        destination = destination,
                        destinationName = destination.name,
                        isLoading = false
                    )
                }
                is AppResult.Error -> {
                    routeState.value = RouteHolder(
                        destination = destination,
                        destinationName = destination.name,
                        isLoading = false,
                        error = result.message
                    )
                }
            }
        }
    }

    fun clearWalkingRoute() {
        routeState.value = RouteHolder()
    }

    // --- Phase 10: Flag Incorrect Accessibility Info ---
    fun flagIncorrectAccessibility(
        locationId: String,
        userId: String,
        feature: AccessibilityFeature,
        note: String
    ) {
        viewModelScope.launch {
            val desc = "Accessibility flag [${feature.wireValue}]: ${note.trim().ifBlank { "Needs reviewer verification" }}"
            val result = locationRepository.submitReport(
                locationId = locationId,
                uid = userId,
                issueType = ReportIssueType.WRONG_INFO,
                description = desc
            )
            if (result is AppResult.Success) {
                flagSubmittedState.value = true
            }
        }
    }

    // --- Phase 6: Rating Sheet ---
    fun openRateSheet(location: RestroomLocation, userId: String) {
        _rateDialogState.value = RateDialogUiState(
            locationId = location.id,
            locationName = location.name
        )
        viewModelScope.launch {
            val existing = locationRepository.getUserRating(location.id, userId)
            if (existing != null) {
                _rateDialogState.update { current ->
                    current?.copy(
                        selectedStars = existing.stars,
                        existingStars = existing.stars,
                        comment = existing.comment
                    )
                }
            }
        }
    }

    fun onRateStarsSelected(stars: Int) {
        _rateDialogState.update { it?.copy(selectedStars = stars.coerceIn(1, 5), errorMessage = null) }
    }

    fun onRateCommentChanged(comment: String) {
        _rateDialogState.update { it?.copy(comment = comment, errorMessage = null) }
    }

    fun submitRating(userId: String) {
        val state = _rateDialogState.value ?: return
        if (state.isSubmitting || state.selectedStars !in 1..5) return

        viewModelScope.launch {
            _rateDialogState.update { it?.copy(isSubmitting = true, errorMessage = null) }
            when (
                val result = locationRepository.submitOrUpdateRating(
                    locationId = state.locationId,
                    uid = userId,
                    stars = state.selectedStars,
                    comment = state.comment
                )
            ) {
                is AppResult.Success -> {
                    _rateDialogState.value = null
                    _ratingSavedEvent.value = true
                }
                is AppResult.Error -> {
                    _rateDialogState.update { it?.copy(isSubmitting = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun dismissRateSheet() {
        _rateDialogState.value = null
    }

    fun consumeRatingSavedEvent() {
        _ratingSavedEvent.value = false
    }
}
