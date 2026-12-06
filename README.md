# Community Restroom Finder (Android)

Community-driven restroom finder for Bangladesh built with **Kotlin, Jetpack Compose, Material 3, Hilt, Room, DataStore, Google Maps Compose, and Firebase**.

## Phase 0 Setup

### 1. Prerequisites
- Android Studio (latest stable) with JBR / JDK 17+
- Android SDK (API 35 installed; minSdk 24)
- Firebase CLI (`npm install -g firebase-tools`) for the local Emulator Suite

### 2. Local Configuration (`local.properties`)
Copy `local.properties.example` to `local.properties` (already ignored by `.gitignore`) and set:
```properties
sdk.dir=C\:\\Users\\<YOUR_USER>\\AppData\\Local\\Android\\Sdk
MAPS_API_KEY=YOUR_GOOGLE_MAPS_API_KEY_HERE
USE_FIREBASE_EMULATOR=true
FIREBASE_EMULATOR_HOST=10.0.2.2
```

### 3. Firebase Project Setup
1. Create a Firebase project in the Firebase Console.
2. Register Android app with package `com.restroomfinder.app` and your debug SHA-1 (`./gradlew signingReport`).
3. Download `google-services.json` into `app/google-services.json` (never commit it). Gradle automatically enables the Google Services plugin when this file is present.
4. Enable **Authentication (Email/Password)**, **Cloud Firestore**, **Firebase Storage**, **Cloud Messaging**, and **Cloud Functions**.

### 4. Local Firebase Emulator Suite
```bash
cd firebase
firebase emulators:start
```
Emulator UI runs at `http://localhost:4000` (Auth `9099`, Firestore `8080`, Functions `5001`, Storage `9199`).

### 5. Build & Test
```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
