package com.restroomfinder.app.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Accessible
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Woman
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.gson.JsonPrimitive
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.Style
import com.mapbox.maps.dsl.cameraOptions
import com.mapbox.maps.extension.compose.MapEffect
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.annotation.generated.PointAnnotationGroup
import com.mapbox.maps.extension.compose.annotation.generated.PolylineAnnotationGroup
import com.mapbox.maps.extension.compose.style.MapStyle
import com.mapbox.maps.plugin.annotation.AnnotationConfig
import com.mapbox.maps.plugin.annotation.AnnotationSourceOptions
import com.mapbox.maps.plugin.annotation.ClusterOptions
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.locationcomponent.location
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.MapStyleOption
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.ui.components.AppTextButton
import com.restroomfinder.app.ui.components.CategoryIconSpec
import com.restroomfinder.app.ui.components.squashOnPress
import com.restroomfinder.app.util.GeoUtils

private val QUICK_DHAKA_REGIONS = listOf("Gulshan", "Banani", "Dhanmondi", "Uttara", "Mirpur")

/**
 * 05_Map_Dashboard: Mapbox Compose interactive map showing ONLY approved locations,
 * native marker clustering, Streets/Satellite style switcher, search bar, filter chips,
 * zoom controls, "My location", "Nearest restroom" FAB, and Location Detail bottom sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapDashboardScreen(
    uiState: MapDashboardUiState,
    isGuest: Boolean,
    onSearchQueryChanged: (String) -> Unit,
    onToggleFemaleFilter: () -> Unit,
    onToggleAccessibleFilter: () -> Unit,
    onToggleGenderFilter: (GenderType) -> Unit,
    onToggleAccessibilitySubOption: (AccessibilityFeature) -> Unit,
    onSelectCategoryFilter: (String?) -> Unit,
    onToggleOpenNowFilter: () -> Unit,
    onSetMinRatingFilter: (Int) -> Unit,
    onClearFilters: () -> Unit,
    onSelectManualStart: (ManualStartPoint) -> Unit,
    onFlagAccessibility: (RestroomLocation, AccessibilityFeature, String) -> Unit,
    onStyleSelected: (MapStyleOption) -> Unit,
    onSelectLocation: (RestroomLocation?) -> Unit,
    onSelectNearest: () -> RestroomLocation?,
    onUserLocationUpdated: (Double, Double) -> Unit,
    onDirectionsClick: (RestroomLocation) -> Unit,
    onClearRoute: () -> Unit,
    onLoginClick: () -> Unit,
    onRateClick: (RestroomLocation) -> Unit,
    onReportClick: (RestroomLocation) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var showStylePicker by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var hasAutoCenteredOnGps by rememberSaveable { mutableStateOf(false) }
    var showPermissionRationale by rememberSaveable { mutableStateOf(false) }
    var permissionDeniedBanner by rememberSaveable { mutableStateOf(false) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        permissionDeniedBanner = !granted
    }

    val mapViewportState = rememberMapViewportState {
        setCameraOptions {
            center(Point.fromLngLat(GeoUtils.DEFAULT_DHAKA_LNG, GeoUtils.DEFAULT_DHAKA_LAT))
            zoom(12.0)
        }
    }

    // Fetch last known location once permission is granted
    @SuppressLint("MissingPermission")
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            permissionDeniedBanner = false
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    onUserLocationUpdated(loc.latitude, loc.longitude)
                }
            }
        }
    }

    // Auto-center Mapbox camera smoothly the first time GPS permission is granted and coordinates arrive
    LaunchedEffect(hasLocationPermission, uiState.userLat, uiState.userLng) {
        val lat = uiState.userLat
        val lng = uiState.userLng
        if (hasLocationPermission && !hasAutoCenteredOnGps && lat != null && lng != null) {
            hasAutoCenteredOnGps = true
            mapViewportState.flyTo(
                cameraOptions {
                    center(Point.fromLngLat(lng, lat))
                    zoom(15.0)
                }
            )
        }
    }

    val nearestDistanceText = remember(
        uiState.locations,
        uiState.userLat,
        uiState.userLng,
        uiState.manualStartPoint
    ) {
        val originLat = uiState.userLat ?: uiState.manualStartPoint?.lat ?: GeoUtils.DEFAULT_DHAKA_LAT
        val originLng = uiState.userLng ?: uiState.manualStartPoint?.lng ?: GeoUtils.DEFAULT_DHAKA_LNG
        val nearest = GeoUtils.findNearest(originLat, originLng, uiState.locations)
        nearest?.let {
            val meters = GeoUtils.distanceMeters(originLat, originLng, it.lat, it.lng)
            GeoUtils.formatDistance(meters)
        }
    }

    val categoryBitmaps = remember(context) { MapMarkerBitmapFactory.createAllCategoryBitmaps(context) }
    val defaultPinBitmap = categoryBitmaps.getValue(CategoryIconSpec.PUBLIC)

    val styleUri = when (uiState.mapStyle) {
        MapStyleOption.STREETS -> Style.MAPBOX_STREETS
        MapStyleOption.SATELLITE -> Style.SATELLITE_STREETS
    }

    val locationById = remember(uiState.locations) {
        uiState.locations.associateBy { it.id }
    }

    val pointAnnotations = remember(uiState.locations, categoryBitmaps) {
        uiState.locations.map { loc ->
            val iconBitmap = categoryBitmaps[CategoryIconSpec.fromCategory(loc.category)] ?: defaultPinBitmap
            PointAnnotationOptions()
                .withPoint(Point.fromLngLat(loc.lng, loc.lat))
                .withIconImage(iconBitmap)
                .withIconSize(0.58)
                .withData(JsonPrimitive(loc.id))
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Mapbox Compose Map
        MapboxMap(
            modifier = Modifier.fillMaxSize(),
            mapViewportState = mapViewportState,
            style = { MapStyle(style = styleUri) }
        ) {
            // Enable Mapbox location puck when permission is granted
            MapEffect(hasLocationPermission) { mapView ->
                mapView.location.updateSettings {
                    enabled = hasLocationPermission
                    pulsingEnabled = hasLocationPermission
                }
            }

            // Clustered Point Annotations (re-attached automatically across style switches)
            PointAnnotationGroup(
                annotations = pointAnnotations,
                annotationConfig = AnnotationConfig(
                    annotationSourceOptions = AnnotationSourceOptions(
                        clusterOptions = ClusterOptions(
                            textColor = AndroidColor.WHITE,
                            textSize = 14.0,
                            circleRadius = 20.0,
                            clusterRadius = 48L,
                            clusterMaxZoom = 14L,
                            colorLevels = listOf(
                                Pair(15, AndroidColor.parseColor("#DC2626")),
                                Pair(5, AndroidColor.parseColor("#1D4ED8")),
                                Pair(0, AndroidColor.parseColor("#111827"))
                            )
                        )
                    )
                )
            ) {
                interactionsState
                    .onClicked { annotation ->
                        val id = annotation.getData()?.asString
                        val matched = id?.let { locationById[it] }
                        if (matched != null) {
                            onSelectLocation(matched)
                        }
                        true
                    }
                    .onClusterClicked { cluster ->
                        val geom = cluster.originalFeature.geometry() as? Point
                        if (geom != null) {
                            val nextZoom = (mapViewportState.cameraState?.zoom ?: 12.0) + 2.0
                            mapViewportState.flyTo(
                                cameraOptions {
                                    center(geom)
                                    zoom(nextZoom.coerceAtMost(18.0))
                                }
                            )
                        }
                        true
                    }
            }

            // Auto-fit Mapbox camera to walking route so start + destination both fit on screen
            val activeRoute = uiState.activeWalkingRoute
            MapEffect(activeRoute) { mapView ->
                if (activeRoute != null && activeRoute.coordinates.size >= 2) {
                    val pts = activeRoute.coordinates.map { (lat, lng) -> Point.fromLngLat(lng, lat) }
                    mapView.mapboxMap.cameraForCoordinates(
                        coordinates = pts,
                        camera = CameraOptions.Builder().build(),
                        coordinatesPadding = EdgeInsets(260.0, 90.0, 240.0, 90.0),
                        maxZoom = 17.0,
                        offset = null
                    ) { fittedCamera ->
                        mapViewportState.flyTo(fittedCamera)
                    }
                }
            }

            // In-app walking route polyline when active
            if (activeRoute != null && activeRoute.coordinates.size >= 2) {
                val routePoints = remember(activeRoute) {
                    activeRoute.coordinates.map { (lat, lng) -> Point.fromLngLat(lng, lat) }
                }
                PolylineAnnotationGroup(
                    annotations = listOf(
                        PolylineAnnotationOptions()
                            .withPoints(routePoints)
                            .withLineColor("#1D4ED8")
                            .withLineWidth(5.5)
                    )
                )
            }
        }

        // 2. Top Overlay: Search bar, Filter Chips, Guest / Permission banners
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 3. Search Expand: compact floating search pill that smoothly expands on tap/focus
            Surface(
                shape = RoundedCornerShape(if (isSearchExpanded) 20.dp else 28.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = if (isSearchExpanded) 6.dp else 3.dp,
                border = BorderStroke(
                    width = if (isSearchExpanded) 1.5.dp else 1.dp,
                    color = if (isSearchExpanded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (!isSearchExpanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clickable { isSearchExpanded = true }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.map_search_hint),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = uiState.filter.query.ifBlank {
                                    stringResource(R.string.map_search_hint)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (uiState.filter.query.isBlank()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.filter.query.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChanged("") },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.map_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = uiState.filter.query,
                            onValueChange = onSearchQueryChanged,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.map_search_hint),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        if (uiState.filter.query.isNotEmpty()) {
                                            onSearchQueryChanged("")
                                        } else {
                                            focusManager.clearFocus()
                                            isSearchExpanded = false
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.map_clear_search)
                                    )
                                }
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { if (it.isFocused) isSearchExpanded = true }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.map_search_quick_areas),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                QUICK_DHAKA_REGIONS.forEach { region ->
                                    AssistChip(
                                        onClick = {
                                            onSearchQueryChanged(region)
                                            focusManager.clearFocus()
                                            isSearchExpanded = false
                                        },
                                        label = { Text(region) },
                                        modifier = Modifier.squashOnPress()
                                    )
                                }
                            }

                            val matchingRestrooms = remember(uiState.locations, uiState.filter.query) {
                                uiState.locations.take(4)
                            }
                            if (matchingRestrooms.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.map_search_matching_restrooms),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                matchingRestrooms.forEach { loc ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clickable {
                                                focusManager.clearFocus()
                                                isSearchExpanded = false
                                                onSelectLocation(loc)
                                                mapViewportState.flyTo(
                                                    cameraOptions {
                                                        center(Point.fromLngLat(loc.lng, loc.lat))
                                                        zoom(15.5)
                                                    }
                                                )
                                            }
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Place,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = loc.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = listOf(loc.region, loc.category)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Filter Chips Row (Filters sheet, Female, Accessible, Open Now, 4+ ★)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    val count = uiState.activeFilterCount
                    FilterChip(
                        selected = count > 0,
                        onClick = { showFilterSheet = true },
                        leadingIcon = {
                            BadgedBox(
                                badge = {
                                    if (count > 0) {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ) {
                                            AnimatedContent(
                                                targetState = count,
                                                transitionSpec = {
                                                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.7f, animationSpec = tween(150)))
                                                        .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale = 0.7f))
                                                },
                                                label = "filter_badge_count"
                                            ) { c ->
                                                Text(text = c.toString())
                                            }
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.filters_title)) },
                        modifier = Modifier.squashOnPress()
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.filter.femaleFriendlyOnly,
                        onClick = onToggleFemaleFilter,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Woman,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.filter_female)) },
                        modifier = Modifier.squashOnPress()
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.filter.accessibleOnly || uiState.filter.requiredAccessibility.isNotEmpty(),
                        onClick = onToggleAccessibleFilter,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Accessible,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.filter_accessible)) },
                        modifier = Modifier.squashOnPress()
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.filter.openNowOnly,
                        onClick = onToggleOpenNowFilter,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.filters_open_now)) },
                        modifier = Modifier.squashOnPress()
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.filter.minRating >= 4,
                        onClick = {
                            onSetMinRatingFilter(if (uiState.filter.minRating >= 4) 0 else 4)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.filters_rating_plus, 4)) },
                        modifier = Modifier.squashOnPress()
                    )
                }
            }

            // Guest Banner
            if (isGuest) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.guest_banner_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        AppTextButton(
                            text = stringResource(R.string.auth_login_button),
                            onClick = onLoginClick
                        )
                    }
                }
            }

            // Location Permission Denied Banner
            if (permissionDeniedBanner) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.map_location_denied_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        AppTextButton(
                            text = stringResource(R.string.map_allow_location),
                            onClick = { showPermissionRationale = true }
                        )
                    }
                }
            }

            // Active Walking Route Card (09_Directions: ETA, turn-by-turn steps, manual start fallback)
            val route = uiState.activeWalkingRoute
            if (route != null) {
                WalkingDirectionsCard(
                    destinationName = uiState.routeDestinationName
                        ?: uiState.selectedLocation?.name
                        ?: stringResource(R.string.directions_default_destination),
                    route = route,
                    hasGpsPermission = hasLocationPermission,
                    selectedManualStart = uiState.manualStartPoint,
                    onSelectManualStart = onSelectManualStart,
                    onClose = onClearRoute
                )
            }
        }

        // 3. Right Floating Controls Stack (Layers, My Location, Zoom +, Zoom -)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallFloatingActionButton(
                onClick = { showStylePicker = true },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Icon(
                    imageVector = Icons.Outlined.Layers,
                    contentDescription = stringResource(R.string.map_style_title)
                )
            }

            SmallFloatingActionButton(
                onClick = {
                    if (!hasLocationPermission) {
                        showPermissionRationale = true
                    } else {
                        val lat = uiState.userLat ?: GeoUtils.DEFAULT_DHAKA_LAT
                        val lng = uiState.userLng ?: GeoUtils.DEFAULT_DHAKA_LNG
                        mapViewportState.flyTo(
                            cameraOptions {
                                center(Point.fromLngLat(lng, lat))
                                zoom(15.0)
                            }
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Icon(
                    imageVector = Icons.Outlined.MyLocation,
                    contentDescription = stringResource(R.string.map_my_location)
                )
            }

            SmallFloatingActionButton(
                onClick = {
                    val nextZoom = ((mapViewportState.cameraState?.zoom ?: 12.0) + 1.0).coerceAtMost(19.0)
                    mapViewportState.flyTo(cameraOptions { zoom(nextZoom) })
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.map_zoom_in)
                )
            }

            SmallFloatingActionButton(
                onClick = {
                    val nextZoom = ((mapViewportState.cameraState?.zoom ?: 12.0) - 1.0).coerceAtLeast(4.0)
                    mapViewportState.flyTo(cameraOptions { zoom(nextZoom) })
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = stringResource(R.string.map_zoom_out)
                )
            }
        }

        // 3b. Smart Recovery Pill when active filters/search return 0 matches
        val showNoMatchesPill = !uiState.isLoading &&
            uiState.locations.isEmpty() &&
            (uiState.activeFilterCount > 0 || uiState.filter.query.isNotBlank())

        AnimatedVisibility(
            visible = showNoMatchesPill,
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                onClick = {
                    onClearFilters()
                    onSearchQueryChanged("")
                },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp,
                modifier = Modifier.squashOnPress()
            ) {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FilterAltOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.map_no_matches_clear_filters),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // 4. Bottom-Right Extended FAB: "Nearest • 220 m"
        ExtendedFloatingActionButton(
            onClick = {
                val nearest = onSelectNearest()
                if (nearest != null) {
                    mapViewportState.flyTo(
                        cameraOptions {
                            center(Point.fromLngLat(nearest.lng, nearest.lat))
                            zoom(15.5)
                        }
                    )
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.NearMe,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    if (nearestDistanceText != null) {
                        stringResource(R.string.map_nearest_distance_fab, nearestDistanceText)
                    } else {
                        stringResource(R.string.map_nearest_restroom)
                    }
                )
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .squashOnPress()
        )
    }

    // 06_Map_Style_Picker Sheet
    if (showStylePicker) {
        MapStylePickerSheet(
            selectedStyle = uiState.mapStyle,
            onStyleSelected = onStyleSelected,
            onDismiss = { showStylePicker = false }
        )
    }

    // 08_Filter_Sheet
    if (showFilterSheet) {
        FilterBottomSheet(
            filter = uiState.filter,
            resultCount = uiState.locations.size,
            onToggleGender = onToggleGenderFilter,
            onToggleAccessibilitySubOption = onToggleAccessibilitySubOption,
            onSelectCategory = onSelectCategoryFilter,
            onSelectMinRating = onSetMinRatingFilter,
            onToggleOpenNow = onToggleOpenNowFilter,
            onClearAll = onClearFilters,
            onDismiss = { showFilterSheet = false }
        )
    }

    // 07_Location_Detail_Sheet
    val selectedLocation = uiState.selectedLocation
    if (selectedLocation != null) {
        LocationDetailSheet(
            location = selectedLocation,
            userLat = uiState.userLat,
            userLng = uiState.userLng,
            manualStartPoint = uiState.manualStartPoint,
            isGuest = isGuest,
            activeWalkingRoute = uiState.activeWalkingRoute,
            isRouteLoading = uiState.isRouteLoading,
            routeError = uiState.routeError,
            accessibilityFlagSubmitted = uiState.accessibilityFlagSubmitted,
            onDirectionsClick = {
                onDirectionsClick(selectedLocation)
                onSelectLocation(null)
            },
            onRateClick = { onRateClick(selectedLocation) },
            onReportClick = { onReportClick(selectedLocation) },
            onFlagAccessibility = { feature, note ->
                onFlagAccessibility(selectedLocation, feature, note)
            },
            onLoginRequired = onLoginClick,
            onDismiss = { onSelectLocation(null) }
        )
    }

    // Location Permission Rationale Dialog
    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            title = { Text(stringResource(R.string.map_permission_title)) },
            text = { Text(stringResource(R.string.map_permission_rationale)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionRationale = false
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                ) {
                    Text(stringResource(R.string.map_allow_location))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionRationale = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
