package com.restroomfinder.app.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.RejectReason
import com.restroomfinder.app.ui.components.AppTextField
import com.restroomfinder.app.ui.components.SecondaryButton

/**
 * 16_Reject_Form: Bottom sheet requiring both a rejection reason selection AND a mandatory explanation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RejectLocationSheet(
    selectedReason: RejectReason?,
    explanation: String,
    reasonError: Boolean,
    explanationError: Boolean,
    isSubmitting: Boolean,
    onReasonSelected: (RejectReason) -> Unit,
    onExplanationChanged: (String) -> Unit,
    onConfirmReject: () -> Unit,
    onDismiss: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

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
                text = stringResource(R.string.reject_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error
            )

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = selectedReason?.toDisplayLabel().orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.reject_reason_label)) },
                    placeholder = { Text(stringResource(R.string.reject_reason_placeholder)) },
                    isError = reasonError,
                    supportingText = if (reasonError) {
                        { Text(stringResource(R.string.err_reject_reason_required), color = MaterialTheme.colorScheme.error) }
                    } else null,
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
                    RejectReason.entries.forEach { reason ->
                        DropdownMenuItem(
                            text = { Text(reason.toDisplayLabel()) },
                            onClick = {
                                onReasonSelected(reason)
                                expanded = false
                            }
                        )
                    }
                }
            }

            AppTextField(
                value = explanation,
                onValueChange = onExplanationChanged,
                label = stringResource(R.string.reject_explanation_label),
                placeholder = stringResource(R.string.reject_explanation_placeholder),
                errorMessage = if (explanationError) {
                    stringResource(R.string.err_reject_explanation_required)
                } else {
                    null
                },
                enabled = !isSubmitting,
                singleLine = false,
                minLines = 3
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryButton(
                    text = stringResource(R.string.common_cancel),
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = onConfirmReject,
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(text = stringResource(R.string.reject_confirm_button))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun RejectReason.toDisplayLabel(): String = when (this) {
    RejectReason.DUPLICATE -> stringResource(R.string.reject_reason_duplicate)
    RejectReason.WRONG_LOCATION -> stringResource(R.string.reject_reason_wrong_location)
    RejectReason.FAKE_SPAM -> stringResource(R.string.reject_reason_fake_spam)
    RejectReason.POOR_INFO -> stringResource(R.string.reject_reason_poor_info)
    RejectReason.OTHER -> stringResource(R.string.reject_reason_other)
}
