package com.restroomfinder.app.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R
import com.restroomfinder.app.ui.auth.AuthErrorBanner
import com.restroomfinder.app.ui.components.AppTextField
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.ui.components.SecondaryButton
import com.restroomfinder.app.ui.components.squashOnPress
import com.restroomfinder.app.ui.theme.AppTheme

/**
 * 12_Rate_Dialog: Bottom sheet for 1-5 star rating (one rating per user per location;
 * updates existing rating if the user already rated this restroom).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RateLocationSheet(
    state: RateDialogUiState,
    onStarsSelected: (Int) -> Unit,
    onCommentChanged: (String) -> Unit,
    onSubmitClick: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.rate_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = state.locationName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (state.existingStars != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.rate_existing_notice, state.existingStars),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                AuthErrorBanner(message = state.errorMessage, modifier = Modifier.fillMaxWidth())
            }

            // 5 tappable 48x48 stars with crisp micro-haptics
            val haptic = LocalHapticFeedback.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (star in 1..5) {
                    val filled = star <= state.selectedStars
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(
                                if (star == 5) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                            )
                            onStarsSelected(star)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .squashOnPress(pressedScale = 0.86f)
                    ) {
                        Icon(
                            imageVector = if (filled) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.cd_rate_stars, star),
                            tint = if (filled) {
                                AppTheme.extendedColors.warning
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }

            AppTextField(
                value = state.comment,
                onValueChange = onCommentChanged,
                label = stringResource(R.string.rate_comment_label),
                placeholder = stringResource(R.string.rate_comment_placeholder),
                enabled = !state.isSubmitting,
                singleLine = false,
                minLines = 2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryButton(
                    text = stringResource(R.string.common_cancel),
                    onClick = onDismiss,
                    enabled = !state.isSubmitting,
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton(
                    text = stringResource(
                        if (state.existingStars != null) R.string.rate_update_button
                        else R.string.rate_submit_button
                    ),
                    onClick = onSubmitClick,
                    enabled = state.selectedStars in 1..5,
                    isLoading = state.isSubmitting,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
