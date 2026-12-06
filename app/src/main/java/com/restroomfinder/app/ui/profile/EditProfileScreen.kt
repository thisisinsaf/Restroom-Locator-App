package com.restroomfinder.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R
import com.restroomfinder.app.ui.auth.AuthErrorBanner
import com.restroomfinder.app.ui.auth.toLocalizedMessage
import com.restroomfinder.app.ui.components.AppTextButton
import com.restroomfinder.app.ui.components.AppTextField
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.util.ImageCompressor
import com.restroomfinder.app.util.ImageUploadValidator.ImageValidationError
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    state: EditProfileUiState,
    onNameChanged: (String) -> Unit,
    onSaveClick: () -> Unit,
    onUploadAvatar: (bytes: ByteArray, mimeType: String) -> Unit,
    onAvatarValidationFailed: (ImageValidationError) -> Unit,
    onAvatarDecodeFailed: (String) -> Unit,
    onRemoveAvatar: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAvatarPicker by rememberSaveable { mutableStateOf(false) }
    val decodeErrorMsg = stringResource(R.string.err_avatar_decode_failed)

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = ImageCompressor.compressAvatarFromUri(context, uri)) {
                    is ImageCompressor.CompressionResult.Success -> {
                        onUploadAvatar(result.image.bytes, result.image.mimeType)
                    }
                    is ImageCompressor.CompressionResult.Invalid -> {
                        onAvatarValidationFailed(result.error)
                    }
                    ImageCompressor.CompressionResult.DecodeFailed -> {
                        onAvatarDecodeFailed(decodeErrorMsg)
                    }
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            scope.launch {
                when (val result = ImageCompressor.compressAvatarFromBitmap(bitmap)) {
                    is ImageCompressor.CompressionResult.Success -> {
                        onUploadAvatar(result.image.bytes, result.image.mimeType)
                    }
                    is ImageCompressor.CompressionResult.Invalid -> {
                        onAvatarValidationFailed(result.error)
                    }
                    ImageCompressor.CompressionResult.DecodeFailed -> {
                        onAvatarDecodeFailed(decodeErrorMsg)
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.edit_profile_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    AppTextButton(
                        text = stringResource(R.string.edit_profile_save_short),
                        onClick = onSaveClick,
                        enabled = !state.isSaving && !state.isUploadingAvatar
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Avatar with camera overlay
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clickable(enabled = !state.isUploadingAvatar) { showAvatarPicker = true },
                contentAlignment = Alignment.Center
            ) {
                UserAvatar(
                    name = state.name,
                    avatarUrl = state.avatarUrl,
                    size = 96.dp
                )
                if (state.isUploadingAvatar) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = stringResource(R.string.edit_profile_change_photo),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            AppTextButton(
                text = stringResource(R.string.edit_profile_change_photo),
                onClick = { showAvatarPicker = true },
                enabled = !state.isUploadingAvatar
            )

            val bannerError = state.avatarValidationError?.toLocalizedMessage() ?: state.generalError
            if (!bannerError.isNullOrBlank()) {
                AuthErrorBanner(
                    message = bannerError,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AppTextField(
                value = state.name,
                onValueChange = onNameChanged,
                label = stringResource(R.string.auth_name_label),
                placeholder = stringResource(R.string.auth_name_placeholder),
                errorMessage = state.nameError?.toLocalizedMessage(),
                enabled = !state.isSaving,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSaveClick() })
            )

            Spacer(modifier = Modifier.height(8.dp))

            PrimaryButton(
                text = stringResource(R.string.edit_profile_save_button),
                onClick = onSaveClick,
                isLoading = state.isSaving,
                enabled = !state.isUploadingAvatar && state.nameError == null
            )
        }
    }

    // 21_Avatar_Picker ModalBottomSheet
    if (showAvatarPicker) {
        ModalBottomSheet(
            onDismissRequest = { showAvatarPicker = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.avatar_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                AvatarPickerRow(
                    icon = Icons.Outlined.CameraAlt,
                    label = stringResource(R.string.avatar_take_photo),
                    onClick = {
                        showAvatarPicker = false
                        cameraLauncher.launch(null)
                    }
                )

                AvatarPickerRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = stringResource(R.string.avatar_choose_gallery),
                    onClick = {
                        showAvatarPicker = false
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )

                if (!state.avatarUrl.isNullOrBlank()) {
                    AvatarPickerRow(
                        icon = Icons.Outlined.Delete,
                        label = stringResource(R.string.avatar_remove_photo),
                        isDestructive = true,
                        onClick = {
                            showAvatarPicker = false
                            onRemoveAvatar()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AvatarPickerRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val contentColor = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = contentColor)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor
        )
    }
}

@Composable
private fun ImageValidationError.toLocalizedMessage(): String = when (this) {
    ImageValidationError.UNSUPPORTED_TYPE -> stringResource(R.string.err_avatar_unsupported_type)
    ImageValidationError.FILE_TOO_LARGE -> stringResource(R.string.err_avatar_too_large)
    ImageValidationError.EMPTY_IMAGE -> stringResource(R.string.err_avatar_decode_failed)
}
