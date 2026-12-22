package com.restroomfinder.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.restroomfinder.app.domain.model.NotificationType
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.ui.add.AddLocationScreen
import com.restroomfinder.app.ui.add.AddLocationViewModel
import com.restroomfinder.app.ui.auth.AuthViewModel
import com.restroomfinder.app.ui.auth.ForgotPasswordScreen
import com.restroomfinder.app.ui.auth.GoogleSignInHelper
import com.restroomfinder.app.ui.auth.GoogleSignInOutcome
import com.restroomfinder.app.ui.auth.LoginScreen
import com.restroomfinder.app.ui.auth.RegisterScreen
import com.restroomfinder.app.ui.auth.SplashScreen
import kotlinx.coroutines.launch
import com.restroomfinder.app.ui.map.MapDashboardScreen
import com.restroomfinder.app.ui.map.MapDashboardViewModel
import com.restroomfinder.app.ui.map.RateLocationSheet
import com.restroomfinder.app.ui.notifications.NotificationsScreen
import com.restroomfinder.app.ui.notifications.NotificationsViewModel
import com.restroomfinder.app.ui.profile.EditProfileScreen
import com.restroomfinder.app.ui.profile.ProfileScreen
import com.restroomfinder.app.ui.profile.ProfileViewModel
import com.restroomfinder.app.ui.profile.RankInfoScreen
import com.restroomfinder.app.ui.profile.SettingsScreen
import com.restroomfinder.app.ui.report.ReportScreen
import com.restroomfinder.app.ui.report.ReportViewModel
import com.restroomfinder.app.ui.review.ReviewDetailScreen
import com.restroomfinder.app.ui.review.ReviewQueueScreen
import com.restroomfinder.app.ui.review.ReviewViewModel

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

    fun resolveRedirect(currentRoute: String?, sessionState: SessionState): String? {
        if (currentRoute == null || sessionState is SessionState.Initializing) return null

        return when (sessionState) {
            is SessionState.Authenticated -> {
                when {
                    isAuthRoute(currentRoute) -> Routes.MAP
                    (currentRoute == Routes.REVIEW_QUEUE || currentRoute == Routes.REVIEW_DETAIL) &&
                        !sessionState.user.canAccessReviewQueue -> Routes.MAP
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
    onDeleteAccount: () -> Unit = {},
    isDeletingAccount: Boolean = false,
    deleteAccountError: String? = null,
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
                val context = LocalContext.current
                val coroutineScope = rememberCoroutineScope()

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
                    onRegisterClick = { navController.navigate(Routes.REGISTER) },
                    onContinueAsGuestClick = {
                        authViewModel.continueAsGuest {
                            navController.navigate(Routes.MAP) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                    onGoogleSignInClick = {
                        coroutineScope.launch {
                            when (val outcome = GoogleSignInHelper.requestGoogleIdToken(context)) {
                                is GoogleSignInOutcome.Success -> {
                                    authViewModel.onGoogleIdTokenReceived(outcome.idToken, fromRegister = false)
                                }
                                is GoogleSignInOutcome.Failure -> {
                                    authViewModel.onGoogleSignInError(outcome.message, fromRegister = false)
                                }
                                GoogleSignInOutcome.Cancelled -> Unit
                            }
                        }
                    }
                )
            }

            composable(Routes.REGISTER) {
                val authViewModel: AuthViewModel = hiltViewModel()
                val registerState by authViewModel.registerState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val coroutineScope = rememberCoroutineScope()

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
                    onBackToLoginClick = { navController.popBackStack() },
                    onGoogleSignInClick = {
                        coroutineScope.launch {
                            when (val outcome = GoogleSignInHelper.requestGoogleIdToken(context)) {
                                is GoogleSignInOutcome.Success -> {
                                    authViewModel.onGoogleIdTokenReceived(outcome.idToken, fromRegister = true)
                                }
                                is GoogleSignInOutcome.Failure -> {
                                    authViewModel.onGoogleSignInError(outcome.message, fromRegister = true)
                                }
                                GoogleSignInOutcome.Cancelled -> Unit
                            }
                        }
                    }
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
                val mapViewModel: MapDashboardViewModel = hiltViewModel()
                val mapUiState by mapViewModel.uiState.collectAsStateWithLifecycle()
                val rateDialogState by mapViewModel.rateDialogState.collectAsStateWithLifecycle()
                val isGuest = sessionState is SessionState.Guest
                val authedUser = (sessionState as? SessionState.Authenticated)?.user

                MapDashboardScreen(
                    uiState = mapUiState,
                    isGuest = isGuest,
                    onSearchQueryChanged = mapViewModel::onSearchQueryChanged,
                    onToggleFemaleFilter = mapViewModel::toggleFemaleFilter,
                    onToggleAccessibleFilter = mapViewModel::toggleAccessibleFilter,
                    onToggleGenderFilter = mapViewModel::toggleGenderFilter,
                    onToggleAccessibilitySubOption = mapViewModel::toggleAccessibilitySubOption,
                    onSelectCategoryFilter = mapViewModel::selectCategoryFilter,
                    onToggleOpenNowFilter = mapViewModel::toggleOpenNowFilter,
                    onSetMinRatingFilter = mapViewModel::setMinRatingFilter,
                    onClearFilters = mapViewModel::clearFilters,
                    onSelectManualStart = mapViewModel::setManualStartPoint,
                    onFlagAccessibility = { loc, feature, note ->
                        if (authedUser == null) {
                            navController.navigate(Routes.LOGIN)
                        } else {
                            mapViewModel.flagIncorrectAccessibility(loc.id, authedUser.uid, feature, note)
                        }
                    },
                    onStyleSelected = mapViewModel::setMapStyle,
                    onSelectLocation = mapViewModel::selectLocation,
                    onSelectNearest = mapViewModel::selectNearestRestroom,
                    onUserLocationUpdated = mapViewModel::updateUserLocation,
                    onDirectionsClick = mapViewModel::loadInAppWalkingRoute,
                    onClearRoute = mapViewModel::clearWalkingRoute,
                    onLoginClick = { navController.navigate(Routes.LOGIN) },
                    onRateClick = { loc ->
                        if (authedUser == null) {
                            navController.navigate(Routes.LOGIN)
                        } else {
                            mapViewModel.openRateSheet(loc, authedUser.uid)
                        }
                    },
                    onReportClick = { loc ->
                        if (authedUser == null) {
                            navController.navigate(Routes.LOGIN)
                        } else {
                            mapViewModel.selectLocation(null)
                            navController.navigate("report_location/${loc.id}")
                        }
                    }
                )

                val activeRateState = rateDialogState
                if (activeRateState != null && authedUser != null) {
                    RateLocationSheet(
                        state = activeRateState,
                        onStarsSelected = mapViewModel::onRateStarsSelected,
                        onCommentChanged = mapViewModel::onRateCommentChanged,
                        onSubmitClick = { mapViewModel.submitRating(authedUser.uid) },
                        onDismiss = mapViewModel::dismissRateSheet
                    )
                }
            }

            composable(Routes.REPORT_LOCATION) { entry ->
                if (sessionState is SessionState.Authenticated) {
                    val locationId = entry.arguments?.getString("locationId").orEmpty()
                    val reportViewModel: ReportViewModel = hiltViewModel()
                    val reportState by reportViewModel.uiState.collectAsStateWithLifecycle()

                    ReportScreen(
                        state = reportState,
                        onIssueTypeSelected = reportViewModel::onIssueTypeSelected,
                        onDescriptionChanged = reportViewModel::onDescriptionChanged,
                        onSubmitClick = {
                            reportViewModel.submitReport(locationId, sessionState.user.uid)
                        },
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.ADD_LOCATION) {
                if (sessionState is SessionState.Authenticated) {
                    val user = sessionState.user
                    val addViewModel: AddLocationViewModel = hiltViewModel()
                    val addState by addViewModel.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(user.uid) {
                        addViewModel.initializeForUser(user.uid)
                    }

                    AddLocationScreen(
                        state = addState,
                        submitterName = user.name.ifBlank { user.displayIdentifier },
                        onNameChanged = addViewModel::onNameChanged,
                        onRegionSelected = addViewModel::onRegionSelected,
                        onCategorySelected = addViewModel::onCategorySelected,
                        onGenderSelected = addViewModel::onGenderSelected,
                        onToggleAccessibility = addViewModel::onToggleAccessibility,
                        onToggleFeature = addViewModel::onToggleFeature,
                        onDirectionsNoteChanged = addViewModel::onDirectionsNoteChanged,
                        onAddressChanged = addViewModel::onAddressChanged,
                        onCoordinatesUpdated = addViewModel::onCoordinatesUpdated,
                        onPhotoAdded = addViewModel::onPhotoAdded,
                        onPhotoRemoved = addViewModel::onPhotoRemoved,
                        onSubmitClick = addViewModel::submit,
                        onConfirmDuplicateSubmit = addViewModel::confirmSubmitWithDuplicate,
                        onDismissDuplicate = addViewModel::dismissDuplicateWarning,
                        onBackToMapClick = {
                            addViewModel.resetAfterSuccess()
                            navController.navigate(Routes.MAP) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                    )
                }
            }

            composable(Routes.REVIEW_QUEUE) {
                if (sessionState is SessionState.Authenticated && sessionState.user.canAccessReviewQueue) {
                    val user = sessionState.user
                    val reviewViewModel: ReviewViewModel = hiltViewModel()
                    val queueState by reviewViewModel.queueState.collectAsStateWithLifecycle()

                    LaunchedEffect(user.uid) {
                        reviewViewModel.setCurrentReviewerUid(user.uid)
                    }

                    ReviewQueueScreen(
                        state = queueState,
                        currentUserUid = user.uid,
                        onFilterSelected = reviewViewModel::selectQueueFilter,
                        onLocationClick = { locId ->
                            navController.navigate("review_detail/$locId")
                        },
                        onRefresh = reviewViewModel::refreshQueue
                    )
                }
            }

            composable(Routes.REVIEW_DETAIL) { entry ->
                if (sessionState is SessionState.Authenticated && sessionState.user.canAccessReviewQueue) {
                    val user = sessionState.user
                    val locationId = entry.arguments?.getString("locationId").orEmpty()
                    val reviewViewModel: ReviewViewModel = hiltViewModel()
                    val detailState by reviewViewModel.detailState.collectAsStateWithLifecycle()

                    LaunchedEffect(locationId, user.uid) {
                        reviewViewModel.loadReviewDetail(locationId, user.uid)
                    }

                    LaunchedEffect(detailState.voteSubmittedSuccess) {
                        if (detailState.voteSubmittedSuccess) {
                            reviewViewModel.consumeVoteSubmitted()
                            navController.popBackStack()
                        }
                    }

                    ReviewDetailScreen(
                        state = detailState,
                        currentUser = user,
                        onApproveClick = {
                            detailState.location?.let { reviewViewModel.approveLocation(user, it) }
                        },
                        onOpenRejectSheet = reviewViewModel::openRejectSheet,
                        onDismissRejectSheet = reviewViewModel::dismissRejectSheet,
                        onRejectReasonSelected = reviewViewModel::onRejectReasonSelected,
                        onRejectExplanationChanged = reviewViewModel::onRejectExplanationChanged,
                        onConfirmReject = {
                            detailState.location?.let { reviewViewModel.confirmRejectLocation(user, it) }
                        },
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.NOTIFICATIONS) {
                if (sessionState is SessionState.Authenticated) {
                    val user = sessionState.user
                    val notificationsViewModel: NotificationsViewModel = hiltViewModel()
                    val notifState by notificationsViewModel.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(user.uid, user.canAccessReviewQueue) {
                        notificationsViewModel.bindUser(user.uid, user.canAccessReviewQueue)
                    }

                    NotificationsScreen(
                        state = notifState,
                        onTabSelected = notificationsViewModel::selectTab,
                        onMarkAllRead = { notificationsViewModel.markAllAsRead(user.uid) },
                        onRefresh = notificationsViewModel::refreshNotifications,
                        onNotificationClick = { notif ->
                            notificationsViewModel.markAsRead(user.uid, notif.id)
                            when (notif.type) {
                                NotificationType.PENDING_REVIEW -> {
                                    val locId = notif.locationId
                                    if (user.canAccessReviewQueue && !locId.isNullOrBlank()) {
                                        navController.navigate("review_detail/$locId")
                                    }
                                }
                                NotificationType.LOCATION_APPROVED -> {
                                    navController.navigate(Routes.MAP) {
                                        launchSingleTop = true
                                    }
                                }
                                NotificationType.LOCATION_REJECTED,
                                NotificationType.RANK_UP -> {
                                    navController.navigate(Routes.PROFILE) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        }
                    )
                }
            }

            composable(Routes.PROFILE) {
                if (sessionState is SessionState.Authenticated) {
                    val profileViewModel: ProfileViewModel = hiltViewModel()
                    val contributions by profileViewModel.contributions.collectAsStateWithLifecycle()
                    val isRefreshing by profileViewModel.isRefreshing.collectAsStateWithLifecycle()

                    ProfileScreen(
                        user = sessionState.user,
                        contributions = contributions,
                        isRefreshing = isRefreshing,
                        onRefresh = profileViewModel::refreshContributions,
                        onEditProfileClick = { navController.navigate(Routes.EDIT_PROFILE) },
                        onRankInfoClick = { navController.navigate(Routes.RANK_INFO) },
                        onSettingsClick = { navController.navigate(Routes.SETTINGS) },
                        onResendVerification = onResendVerification,
                        onLogoutClick = onLogout
                    )
                }
            }

            composable(Routes.EDIT_PROFILE) {
                if (sessionState is SessionState.Authenticated) {
                    val user = sessionState.user
                    val profileViewModel: ProfileViewModel = hiltViewModel()
                    val editState by profileViewModel.editState.collectAsStateWithLifecycle()

                    LaunchedEffect(user.uid) {
                        profileViewModel.loadForEdit(user)
                    }

                    LaunchedEffect(editState.saveSucceeded) {
                        if (editState.saveSucceeded) {
                            profileViewModel.consumeSaveSuccess()
                            navController.popBackStack()
                        }
                    }

                    EditProfileScreen(
                        state = editState,
                        onNameChanged = profileViewModel::onEditNameChanged,
                        onSaveClick = { profileViewModel.saveProfile(user.uid) },
                        onUploadAvatar = { bytes, mime ->
                            profileViewModel.uploadCompressedAvatar(user.uid, bytes, mime)
                        },
                        onAvatarValidationFailed = profileViewModel::onAvatarValidationFailed,
                        onAvatarDecodeFailed = profileViewModel::onAvatarDecodeFailed,
                        onRemoveAvatar = { profileViewModel.removeAvatar(user.uid) },
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.SETTINGS) {
                if (sessionState is SessionState.Authenticated) {
                    SettingsScreen(
                        themePreference = themePreference,
                        onThemePreferenceChange = onThemePreferenceChange,
                        onLogoutClick = onLogout,
                        onDeleteAccountConfirmed = onDeleteAccount,
                        isDeletingAccount = isDeletingAccount,
                        deleteAccountError = deleteAccountError,
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.RANK_INFO) {
                if (sessionState is SessionState.Authenticated) {
                    RankInfoScreen(
                        currentRank = sessionState.user.rank,
                        currentPoints = sessionState.user.points,
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
