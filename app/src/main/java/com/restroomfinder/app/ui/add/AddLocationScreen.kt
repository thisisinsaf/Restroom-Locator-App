package com.restroomfinder.app.ui.add

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.google.android.gms.location.LocationServices
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.ui.auth.AuthErrorBanner
import com.restroomfinder.app.ui.components.AppTextField
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.ui.components.SecondaryButton
import com.restroomfinder.app.ui.theme.AppTheme
import com.restroomfinder.app.util.ImageCompressor
import com.restroomfinder.app.util.LocationValidator
import com.restroomfinder.app.util.LocationValidator.LocationFieldError
import kotlinx.coroutines.launch
import java.io.File

/**
 * 10_Add_Location: Scrollable step-based form with required/optional validation,
 * GPS autofill, Mapbox pin picker, camera/gallery compressed photos, Room draft autosave,
 * duplicate warning dialog, and offline WorkManager queue.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddLocationScreen(
    state: AddLocationUiState,
    submitterName: String,
    onNameChanged: (String) -> Unit,
    onRegionSelected: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onGenderSelected: (GenderType) -> Unit,
    onToggleAccessibility: (AccessibilityFeature) -> Unit,
    onToggleFeature: (String) -> Unit,
    onDirectionsNoteChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onCoordinatesUpdated: (Double, Double) -> Unit,
    onPhotoAdded: (String) -> Unit,
    onPhotoRemoved: (String) -> Unit,
    onSubmitClick: (submitterName: String, isOnline: Boolean) -> Unit,
    onConfirmDuplicateSubmit: (submitterName: String) -> Unit,
    onDismissDuplicate: () -> Unit,
    onBackToMapClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPickPin by rememberSaveable { mutableStateOf(false) }

    // Submission Success / Offline Queued Confirmation Screen
    if (state.submittedSuccess || state.queuedOfflineSuccess) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (state.queuedOfflineSuccess) {
                        Icons.Outlined.CloudOff
                    } else {
                        Icons.Outlined.CheckCircle
                    },
                    contentDescription = null,
                    tint = if (state.queuedOfflineSuccess) {
                        AppTheme.extendedColors.warning
                    } else {
                        AppTheme.extendedColors.success
                    },
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(
                        if (state.queuedOfflineSuccess) R.string.add_offline_queued_title
                        else R.string.add_success_title
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        if (state.queuedOfflineSuccess) R.string.add_offline_queued_body
                        else R.string.add_success_body
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                PrimaryButton(
                    text = stringResource(R.string.add_back_to_map),
                    onClick = onBackToMapClick
                )
            }
        }
        return
    }

    // GPS Permission Launcher
    @SuppressLint("MissingPermission")
    fun fetchGpsCoords() {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) onCoordinatesUpdated(loc.latitude, loc.longitude)
        }
    }

    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            fetchGpsCoords()
        }
    }

    // Photo pickers (compress & save to cacheDir so drafts/offline queue persist)
    fun saveDraftPhotoBytes(bytes: ByteArray): String {
        val dir = File(context.cacheDir, "draft_photos").apply { mkdirs() }
        val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = ImageCompressor.compressAvatarFromUri(context, uri)
                if (result is ImageCompressor.CompressionResult.Success) {
                    onPhotoAdded(saveDraftPhotoBytes(result.image.bytes))
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            scope.launch {
                val result = ImageCompressor.compressAvatarFromBitmap(bitmap)
                if (result is ImageCompressor.CompressionResult.Success) {
                    onPhotoAdded(saveDraftPhotoBytes(result.image.bytes))
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.add_screen_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.imePadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    PrimaryButton(
                        text = stringResource(R.string.add_submit_button),
                        onClick = { onSubmitClick(submitterName, isNetworkAvailable(context)) },
                        enabled = state.canSubmit,
                        isLoading = state.isSubmitting
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.draftRestored) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.add_draft_restored),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (!state.generalError.isNullOrBlank()) {
                AuthErrorBanner(message = state.generalError, modifier = Modifier.fillMaxWidth())
            }

            // Section 1: Basics (Required)
            SectionHeader(stringResource(R.string.add_section_basics))

            AppTextField(
                value = state.name,
                onValueChange = onNameChanged,
                label = stringResource(R.string.add_name_label),
                placeholder = stringResource(R.string.add_name_placeholder),
                errorMessage = state.nameError?.toLocalizedMessage(),
                enabled = !state.isSubmitting
            )

            DropdownSelectorField(
                label = stringResource(R.string.add_region_label),
                selectedValue = state.region,
                options = LocationValidator.DHAKA_REGIONS,
                errorMessage = state.regionError?.toLocalizedMessage(),
                onOptionSelected = onRegionSelected
            )

            DropdownSelectorField(
                label = stringResource(R.string.add_category_label),
                selectedValue = state.category,
                options = LocationValidator.CATEGORIES,
                errorMessage = state.categoryError?.toLocalizedMessage(),
                onOptionSelected = onCategorySelected
            )

            // Section 2: Gender & Accessibility
            SectionHeader(stringResource(R.string.add_section_type))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GenderType.entries.forEach { g ->
                    val labelRes = when (g) {
                        GenderType.MALE -> R.string.gender_male
                        GenderType.FEMALE -> R.string.gender_female
                        GenderType.UNISEX -> R.string.gender_unisex
                        GenderType.FAMILY -> R.string.gender_family
                    }
                    FilterChip(
                        selected = state.gender == g,
                        onClick = { onGenderSelected(g) },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AccessibilityFeature.entries.forEach { feature ->
                    val labelRes = when (feature) {
                        AccessibilityFeature.WHEELCHAIR_ACCESS -> R.string.acc_wheelchair
                        AccessibilityFeature.STEP_FREE_ENTRANCE -> R.string.acc_step_free
                        AccessibilityFeature.GRAB_BARS -> R.string.acc_grab_bars
                        AccessibilityFeature.WIDE_DOOR -> R.string.acc_wide_door
                        AccessibilityFeature.ACCESSIBLE_STALL -> R.string.acc_stall
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                            .clickable(role = Role.Checkbox) { onToggleAccessibility(feature) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = feature in state.accessibility,
                            onCheckedChange = null
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            // Section 3: Position (Optional)
            SectionHeader(stringResource(R.string.add_section_position))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryButton(
                    text = stringResource(R.string.add_use_gps),
                    onClick = {
                        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) {
                            fetchGpsCoords()
                        } else {
                            gpsPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = stringResource(R.string.add_pick_pin_button),
                    onClick = { showPickPin = true },
                    modifier = Modifier.weight(1f)
                )
            }

            if (state.lat != null && state.lng != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PinDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = String.format("%.5f° N, %.5f° E", state.lat, state.lng),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AppTextField(
                value = state.address,
                onValueChange = onAddressChanged,
                label = stringResource(R.string.add_address_label),
                placeholder = stringResource(R.string.add_address_placeholder)
            )

            // Section 4: Details (Optional)
            SectionHeader(stringResource(R.string.add_section_details))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LocationValidator.COMMON_FEATURES.forEach { feat ->
                    FilterChip(
                        selected = feat in state.features,
                        onClick = { onToggleFeature(feat) },
                        label = { Text(feat) }
                    )
                }
            }

            AppTextField(
                value = state.directionsNote,
                onValueChange = onDirectionsNoteChanged,
                label = stringResource(R.string.add_directions_note_label),
                placeholder = stringResource(R.string.add_directions_note_placeholder),
                singleLine = false,
                minLines = 3
            )

            // Section 5: Photos (Optional, max 5)
            SectionHeader(
                stringResource(R.string.add_section_photos, state.photoPaths.size, LocationValidator.MAX_PHOTOS)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryButton(
                    text = stringResource(R.string.avatar_take_photo),
                    onClick = { cameraLauncher.launch(null) },
                    enabled = state.photoPaths.size < LocationValidator.MAX_PHOTOS,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = stringResource(R.string.avatar_choose_gallery),
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = state.photoPaths.size < LocationValidator.MAX_PHOTOS,
                    modifier = Modifier.weight(1f)
                )
            }

            if (state.photoPaths.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.photoPaths) { path ->
                        Box(modifier = Modifier.size(84.dp)) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(MaterialTheme.shapes.small)
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(24.dp)
                            ) {
                                IconButton(
                                    onClick = { onPhotoRemoved(path) },
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.add_remove_photo),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showPickPin) {
        PickPinMapDialog(
            initialLat = state.lat,
            initialLng = state.lng,
            onConfirm = { lat, lng ->
                onCoordinatesUpdated(lat, lng)
                showPickPin = false
            },
            onDismiss = { showPickPin = false }
        )
    }

    val duplicate = state.duplicateWarning
    if (duplicate != null) {
        AlertDialog(
            onDismissRequest = onDismissDuplicate,
            title = { Text(stringResource(R.string.add_duplicate_title)) },
            text = {
                Text(stringResource(R.string.add_duplicate_body, duplicate.name))
            },
            confirmButton = {
                TextButton(onClick = { onConfirmDuplicateSubmit(submitterName) }) {
                    Text(stringResource(R.string.add_duplicate_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDuplicate) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownSelectorField(
    label: String,
    selectedValue: String,
    options: List<String>,
    errorMessage: String?,
    onOptionSelected: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            isError = !errorMessage.isNullOrBlank(),
            supportingText = errorMessage?.let {
                { Text(text = it, color = MaterialTheme.colorScheme.error) }
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onOptionSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun LocationFieldError.toLocalizedMessage(): String = when (this) {
    LocationFieldError.NAME_REQUIRED -> stringResource(R.string.err_loc_name_required)
    LocationFieldError.NAME_TOO_SHORT -> stringResource(R.string.err_loc_name_short)
    LocationFieldError.NAME_TOO_LONG -> stringResource(R.string.err_loc_name_long)
    LocationFieldError.REGION_REQUIRED -> stringResource(R.string.err_loc_region_required)
    LocationFieldError.CATEGORY_REQUIRED -> stringResource(R.string.err_loc_category_required)
    LocationFieldError.INVALID_COORDINATES -> stringResource(R.string.err_loc_coords_invalid)
}

private fun isNetworkAvailable(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
