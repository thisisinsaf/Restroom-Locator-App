# Community Restroom Finder (Android)

Community-driven restroom finder for Bangladesh built with **Kotlin, Jetpack Compose, Material 3, Hilt, Room, DataStore, Mapbox Maps SDK v11 (Mapbox Compose + Directions API v5), and Firebase**.

## Setup

### 1. Prerequisites
- Android Studio (latest stable) with JBR / JDK 17+
- Android SDK (API 35 installed; minSdk 24)
- Mapbox account with a **Public Access Token** (`pk.*`)
- Firebase CLI (`npm install -g firebase-tools`) for the local Emulator Suite

### 2. Local Configuration (`local.properties`)
Copy `local.properties.example` to `local.properties` (ignored by `.gitignore`) and set:
```properties
sdk.dir=C\:\\Users\\<YOUR_USER>\\AppData\\Local\\Android\\Sdk
MAPBOX_ACCESS_TOKEN=pk.YOUR_MAPBOX_PUBLIC_ACCESS_TOKEN_HERE
USE_FIREBASE_EMULATOR=true
FIREBASE_EMULATOR_HOST=10.0.2.2
```
Gradle automatically injects `@string/mapbox_access_token` and `BuildConfig.MAPBOX_ACCESS_TOKEN` from `MAPBOX_ACCESS_TOKEN`.

### 3. Firebase Project Setup
1. Create a Firebase project in the Firebase Console.
2. Register Android app with package `com.restroomfinder.app` and your debug SHA-1 (`./gradlew signingReport`).
3. Download `google-services.json` into `app/google-services.json` (never commit it). Gradle automatically enables the Google Services plugin when this file is present.
4. Enable **Authentication (Email/Password)**, **Cloud Firestore**, **Firebase Storage**, **Cloud Messaging**, and **Cloud Functions**.

### 4. Local Firebase Emulator Suite (or Offline Debug Fallback)
```bash
cd firebase
firebase emulators:start
```
Emulator UI runs at `http://localhost:4000` (Auth `9099`, Firestore `8080`, Functions `5001`, Storage `9199`).

- **Physical device with Emulator:** run `adb reverse tcp:9099 tcp:9099 && adb reverse tcp:8080 tcp:8080 && adb reverse tcp:5001 tcp:5001 && adb reverse tcp:9199 tcp:9199` and set `FIREBASE_EMULATOR_HOST=127.0.0.1` in `local.properties`.
- **Debug Local Fallback:** In debug builds with `USE_FIREBASE_EMULATOR=true`, if the local emulator is not running or unreachable, authentication automatically falls back to an on-device DataStore dev store (`LocalDevAuthStore`) so Register, Login (Email or Bangladesh mobile number), Session Persistence, and Logout can be tested immediately on both emulators and physical phones. Set `USE_FIREBASE_EMULATOR=false` (with a valid `app/google-services.json`) to connect directly to production Firebase.

### 5. Build & Test
```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
