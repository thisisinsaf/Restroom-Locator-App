package com.restroomfinder.app.ui.navigation

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.ui.auth.AuthViewModel
import com.restroomfinder.app.ui.auth.ForgotPasswordScreen
import com.restroomfinder.app.ui.auth.LoginScreen
import com.restroomfinder.app.ui.auth.RegisterScreen
import com.restroomfinder.app.ui.auth.SplashScreen
import com.restroomfinder.app.ui.components.AppTextButton
import com.restroomfinder.app.ui.components.RestroomEmptyView
import com.restroomfinder.app.ui.components.SecondaryButton
import com.restroomfinder.app.ui.theme.AppTheme

object RouteGuard {
    private val publicRoutes = setOf(
        Routes.LOGIN,
        Routes.REGISTER,
        Routes.FORGOT_PASSWORD,
        Routes.MAP
    )

    private val authFlowRoutes = setOf(
        Routes.LOGIN,
        Routes.REGISTER,
        Routes.FORGOT_PASSWORD
    )

    fun isProtectedRoute(route: String?): Boolean {
        if (route == null) return false
        return route !in publicRoutes
    }

    fun isAuthRoute(route: String?): Boolean = route in authFlowRoutes

    /**
     * Pure route-guard resolver so navigation protection rules can be unit-tested directly.
     * Returns a redirect route when access should change, or null if the current route is allowed.
     */
    fun resolveRedirect(currentRoute: String?, sessionState: SessionState): String? {
        if (currentRoute == null || sessionState is SessionState.Initializing) return null

        return when (sessionState) {
            is SessionState.Authenticated -> {
                when {
                    isAuthRoute(currentRoute) -> Routes.MAP
                    currentRoute == Routes.REVIEW_QUEUE && !sessionState.user.canAccessReviewQueue -> Routes.MAP
                    else -> null
                }
            }
            SessionState.Guest -> {
                if (isProtectedRoute(currentRoute)) Routes.LOGIN else null
            }
            SessionState.Unauthenticated -> {
                if (!isAuthRoute(currentRoute)) Routes.LOGIN else null
            }
            SessionState.Initializing -> null
        }
    }
}

@Composable
fun RestroomAppScaffold(
    sessionState: SessionState,
    themePreference: ThemePreference,
    onThemePreferenceChange: (ThemePreference) -> Unit,
    onResendVerification: () -> Unit = {},
    onLogout: () -> Unit = {},
    unreadAlertsCount: Int = 0
) {
    if (sessionState is SessionState.Initializing) {
        SplashScreen()
        return
    }

    val initialDestination = remember {
        when (sessionState) {
            is SessionState.Authenticated, SessionState.Guest -> Routes.MAP
            SessionState.Unauthenticated, SessionState.Initializing -> Routes.LOGIN
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Enforce route guards reactively whenever route or sessionState changes
    LaunchedEffect(currentRoute, sessionState) {
        val redirect = RouteGuard.resolveRedirect(currentRoute, sessionState)
        if (redirect != null && redirect != currentRoute) {
            navController.navigate(redirect) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    val bottomBarRoutes = BottomNavTab.entries.map { it.route }.toSet()
    val currentUser = (sessionState as? SessionState.Authenticated)?.user
    val showReviewTab = currentUser?.canAccessReviewQueue == true
    val showBottomBar = currentRoute in bottomBarRoutes &&
        (sessionState is SessionState.Authenticated || sessionState is SessionState.Guest)

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                RestroomBottomBar(
                    currentRoute = currentRoute,
                    showReviewTab = showReviewTab,
                    unreadAlertsCount = if (currentUser != null) unreadAlertsCount else 0,
                    onTabSelected = { tab ->
                        // Guests can browse Map only; protected tabs redirect straight to Login
                        if (sessionState !is SessionState.Authenticated && tab != BottomNavTab.MAP) {
                            navController.navigate(Routes.LOGIN) {
                                launchSingleTop = true
                            }
                        } else {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = initialDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.LOGIN) {
                val authViewModel: AuthViewModel = hiltViewModel()
                val loginState by authViewModel.loginState.collectAsStateWithLifecycle()

                LaunchedEffect(loginState.loginSucceeded) {
                    if (loginState.loginSucceeded) {
                        authViewModel.consumeLoginSuccess()
                        navController.navigate(Routes.MAP) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }

                LoginScreen(
                    state = loginState,
                    onEmailChanged = authViewModel::onLoginEmailChanged,
                    onPasswordChanged = authViewModel::onLoginPasswordChanged,
                    onSubmitLogin = authViewModel::submitLogin,
                    onForgotPasswordClick = {
                        authViewModel.resetForgotPasswordState()
                        navController.navigate(Routes.FORGOT_PASSWORD)
                    },
                    onRegisterClick = {
                        navController.navigate(Routes.REGISTER)
                    },
                    onContinueAsGuestClick = {
                        authViewModel.continueAsGuest {
                            navController.navigate(Routes.MAP) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }

            composable(Routes.REGISTER) {
                val authViewModel: AuthViewModel = hiltViewModel()
                val registerState by authViewModel.registerState.collectAsStateWithLifecycle()

                LaunchedEffect(registerState.registerSucceeded) {
                    if (registerState.registerSucceeded) {
                        authViewModel.consumeRegisterSuccess()
                        navController.navigate(Routes.MAP) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }

                RegisterScreen(
                    state = registerState,
                    onNameChanged = authViewModel::onRegisterNameChanged,
                    onEmailChanged = authViewModel::onRegisterEmailChanged,
                    onPasswordChanged = authViewModel::onRegisterPasswordChanged,
                    onConfirmPasswordChanged = authViewModel::onRegisterConfirmPasswordChanged,
                    onTermsChanged = authViewModel::onRegisterTermsChanged,
                    onSubmitRegister = authViewModel::submitRegister,
                    onBackToLoginClick = { navController.popBackStack() }
                )
            }

            composable(Routes.FORGOT_PASSWORD) {
                val authViewModel: AuthViewModel = hiltViewModel()
                val forgotState by authViewModel.forgotPasswordState.collectAsStateWithLifecycle()

                ForgotPasswordScreen(
                    state = forgotState,
                    onEmailChanged = authViewModel::onForgotPasswordEmailChanged,
                    onSubmitReset = authViewModel::submitForgotPassword,
                    onBackToLoginClick = { navController.popBackStack() }
                )
            }

            composable(Routes.MAP) {
                MapShellScreen(
                    isGuest = sessionState is SessionState.Guest,
                    onLoginClick = { navController.navigate(Routes.LOGIN) }
                )
            }

            composable(Routes.ADD_LOCATION) {
                if (sessionState is SessionState.Authenticated) {
                    PhaseShellScreen(
                        title = stringResource(R.string.shell_add_title),
                        description = stringResource(R.string.shell_add_desc)
                    )
                }
            }

            composable(Routes.REVIEW_QUEUE) {
                if (sessionState is SessionState.Authenticated && sessionState.user.canAccessReviewQueue) {
                    PhaseShellScreen(
                        title = stringResource(R.string.shell_review_title),
                        description = stringResource(R.string.shell_review_desc)
                    )
                }
            }

            composable(Routes.NOTIFICATIONS) {
                if (sessionState is SessionState.Authenticated) {
                    PhaseShellScreen(
                        title = stringResource(R.string.shell_alerts_title),
                        description = stringResource(R.string.shell_alerts_desc)
                    )
                }
            }

            composable(Routes.PROFILE) {
                if (sessionState is SessionState.Authenticated) {
                    ProfileShellScreen(
                        user = sessionState.user,
                        themePreference = themePreference,
                        onThemePreferenceChange = onThemePreferenceChange,
                        onResendVerification = onResendVerification,
                        onLogout = onLogout
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapShellScreen(
    isGuest: Boolean,
    onLoginClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.shell_map_title),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        if (isGuest) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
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

        RestroomEmptyView(message = stringResource(R.string.shell_map_desc))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhaseShellScreen(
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
private fun ProfileShellScreen(
    user: User,
    themePreference: ThemePreference,
    onThemePreferenceChange: (ThemePreference) -> Unit,
    onResendVerification: () -> Unit,
    onLogout: () -> Unit
) {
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
            // Current User Account Summary Card
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = user.name.ifBlank { user.displayIdentifier },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.profile_signed_in_as, user.displayIdentifier, user.rank.title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (user.email.isNotBlank() && !user.emailVerified) {
                        val extended = AppTheme.extendedColors
                        Surface(
                            color = extended.warningContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_email_unverified),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.onWarningContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                AppTextButton(
                                    text = stringResource(R.string.profile_resend_verification),
                                    onClick = onResendVerification
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    SecondaryButton(
                        text = stringResource(R.string.auth_logout_button),
                        onClick = onLogout
                    )
                }
            }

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
        }
    }
}
