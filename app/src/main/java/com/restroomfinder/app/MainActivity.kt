package com.restroomfinder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

            RestroomFinderTheme(themePreference = themePreference) {
                RestroomAppScaffold(
                    themePreference = themePreference,
                    onThemePreferenceChange = mainViewModel::setThemePreference
                )
            }
        }
    }
}
