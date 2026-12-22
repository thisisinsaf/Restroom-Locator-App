package com.restroomfinder.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Accessible
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.ui.components.CategoryFlatBadge
import com.restroomfinder.app.ui.components.FullScreenImageViewerDialog
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.ui.components.SecondaryButton
import com.restroomfinder.app.ui.components.ShimmerPhotoPlaceholder
import com.restroomfinder.app.ui.components.StatusBadge
import com.restroomfinder.app.ui.theme.AppTheme
import com.restroomfinder.app.util.GeoUtils

/**
 * 07_Location_Detail_Sheet: bottom sheet showing restroom metadata, photos, accessibility chips,
 * distance/walking time, and Directions / Rate / Report actions.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LocationDetailSheet(
    location: RestroomLocation,
    userLat: Double?,
    userLng: Double?,
    manualStartPoint: ManualStartPoint?,
    isGuest: Boolean,
    activeWalkingRoute: WalkingRoute?,
    isRouteLoading: Boolean,
    routeError: String?,
    accessibilityFlagSubmitted: Boolean,
    onDirectionsClick: () -> Unit,
    onRateClick: () -> Unit,
    onReportClick: () -> Unit,
    onFlagAccessibility: (AccessibilityFeature, String) -> Unit,
    onLoginRequired: () -> Unit,
    onDismiss: () -> Unit
) {
    var showFlagDialog by rememberSaveable { mutableStateOf(false) }
    var selectedFlagFeature by remember {
        mutableStateOf(location.accessibility.firstOrNull() ?: AccessibilityFeature.WHEELCHAIR_ACCESS)
    }
    var flagNote by rememberSaveable { mutableStateOf("") }
    var fullScreenPhotoIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    val originLat = userLat ?: manualStartPoint?.lat ?: GeoUtils.DEFAULT_DHAKA_LAT
    val originLng = userLng ?: manualStartPoint?.lng ?: GeoUtils.DEFAULT_DHAKA_LNG
    val distanceMeters = activeWalkingRoute?.distanceMeters
        ?: GeoUtils.distanceMeters(originLat, originLng, location.lat, location.lng)
    val walkMinutes = if (activeWalkingRoute != null) {
        (activeWalkingRoute.durationSeconds / 60.0).toInt().coerceAtLeast(1)
    } else {
        GeoUtils.estimateWalkingMinutes(distanceMeters)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Photos Carousel or Placeholder
            if (location.photos.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(location.photos) { index, url ->
                        SubcomposeAsyncImage(
                            model = url,
                            contentDescription = location.name,
                            contentScale = ContentScale.Crop,
                            loading = {
                                ShimmerPhotoPlaceholder(
                                    modifier = Modifier
                                        .width(220.dp)
                                        .height(132.dp)
                                )
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .width(220.dp)
                                        .height(132.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Photo,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            modifier = Modifier
                                .width(220.dp)
                                .height(132.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { fullScreenPhotoIndex = index }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Photo,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.detail_no_photos),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Category Flat Badge + Title + Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryFlatBadge(
                    category = location.category,
                    size = 40.dp,
                    iconSize = 22.dp
                )
                Text(
                    text = location.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(status = location.status)
            }

            // Category • Region • Gender
            val genderLabel = when (location.gender) {
                GenderType.MALE -> stringResource(R.string.gender_male)
                GenderType.FEMALE -> stringResource(R.string.gender_female)
                GenderType.UNISEX -> stringResource(R.string.gender_unisex)
                GenderType.FAMILY -> stringResource(R.string.gender_family)
            }
            Text(
                text = listOf(location.category, location.region, genderLabel)
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Rating & Distance/Walking ETA Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Star,
                        contentDescription = null,
                        tint = AppTheme.extendedColors.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (location.ratingCount > 0) {
                            String.format("%.1f (%d)", location.avgRating, location.ratingCount)
                        } else {
                            stringResource(R.string.detail_no_ratings)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.DirectionsWalk,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.detail_distance_walk_format,
                            GeoUtils.formatDistance(distanceMeters),
                            walkMinutes
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Accessibility Chips + Flag Incorrect Accessibility Info
            if (location.accessibility.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    location.accessibility.forEach { feature ->
                        AssistChip(
                            onClick = {},
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Accessible,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = feature.toDisplayLabel(),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }

            if (accessibilityFlagSubmitted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = AppTheme.extendedColors.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.flag_accessibility_submitted),
                        style = MaterialTheme.typography.labelMedium,
                        color = AppTheme.extendedColors.success
                    )
                }
            } else {
                TextButton(
                    onClick = {
                        if (isGuest) {
                            onLoginRequired()
                        } else {
                            showFlagDialog = true
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.flag_accessibility_button),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            // Features & Directions Note
            if (location.features.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.detail_features_format, location.features.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (location.directionsNote.isNotBlank()) {
                Text(
                    text = stringResource(R.string.detail_directions_note_format, location.directionsNote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!routeError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = routeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Action Row: Directions (Primary) + Rate + Report
            PrimaryButton(
                text = stringResource(R.string.detail_directions_button),
                onClick = onDirectionsClick,
                isLoading = isRouteLoading
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = if (isGuest) {
                        stringResource(R.string.detail_rate_locked)
                    } else {
                        stringResource(R.string.detail_rate_button)
                    },
                    onClick = onRateClick,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = if (isGuest) {
                        stringResource(R.string.detail_report_locked)
                    } else {
                        stringResource(R.string.detail_report_button)
                    },
                    onClick = onReportClick,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isGuest) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.detail_guest_lock_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    val activePhotoIndex = fullScreenPhotoIndex
    if (activePhotoIndex != null && location.photos.isNotEmpty()) {
        FullScreenImageViewerDialog(
            imageUrls = location.photos,
            initialIndex = activePhotoIndex,
            contentDescription = location.name,
            onDismiss = { fullScreenPhotoIndex = null }
        )
    }

    if (showFlagDialog) {
        AlertDialog(
            onDismissRequest = { showFlagDialog = false },
            title = { Text(stringResource(R.string.flag_accessibility_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.flag_accessibility_dialog_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AccessibilityFeature.entries.forEach { feature ->
                            FilterChip(
                                selected = selectedFlagFeature == feature,
                                onClick = { selectedFlagFeature = feature },
                                label = {
                                    Text(
                                        text = feature.toDisplayLabel(),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = flagNote,
                        onValueChange = { if (it.length <= 200) flagNote = it },
                        label = { Text(stringResource(R.string.flag_accessibility_note_label)) },
                        placeholder = { Text(stringResource(R.string.flag_accessibility_note_hint)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFlagDialog = false
                        onFlagAccessibility(selectedFlagFeature, flagNote)
                        flagNote = ""
                    }
                ) {
                    Text(stringResource(R.string.flag_accessibility_submit))
                }
            },
            dismissButton = {
                TextButton(onClick = { showFlagDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun AccessibilityFeature.toDisplayLabel(): String = when (this) {
    AccessibilityFeature.WHEELCHAIR_ACCESS -> stringResource(R.string.acc_wheelchair)
    AccessibilityFeature.STEP_FREE_ENTRANCE -> stringResource(R.string.acc_step_free)
    AccessibilityFeature.GRAB_BARS -> stringResource(R.string.acc_grab_bars)
    AccessibilityFeature.WIDE_DOOR -> stringResource(R.string.acc_wide_door)
    AccessibilityFeature.ACCESSIBLE_STALL -> stringResource(R.string.acc_stall)
}
