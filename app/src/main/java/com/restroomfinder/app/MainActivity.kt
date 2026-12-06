package com.restroomfinder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import javax.inject.Named

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    @Named("appBootstrapMarker")
    lateinit var hiltMarker: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as RestroomFinderApp
        setContent {
            MaterialTheme {
                PhaseZeroScreen(
                    hiltReady = ::hiltMarker.isInitialized,
                    firebaseReady = app.isFirebaseInitialized,
                    emulatorActive = app.isUsingEmulator,
                    emulatorHost = BuildConfig.FIREBASE_EMULATOR_HOST
                )
            }
        }
    }
}

@Composable
private fun PhaseZeroScreen(
    hiltReady: Boolean,
    firebaseReady: Boolean,
    emulatorActive: Boolean,
    emulatorHost: String
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.phase0_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.phase0_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(24.dp))
            if (hiltReady) {
                Text(
                    text = stringResource(R.string.status_hilt_ready),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            val firebaseText = when {
                emulatorActive -> stringResource(R.string.status_firebase_emulator, emulatorHost)
                firebaseReady -> stringResource(R.string.status_firebase_ready)
                else -> stringResource(R.string.status_firebase_pending)
            }
            Text(
                text = firebaseText,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
