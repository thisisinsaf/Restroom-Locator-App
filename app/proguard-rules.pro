# =============================================================================
# Community Restroom Finder — Release R8 / ProGuard Rules (Phase 11)
# =============================================================================

# Keep domain, data, and Room entities
-keepclassmembers class com.restroomfinder.app.domain.model.** { *; }
-keepclassmembers class com.restroomfinder.app.data.model.** { *; }
-keepclassmembers class com.restroomfinder.app.data.local.** { *; }

# Keep Hilt / WorkManager injected workers
-keep class com.restroomfinder.app.data.worker.** { *; }

# Keep Firebase / Firestore / Functions serialization classes
-keepattributes Signature
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName *;
}

# Keep Gson / Mapbox annotation JSON data primitives
-keep class com.google.gson.** { *; }
-dontwarn com.mapbox.**

# Strip verbose / debug / info logs in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
