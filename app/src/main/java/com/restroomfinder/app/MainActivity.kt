package com.restroomfinder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.ui.MainViewModel
import com.restroomfinder.app.ui.navigation.RestroomAppScaffold
import com.restroomfinder.app.ui.theme.RestroomFinderTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themePreference by mainViewModel.themePreference.collectAsStateWithLifecycle()
            val sessionState by mainViewModel.sessionState.collectAsStateWithLifecycle()
            val unreadAlertsCount by mainViewModel.unreadAlertsCount.collectAsStateWithLifecycle()
            val isDeletingAccount by mainViewModel.isDeletingAccount.collectAsStateWithLifecycle()
            val deleteAccountError by mainViewModel.deleteAccountError.collectAsStateWithLifecycle()

            LaunchedEffect(sessionState) {
                if (sessionState is SessionState.Authenticated) {
                    mainViewModel.syncFcmToken((sessionState as SessionState.Authenticated).user.uid)
                }
            }

            RestroomFinderTheme(themePreference = themePreference) {
                RestroomAppScaffold(
                    sessionState = sessionState,
                    themePreference = themePreference,
                    onThemePreferenceChange = mainViewModel::setThemePreference,
                    onResendVerification = mainViewModel::sendVerificationEmail,
                    onLogout = mainViewModel::logout,
                    onDeleteAccount = mainViewModel::deleteAccount,
                    isDeletingAccount = isDeletingAccount,
                    deleteAccountError = deleteAccountError,
                    unreadAlertsCount = unreadAlertsCount
                )
            }
        }
    }
}
