package com.restroomfinder.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class RestroomFinderApp : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    var isFirebaseInitialized: Boolean = false
        private set

    var isUsingEmulator: Boolean = false
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()

    override fun onCreate() {
        super.onCreate()
        initFirebase()
    }

    private fun initFirebase() {
        val existing = FirebaseApp.getApps(this).firstOrNull()
        val app = existing ?: FirebaseApp.initializeApp(this) ?: if (BuildConfig.USE_FIREBASE_EMULATOR) {
            val options = FirebaseOptions.Builder()
                .setApplicationId("1:000000000000:android:restroomfinderdev")
                .setApiKey("demo-emulator-api-key")
                .setProjectId("demo-restroom-finder")
                .setStorageBucket("demo-restroom-finder.appspot.com")
                .build()
            FirebaseApp.initializeApp(this, options)
        } else {
            null
        }

        if (app != null) {
            isFirebaseInitialized = true
            if (BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR) {
                val host = BuildConfig.FIREBASE_EMULATOR_HOST
                FirebaseAuth.getInstance().useEmulator(host, 9099)
                FirebaseFirestore.getInstance().useEmulator(host, 8080)
                FirebaseFunctions.getInstance().useEmulator(host, 5001)
                FirebaseStorage.getInstance().useEmulator(host, 9199)
                isUsingEmulator = true
            }
        }
    }
}
