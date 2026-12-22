# Community Restroom Finder — QA Test Plan & Release Checklist (Phase 12)

## 1. Automated Verification Matrix

| Test ID | Feature Area | Automated Suite | Priority | Status |
|---|---|---|---|---|
| QA-00 | Project Setup, Hilt, BuildConfig, Mapbox | `Phase0SetupTest` | High | PASS |
| QA-01 | Architecture, Models, M3 Light/Dark Theme, DataStore | `Phase1ArchitectureThemeTest` | High | PASS |
| QA-02 | Auth (Email + BD Phone + Google Sign-In, Delete Account, Error Mapping) | `Phase2AuthTest`, `LoginScreenUiTest` | High | PASS |
| QA-03 | Profile Edit, Avatar Compression, My Contributions (No Flicker), Pull-to-Refresh, Animated Rank | `Phase3ProfileTest` | High | PASS |
| QA-04 | Mapbox Dashboard, Approved-Only Query, Clustering, Style Switch, Auto-Center GPS, Live Distance FAB | `Phase4MapDashboardTest` | High | PASS |
| QA-05 | Add Location Form, GPS Pin + Haptics, Room Drafts, Offline WorkManager | `Phase5AddLocationTest` | High | PASS |
| QA-06 | Rate (1–5 Single Doc + Haptics) & Report Submission | `Phase6RateReportTest` | High | PASS |
| QA-07 | Community Review System (2-Distinct-Reviewer Voting, Hold-to-Confirm, Anti-Fraud, Pull-to-Refresh) | `Phase7CommunityReviewTest` | High | PASS |
| QA-08 | Notifications (Sliding Pill Tabs, Skeleton Handoff, Pull-to-Refresh, Real-Time Unread Badge) | `Phase8NotificationsTest` | High | PASS |
| QA-09 | Ranking System (Points, Daily Caps, Auto Rank-Up, Reviewer Unlock Motivator) | `Phase9RankingTest` | Medium | PASS |
| QA-10 | Combinable Filters + Count Badge + Smart Recovery Pill, Auto-Fit Walking Route + Slim ETA Banner, Full-Screen Swipeable Photos | `Phase10FiltersDirectionsTest` | High | PASS |
| QA-11 | Security Rules, Rate Limiting, SafeErrorMapper, EN↔BN Parity (100%) | `Phase11PolishSecurityTest` | High | PASS |
| QA-12 | Release Integration (51/51 Unit Tests, R8 Minified Release Build, Cloud Functions TypeScript Build) | `Phase12ReleaseIntegrationTest` | High | PASS |

---

## 2. Manual Device & Android Version Matrix

Run the release/beta build on at least **3 devices / screen sizes**:

| Device Profile | Screen / DPI | Android Version | Light & Dark Mode | Mapbox & GPS | Offline Queue | Pass/Fail |
|---|---|---|---|---|---|---|
| Compact Phone (e.g., Pixel 6a / Galaxy A14) | 360×800dp | Android 12 (API 31) | [ ] | [ ] | [ ] | [ ] |
| Standard Phone (e.g., Pixel 8) | 412×915dp | Android 14 (API 34) | [ ] | [ ] | [ ] | [ ] |
| Large / High-Font Device (200% font scale + TalkBack) | 430×932dp | Android 15 (API 35) | [ ] | [ ] | [ ] | [ ] |

---

## 3. Multi-Account Community Review Verification Script

Use **3 test accounts** (`UserA` = normal user, `Reviewer1` = Trusted reviewer, `Reviewer2` = Trusted reviewer):
1. Sign in as `UserA` → Add a new restroom in Gulshan → Verify status is `pending` and **not visible** on the Map tab.
2. Sign in as `UserA` → Attempt to open Review Queue → Verify tab is hidden and direct route redirects to Map.
3. Sign in as `Reviewer1` → Verify unread Alerts badge increments → Tap alert → Open Review Detail → Tap **Approve** → Verify vote count shows `1/2`, status remains `pending`, and UI shows *"You have already reviewed"*.
4. Double-tap Approve or attempt a second vote as `Reviewer1` → Verify `submitVote` Cloud Function rejects duplicate vote.
5. Sign in as `Reviewer2` → Approve the same location → Verify status transitions to `approved`, marker immediately appears on Map, and `UserA` receives an approval notification + points.
6. Repeat with a second pending location where `Reviewer1` approves and `Reviewer2` rejects → Verify location stays `pending` until a 3rd distinct reviewer (`Reviewer3`) breaks the tie.

---

## 4. Bug Tracker Template

| Bug ID | Severity | Screen / Component | Steps to Reproduce | Expected vs Actual | Status |
|---|---|---|---|---|---|
| BUG-001 | — | *(None open at Phase 12 freeze)* | — | — | Closed |

---

## 5. Production Deployment & Google Play Release Checklist

### A. Firebase Backend Deployment
```bash
cd firebase
firebase deploy --only firestore:rules,storage
cd functions
npm install
npm run build
firebase deploy --only functions
```
- Verify `config/ranking` document exists in Firestore (or relies on `DEFAULT_RANKING_CONFIG`).
- Verify `app/google-services.json` is configured for the production Firebase project (and **never** committed to Git).
- Verify `MAPBOX_ACCESS_TOKEN` in `local.properties` is a restricted public token (`pk.*`) scoped to your Android package ID (`com.restroomfinder.app`).

### B. Signed Release Build (`.aab`)
1. Generate an upload keystore (`keytool -genkey -v -keystore release.jks -alias restroomfinder -keyalg RSA -keysize 2048 -validity 10000`).
2. Add keystore credentials to `local.properties` (never commit `release.jks` or passwords).
3. Build signed Android App Bundle:
   ```powershell
   .\gradlew.bat bundleRelease --no-daemon --max-workers=1
   ```
4. Verify `USE_FIREBASE_EMULATOR` is `false` in release builds (enforced automatically in `app/build.gradle.kts`) and R8/ProGuard shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`) succeeds cleanly.

### C. Google Play Console Internal Testing & Store Listing
- Upload `app/build/outputs/bundle/release/app-release.aab` to **Internal testing** track.
- Complete **Data safety** form: declare Location (approximate/precise, foreground only, optional), Account info (name, email/phone), User-generated content (restroom submissions, photos, ratings, reports), and Device tokens (FCM notifications).
- Link [PRIVACY_POLICY.md](PRIVACY_POLICY.md) in the Play Console Store Listing.
- Provide demo reviewer and standard user credentials in **App access** instructions for Play reviewers.
