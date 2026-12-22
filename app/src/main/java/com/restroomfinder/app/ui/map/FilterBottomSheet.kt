package com.restroomfinder.app.ui.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.ui.components.AppTextButton
import com.restroomfinder.app.ui.components.CategoryIconSpec
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.ui.components.squashOnPress
import com.restroomfinder.app.util.LocationValidator

/**
 * 08_Filter_Sheet: Combinable Gender, Accessibility sub-options, Category,
 * Minimum Rating, and Open Now filters with live result count.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBottomSheet(
    filter: LocationFilter,
    resultCount: Int,
    onToggleGender: (GenderType) -> Unit,
    onToggleAccessibilitySubOption: (AccessibilityFeature) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectMinRating: (Int) -> Unit,
    onToggleOpenNow: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.filters_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                AppTextButton(
                    text = stringResource(R.string.filters_clear_all),
                    onClick = onClearAll
                )
            }

            // Gender Section
            Text(
                text = stringResource(R.string.filters_section_gender),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GenderType.entries.forEach { g ->
                    val labelRes = when (g) {
                        GenderType.MALE -> R.string.gender_male
                        GenderType.FEMALE -> R.string.gender_female
                        GenderType.UNISEX -> R.string.gender_unisex
                        GenderType.FAMILY -> R.string.gender_family
                    }
                    FilterChip(
                        selected = g in filter.selectedGenders,
                        onClick = { onToggleGender(g) },
                        label = { Text(stringResource(labelRes)) },
                        modifier = Modifier.squashOnPress()
                    )
                }
            }

            // Accessibility Sub-options Section
            Text(
                text = stringResource(R.string.filters_section_accessibility),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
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
                            .clickable(role = Role.Checkbox) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleAccessibilitySubOption(feature)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = feature in filter.requiredAccessibility,
                            onCheckedChange = null
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            // Category Section
            Text(
                text = stringResource(R.string.filters_section_category),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LocationValidator.CATEGORIES.forEach { cat ->
                    val spec = CategoryIconSpec.fromCategory(cat)
                    FilterChip(
                        selected = filter.category == cat,
                        onClick = { onSelectCategory(cat) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = spec.drawableRes),
                                contentDescription = null,
                                tint = spec.accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(cat) },
                        modifier = Modifier.squashOnPress()
                    )
                }
            }

            // Minimum Rating Section
            Text(
                text = stringResource(R.string.filters_section_min_rating),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 3, 4, 5).forEach { stars ->
                    FilterChip(
                        selected = filter.minRating == stars,
                        onClick = { onSelectMinRating(stars) },
                        label = {
                            Text(
                                if (stars == 0) stringResource(R.string.filters_rating_any)
                                else stringResource(R.string.filters_rating_plus, stars)
                            )
                        },
                        modifier = Modifier.squashOnPress()
                    )
                }
            }

            // Open Now Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.filters_open_now),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = filter.openNowOnly,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleOpenNow()
                    }
                )
            }

            PrimaryButton(
                text = stringResource(R.string.filters_show_results, resultCount),
                onClick = onDismiss
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
