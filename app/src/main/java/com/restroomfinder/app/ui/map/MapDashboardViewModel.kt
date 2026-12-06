package com.restroomfinder.app.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.MapStyleOption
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

data class MapDashboardUiState(
    val isLoading: Boolean = true,
    val locations: List<RestroomLocation> = emptyList(),
    val filter: LocationFilter = LocationFilter(),
    val mapStyle: MapStyleOption = MapStyleOption.STREETS,
    val selectedLocation: RestroomLocation? = null,
    val userLat: Double? = null,
    val userLng: Double? = null,
    val activeWalkingRoute: WalkingRoute? = null,
    val isRouteLoading: Boolean = false,
    val routeError: String? = null
)

@HiltViewModel
class MapDashboardViewModel @Inject constructor(
    private val locationRepository: LocationRepository
) : ViewModel() {

    private val filterState = MutableStateFlow(LocationFilter())
    private val mapStyleState = MutableStateFlow(MapStyleOption.STREETS)
    private val selectedLocationId = MutableStateFlow<String?>(null)
    private val userCoords = MutableStateFlow<Pair<Double, Double>?>(null)
    private val routeState = MutableStateFlow<Triple<WalkingRoute?, Boolean, String?>>(Triple(null, false, null))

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
            routeState
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val allApproved = values[0] as List<RestroomLocation>
            val filter = values[1] as LocationFilter
            val style = values[2] as MapStyleOption
            val selectedId = values[3] as String?
            @Suppress("UNCHECKED_CAST")
            val coords = values[4] as Pair<Double, Double>?
            @Suppress("UNCHECKED_CAST")
            val routeTriple = values[5] as Triple<WalkingRoute?, Boolean, String?>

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
                activeWalkingRoute = routeTriple.first,
                isRouteLoading = routeTriple.second,
                routeError = routeTriple.third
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
        filterState.update { it.copy(accessibleOnly = !it.accessibleOnly) }
    }

    fun clearFilters() {
        filterState.value = LocationFilter()
    }

    fun setMapStyle(style: MapStyleOption) {
        mapStyleState.value = style
    }

    fun selectLocation(location: RestroomLocation?) {
        selectedLocationId.value = location?.id
        if (location == null) {
            clearWalkingRoute()
        }
    }

    fun updateUserLocation(lat: Double, lng: Double) {
        userCoords.value = lat to lng
    }

    fun selectNearestRestroom(): RestroomLocation? {
        val current = uiState.value
        val originLat = current.userLat ?: GeoUtils.DEFAULT_DHAKA_LAT
        val originLng = current.userLng ?: GeoUtils.DEFAULT_DHAKA_LNG
        val nearest = GeoUtils.findNearest(originLat, originLng, current.locations)
        if (nearest != null) {
            selectedLocationId.value = nearest.id
        }
        return nearest
    }

    fun loadInAppWalkingRoute(destination: RestroomLocation) {
        val originLat = userCoords.value?.first ?: GeoUtils.DEFAULT_DHAKA_LAT
        val originLng = userCoords.value?.second ?: GeoUtils.DEFAULT_DHAKA_LNG

        viewModelScope.launch {
            routeState.value = Triple(null, true, null)
            when (
                val result = locationRepository.getWalkingRoute(
                    originLat = originLat,
                    originLng = originLng,
                    destLat = destination.lat,
                    destLng = destination.lng
                )
            ) {
                is AppResult.Success -> routeState.value = Triple(result.data, false, null)
                is AppResult.Error -> routeState.value = Triple(null, false, result.message)
            }
        }
    }

    fun clearWalkingRoute() {
        routeState.value = Triple(null, false, null)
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
