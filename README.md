# Japa Tracker (Offline Android App)

A private, 100% offline-first native Android (Kotlin + Jetpack Compose) timer and repetition tracker toward a lifetime goal of **600,000** repetitions.

## Features

- **Default & Adjustable Timer**: Defaults to `02:30` (150 seconds), with quick presets (`1m`, `2m`, `2m 30s`, `3m`, `5m`, `7m`, `10m`) and `-30s / -10s / +10s / +30s` adjustments.
- **Dynamic Repetition Calculation**:
  - Baseline: `150 seconds = 100 repetitions` (`40 repetitions/minute`).
  - Formula: `round((durationSeconds / 150.0) * 100.0)`, applied consistently in both the app and home-screen widget.
  - Lifetime target remains **600,000** regardless of session duration.
- **Reliable Controls & Persistence**: Start, Pause, Resume, and Reset backed by local SQLite (`japa_tracker.db`) and synchronous `SharedPreferences`, with per-session UUID deduplication (`CONFLICT_IGNORE`).
- **Screen-Off & Reboot Resilience**: Foreground timer service, `AlarmManager` completion alarm, gentle chime + vibration alert (with mute toggle), and `BOOT_COMPLETED` recovery.
- **Home-Screen Widget**: Displays lifetime progress (`X / 600,000`), today's count, live countdown `Chronometer`, dynamic `+reps` estimate, and Start/Pause/Resume + Reset controls.
- **Daily & Lifetime Tracking**: `X / 600,000` progress bar, today's total repetitions/sessions, and recent session history.

## Privacy Guarantees

- **Zero network permissions**: `INTERNET` and `ACCESS_NETWORK_STATE` are completely absent from `AndroidManifest.xml`.
- **No backend, analytics, ads, or tracking**.
- **Android backup disabled**: `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `data_extraction_rules.xml` exclude all local files, preferences, and databases.

## Build & Test

### Requirements
- Android SDK (`compileSdk 36`, `minSdk 26`, `targetSdk 35`)
- JDK 17 (configured via Gradle `jvmToolchain(17)`)

### Run Unit Tests
```bash
cd JapaTracker
./gradlew testDebugUnitTest
```

### Build Debug APK
```bash
cd JapaTracker
./gradlew assembleDebug
```

### Build Signed Release APK
Create `JapaTracker/keystore.properties` (excluded from Git):
```properties
storeFile=keystore/release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```
Then run:
```bash
cd JapaTracker
./gradlew assembleRelease
```
