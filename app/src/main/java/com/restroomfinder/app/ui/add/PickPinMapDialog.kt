package com.restroomfinder.app.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mapbox.geojson.Point
import com.mapbox.maps.Style
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.style.MapStyle
import com.restroomfinder.app.R
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.util.GeoUtils

/**
 * 11_Add_Location_Pick_Pin: Full-screen Mapbox map with center pin for dragging/picking exact coordinates.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickPinMapDialog(
    initialLat: Double?,
    initialLng: Double?,
    onConfirm: (lat: Double, lng: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val startLat = initialLat ?: GeoUtils.DEFAULT_DHAKA_LAT
    val startLng = initialLng ?: GeoUtils.DEFAULT_DHAKA_LNG

    val mapViewportState = rememberMapViewportState {
        setCameraOptions {
            center(Point.fromLngLat(startLng, startLat))
            zoom(15.5)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.add_pick_pin_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                MapboxMap(
                    modifier = Modifier.fillMaxSize(),
                    mapViewportState = mapViewportState,
                    style = { MapStyle(style = Style.MAPBOX_STREETS) }
                )

                // Center fixed pin
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                )

                // Live coordinates + Confirm button
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.extraLarge,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    val haptic = LocalHapticFeedback.current
                    val center = mapViewportState.cameraState?.center
                    val curLat = center?.latitude() ?: startLat
                    val curLng = center?.longitude() ?: startLng

                    // Subtle haptic tick when user finishes dragging the map pin to a new spot
                    var lastHapticCoords by remember { mutableStateOf(startLat to startLng) }
                    LaunchedEffect(curLat, curLng) {
                        kotlinx.coroutines.delay(140L)
                        val moved = kotlin.math.abs(curLat - lastHapticCoords.first) > 0.0001 ||
                            kotlin.math.abs(curLng - lastHapticCoords.second) > 0.0001
                        if (moved) {
                            lastHapticCoords = curLat to curLng
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }

                    val guaranteedBottomInsets = WindowInsets.navigationBars.union(
                        WindowInsets(bottom = 56.dp)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(guaranteedBottomInsets)
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = String.format("%.5f° N, %.5f° E", curLat, curLng),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.add_pick_pin_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PrimaryButton(
                            text = stringResource(R.string.add_confirm_location),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onConfirm(curLat, curLng)
                            }
                        )
                    }
                }
            }
        }
    }
}
