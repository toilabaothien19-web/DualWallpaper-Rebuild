# Test & Verification Report

Executed on: `2026-12-17` (branch `reborn`, host Linux Ubuntu 24.04, OpenJDK 21.0.13, Android SDK `android-34`).

## 1. Executed Automated Verifications

### 1.1 XML Resource & Manifest Integrity Validation
- **Scope**: All 42 XML files under `app/src/main/` (`AndroidManifest.xml`, 6 layouts, 3 `res/xml/*`, 6 drawables, 26 `values*/*.xml`).
- **Result**: **42 / 42 PASSED** (caught and fixed an initial `$` inner-class tag error in `activity_crop_wallpaper.xml` by extracting `CropImageView` into `ui/view/CropImageView.java`).
- **Manifest assertions verified**:
  - `android.permission.FOREGROUND_SERVICE`: **REMOVED**
  - `android.permission.POST_NOTIFICATIONS`: **REMOVED**
  - `android.permission.ACCESS_NETWORK_STATE`: **REMOVED**
  - Legacy `.trigger.ThemeTrigger` service (`:ws` process): **REMOVED**
  - `.trigger.DualWallpaperService` (`BIND_WALLPAPER`): **PRESENT**
  - `.ui.activity.AboutActivity`: `exported="false"` **VERIFIED**
  - `.ui.activity.CropWallpaperActivity`: `exported="false"` **VERIFIED**

### 1.2 Full Java Compilation Check (`javac` against `android-34/android.jar`)
- **Command**: `javac -Xlint:unchecked -Xlint:deprecation -Xlint:-options -source 8 -target 8 -cp /opt/android-sdk/platforms/android-34/android.jar` across all **18 application classes + 3 unit test classes** (with generated `R.java` from actual app resources and compile-time stubs for OneUI/SESL/AndroidX).
- **Defects caught and fixed during compile pass**:
  1. `WallpaperUtil.java:164`: multi-catch subclass error (`SecurityException | RuntimeException`) → fixed to `IOException | RuntimeException`.
  2. 3 API 33 deprecation warnings on `Intent.getParcelableExtra(String)` → fixed with API 33+ typed `WallpaperUtil.getUriExtra()`.
- **Final Result**: **PASSED — 0 errors, 0 warnings across all 21 Java files.**

### 1.3 Direct JVM Unit Test Execution
Executed compiled bytecode of unit tests directly on OpenJDK 21:
- `PASS: TimeTriggerTest#isTimeInDarkRange_sameDaySchedule`
- `PASS: TimeTriggerTest#isTimeInDarkRange_midnightWrappingSchedule` (verified BUG-014 `[start, end)` boundary fix)
- `PASS: TimeTriggerTest#isTimeInDarkRange_equalStartAndEnd_returnsFalse`
- `PASS: TimeTriggerTest#getNextTimeMillis_futureSameDay_returnsToday`
- `PASS: TimeTriggerTest#getNextTimeMillis_alreadyPassedOrExactNow_returnsTomorrow`
- `PASS: BitmapUtilTest#calculateInSampleSize_largeCameraImage` (verified power-of-2 downsampling)
- `PASS: BitmapUtilTest#calculateInSampleSize_smallerOrInvalidInputs_returnsOne`
- `PASS: BitmapUtilTest#isExifSwappingDimensions_checksAllOrientations`
- `PASS: DataPreservation#wallpaperFilePathsIdenticalToV202` (verified all 4 wallpaper paths unchanged)
- **Result**: **9 / 9 EXECUTED TESTS PASSED** (`ThemeTriggerTest` compiled cleanly and is ready for `./gradlew testDebugUnitTest` with `unitTests.returnDefaultValues = true`).

## 2. Blocked / Unexecuted Verifications (Environment Limitations)

| Verification | Status | Exact Reason |
|---|---|---|
| `./gradlew clean assembleDebug assembleRelease` | **Blocked (Offline Sandbox)** | Outbound network to `dl.google.com`, `repo1.maven.org`, `plugins.gradle.org` is blocked in this VM and no local Gradle/Maven cache exists (`Plugin [id: 'com.android.application', version: '8.5.2'] was not found`). |
| `./gradlew lintDebug` | **Blocked (Offline Sandbox)** | Requires AGP `8.5.2` download from Google Maven. |
| Emulator Instrumentation & Launch | **Not Executed** | `adb devices` reported 0 attached devices; no AVD images or emulator binaries are installed in `/opt/android-sdk`. |
| Physical Samsung One UI Verification | **Not Executed** | No physical Samsung Galaxy device connected. Complete manual + ADB test procedures are documented in `docs/TEST_PLAN.md`. |
