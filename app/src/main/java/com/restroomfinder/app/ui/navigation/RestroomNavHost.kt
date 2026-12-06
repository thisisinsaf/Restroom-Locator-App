package com.restroomfinder.app.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.ui.components.AppTextField
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.ui.components.RestroomEmptyView
import com.restroomfinder.app.ui.components.SecondaryButton
import com.restroomfinder.app.ui.components.StatusBadge

@Composable
fun RestroomAppScaffold(
    themePreference: ThemePreference,
    onThemePreferenceChange: (ThemePreference) -> Unit,
    showReviewTab: Boolean = true,
    unreadAlertsCount: Int = 0
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val bottomBarRoutes = BottomNavTab.entries.map { it.route }.toSet()

    Scaffold(
        bottomBar = {
            if (currentRoute in bottomBarRoutes) {
                RestroomBottomBar(
                    currentRoute = currentRoute,
                    showReviewTab = showReviewTab,
                    unreadAlertsCount = unreadAlertsCount,
                    onTabSelected = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.MAP,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.MAP) {
                Phase1ShellScreen(
                    title = stringResource(R.string.shell_map_title),
                    description = stringResource(R.string.shell_map_desc)
                )
            }
            composable(Routes.ADD_LOCATION) {
                Phase1ShellScreen(
                    title = stringResource(R.string.shell_add_title),
                    description = stringResource(R.string.shell_add_desc)
                )
            }
            composable(Routes.REVIEW_QUEUE) {
                Phase1ShellScreen(
                    title = stringResource(R.string.shell_review_title),
                    description = stringResource(R.string.shell_review_desc)
                )
            }
            composable(Routes.NOTIFICATIONS) {
                Phase1ShellScreen(
                    title = stringResource(R.string.shell_alerts_title),
                    description = stringResource(R.string.shell_alerts_desc)
                )
            }
            composable(Routes.PROFILE) {
                Phase1ProfileThemeShowcase(
                    themePreference = themePreference,
                    onThemePreferenceChange = onThemePreferenceChange
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Phase1ShellScreen(
    title: String,
    description: String
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )
        RestroomEmptyView(message = description)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Phase1ProfileThemeShowcase(
    themePreference: ThemePreference,
    onThemePreferenceChange: (ThemePreference) -> Unit
) {
    var sampleText by rememberSaveable { mutableStateOf("") }
    var showError by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.shell_profile_title),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Theme Switcher Card (persisted via DataStore)
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.theme_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.theme_persisted_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    val options = listOf(
                        ThemePreference.LIGHT to stringResource(R.string.theme_light),
                        ThemePreference.DARK to stringResource(R.string.theme_dark),
                        ThemePreference.SYSTEM to stringResource(R.string.theme_system)
                    )
                    options.forEach { (pref, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .selectable(
                                    selected = themePreference == pref,
                                    onClick = { onThemePreferenceChange(pref) },
                                    role = Role.RadioButton
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themePreference == pref,
                                onClick = null
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }

            // Shared Components Showcase Card
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.shell_components_preview),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge(status = LocationStatus.PENDING)
                        StatusBadge(status = LocationStatus.APPROVED)
                        StatusBadge(status = LocationStatus.REJECTED)
                    }

                    AppTextField(
                        value = sampleText,
                        onValueChange = {
                            sampleText = it
                            if (it.isNotBlank()) showError = false
                        },
                        label = stringResource(R.string.sample_field_label),
                        placeholder = stringResource(R.string.sample_field_placeholder),
                        errorMessage = if (showError) stringResource(R.string.sample_field_error) else null
                    )

                    PrimaryButton(
                        text = stringResource(R.string.sample_primary_action),
                        onClick = { showError = sampleText.isBlank() }
                    )

                    SecondaryButton(
                        text = stringResource(R.string.sample_secondary_action),
                        onClick = {
                            sampleText = ""
                            showError = false
                        }
                    )
                }
            }
        }
    }
}
