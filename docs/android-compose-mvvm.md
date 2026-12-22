---
name: android-compose-mvvm
description: Use when writing or editing Android app code for the Restroom Locator App (Kotlin, Jetpack Compose, Material 3, Hilt, Navigation, Room, DataStore, Mapbox Compose). Enforces clean MVVM architecture, safe state handling, theming, accessibility, and testing.
---

# Android Compose + MVVM Standards

Apply these rules to every Android code change in this project (Community
Restroom Finder: Mapbox map & in-app walking directions, add location,
community review, notifications, profile).

## 1. Before writing code
1. Read the existing project structure and follow its conventions. Do not
   invent new patterns if one already exists.
2. Check `gradle/libs.versions.toml` and `app/build.gradle.kts` before adding
   a library. Never hard-code versions in module build files.
3. State a short plan (files to create/change) first, then implement.
4. Make the smallest change that fully solves the task. Do not refactor
   unrelated code.

## 2. Architecture (strict)
- Packages: `ui/`, `domain/`, `data/`, `di/`, `util/`.
- **UI layer:** Composables + `@HiltViewModel` only. No Firebase, Room, or
  network calls in Composables.
- **Domain layer:** plain Kotlin models and repository interfaces. No Android
  or Firebase imports.
- **Data layer:** repository implementations, Firebase/Room/DataStore sources,
  WorkManager workers, and DTO <-> domain mappers.
- ViewModels depend on repository **interfaces**, injected with Hilt
  (`@HiltViewModel`, `@Inject constructor`).
- Follow existing conventions: AGP 9 + KSP (no `kapt`), `@param:` target on
  constructor-injected qualifiers/annotations where needed to avoid Kotlin
  compiler warnings.

## 3. State management & Coroutines
- Expose read-only `StateFlow` from ViewModels; never expose `MutableStateFlow`.
- Collect state in Compose with `collectAsStateWithLifecycle()`.
- Use the existing `AppResult<T>` (`Success` / `Error(message)`) and
  `UiState<T>` (`Loading`, `Empty`, `Success`, `Error`) in `util/AppResult.kt`.
- Composables stay stateless: take state and lambdas, hoist state up.
- Survive rotation/process death: use `rememberSaveable` for transient UI state
  and Room for form drafts.
- Use `viewModelScope`; never `GlobalScope`.
- Repositories return `Flow` for real-time streams and `suspend` for one-shot
  operations. Rethrow `CancellationException` if catching `Throwable`.

## 4. Error handling and messages
- Map all backend exceptions in the data layer (`AuthErrorMapper`).
- Show **user-friendly, generic** messages. NEVER display raw exception text,
  Firebase error codes, or backend names.
- Login failures use one identical message for wrong password and unknown email
  (`"Incorrect email or password"`).
- Every screen handles Loading, Empty, Error (with Retry), and Content states.

## 5. Compose UI & Accessibility rules
- Material 3 only. Colors, typography, and shapes come from `MaterialTheme`
  and `AppTheme.extendedColors` (`success`, `warning`). **No hard-coded colors
  or text sizes** in screens.
- Support Light, Dark, and System themes persisted locally in Preferences
  DataStore (`ThemePreferencesRepository`).
- Put user-facing strings in `res/values/strings.xml` and `res/values-bn/strings.xml`
  (English + Bangla).
- Every icon/image has a `contentDescription` (or `null` if decorative).
- Touch targets are at least `48.dp`; text scales with system font size.
- Lists use `LazyColumn` with stable `key`; avoid heavy work in composition.
- Pass `modifier: Modifier = Modifier` as the first optional parameter.

## 6. Navigation & Auth Guard
- Use `Routes`, `BottomNavTab`, and `RouteGuard` in `ui/navigation/`.
- Unauthenticated users are redirected to Login for protected routes; guests
  may only browse the Map; the Review tab is visible only to reviewers/admins.
- Pass IDs (not whole objects) between routes.

## 7. Feature-specific rules
- **Map:** Use **Mapbox Maps SDK v11** (`com.mapbox.maps:android` +
  `com.mapbox.extension:maps-compose`); display ONLY `status == APPROVED`
  locations; cluster markers; support **Streets** (`Style.MAPBOX_STREETS`) and
  **Satellite** (`Style.SATELLITE_STREETS`) only; request location permission
  with a clear rationale and handle denial gracefully.
- **Directions:** Fetch walking routes via **Mapbox Directions API v5**
  (`mapbox/walking`) using OkHttp and draw the route polyline directly on the
  in-app Mapbox map with distance, walking duration, and steps (support manual
  start-point fallback when location permission is denied).
- **Auth:** Support Email/Password and BD phone login, inline validation,
  session persistence, and guest mode.
- **Add location:** Validate required fields (`name`, `region`, `category`)
  before enabling Submit; GPS autofill + Mapbox draggable pin picker; compress
  photos before upload; autosave drafts to Room; queue offline submissions via
  WorkManager.
- **Review/voting:** Client only requests votes via `submitVote` Cloud Function;
  disable buttons while submitting to prevent double taps.
- **Filters:** Model gender (`GenderType`) and accessibility
  (`AccessibilityFeature`) as enums/sets, combinable with category, open-now,
  and minimum rating.

## 8. Security on the client
- Never commit `local.properties`, `app/google-services.json`, or API keys.
- Inject `MAPBOX_ACCESS_TOKEN`, `USE_FIREBASE_EMULATOR`, and
  `FIREBASE_EMULATOR_HOST` from `local.properties` via `resValue` /
  `buildConfigField` in `app/build.gradle.kts` (`USE_FIREBASE_EMULATOR` forced
  `false` in `release`).
- Never rely on client-side checks for security; treat them as UX only.
- Never log personal data (emails, phone numbers, exact coordinates, tokens).

## 9. Testing & Pre-finish checklist
- Unit tests: JUnit + MockK + Turbine + `kotlinx-coroutines-test`
  (`UnconfinedTestDispatcher`), plus pure tests for validators, mappers,
  filters, and `RouteGuard`.
- Compose UI tests for critical flows (login, add-location, review).
- Before finishing any change:
  - [ ] `./gradlew.bat assembleDebug testDebugUnitTest` passes with zero errors
  - [ ] No unused imports or unsafe `!!`
  - [ ] No hard-coded colors or raw backend errors
  - [ ] Dark theme and accessibility labels verified
  - [ ] Short summary of changes and how to test them
