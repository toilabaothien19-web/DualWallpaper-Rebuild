# Implementation Fix Log

Chronological log of all code, manifest, build, resource, and test changes made on branch `reborn` from baseline `a34bcecfcd600d685dee6ed77fc281d4c28824e9`.

## Group 1 — Build & Dependency Modernization
- `build.gradle`: Upgraded AGP from `7.4.2` to `8.5.2`; removed obsolete `poeditor-android-gradle-plugin`.
- `gradle/wrapper/gradle-wrapper.properties`: Upgraded Gradle wrapper target from `7.5` to `8.8` (JDK 17/21 compatible).
- `gradlew`: Restored executable permission (`chmod +x`).
- `app/build.gradle`:
  - Removed broken `apply from: '../../_POEditor/dualwallpaper.gradle'` and `id 'com.hyperdevs.poeditor'`.
  - Added null-safe locale directory scanning (`resourceConfigurations += locales`).
  - Upgraded `targetSdk` from `33` to `34`; kept `minSdk 26` and `compileSdk 34`; bumped `versionCode` to `9` and `versionName` to `"2.1.0"`.
  - Updated `io.github.oneuiproject:design` from `1.2.5` to `1.2.6`; preserved all `io.github.oneuiproject.sesl:*` versions.
  - Removed `com.google.android.play:app-update:2.1.0` for independent APK / F-Droid compatibility.
  - Added `testImplementation 'junit:junit:4.13.2'`, `testOptions { unitTests.returnDefaultValues = true }`, `buildFeatures { buildConfig true }`, and `shrinkResources true` for release builds.
- `app/proguard-rules.pro`: Added explicit keep rules for all manifest-declared components and `CropImageView`.

## Group 2 — Background Architecture & Wallpaper Switching Reliability
- **Added** `app/src/main/java/de/dlyt/yanndroid/dualwallpaper/trigger/DualWallpaperService.java`: Event-driven system-bound `WallpaperService` with multi-engine tracking, zero-CPU idle rendering, background two-pass bitmap decoding, `onComputeColors()`/`notifyColorsChanged()`, `onTrimMemory()` cache eviction, and independent `WallpaperManager.FLAG_LOCK` synchronization.
- **Added** `app/src/main/res/xml/dual_wallpaper.xml`: Wallpaper metadata with `android:supportsMultipleDisplays="true"` and `android:settingsActivity` pointing to `MainActivity`.
- **Refactored** `trigger/ThemeTrigger.java`: Eliminated persistent Foreground Service (`startForegroundService`, `startForeground`, `START_STICKY`, notification builder, `:ws` process); converted into a clean helper coordinating `DualWallpaperService` and `isNowDark()`.
- **Hardened** `trigger/TimeTrigger.java`: Fixed off-by-one `<` dark-interval boundary to `[startTime, endTime)`; replaced inexact `setRepeating()` with single-shot `setExactAndAllowWhileIdle()` (with automatic `setAndAllowWhileIdle()` fallback); added distinct request codes, `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`, `goAsync()`, enabled-state verification, and `scheduleAlarms()` separation.
- **Updated** `utils/TriggerUtil.java`: Added idempotent `ensureTriggersSynced()` and `isLiveWallpaperActive()`.
- **Hardened** `BootReceiver.java`: Validated intent actions, added `UserManager.isUserUnlocked()` direct-boot crash guard, added `TIME_SET`, `TIMEZONE_CHANGED`, and `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` recovery, added `goAsync()`, and eliminated background `startForegroundService()` calls.
- **Updated** `Preferences.java`: Switched to `applicationContext`, preserved all v2.0.2 preference keys, added `isDesiredDarkMode()` and `(mode, fileLastModified)` applied-state deduplication.
- **Updated** `AndroidManifest.xml`: Removed `ThemeTrigger` `:ws` service and `FOREGROUND_SERVICE` / `POST_NOTIFICATIONS` / `ACCESS_NETWORK_STATE` permissions; registered `DualWallpaperService` (`BIND_WALLPAPER`), `CropWallpaperActivity`, `ACTION_SEND`, cleaned `BootReceiver` filters, and set `AboutActivity` `exported="false"`.

## Group 3 — Bitmap, Memory, Cropping & UI Optimization
- **Enhanced** `utils/BitmapUtil.java`: Added power-of-2 `calculateInSampleSize()`, exact float `computeCenterCropRect()`, `computeNormalizedCropRect()`, full 8-orientation `ExifInterface` matrix normalization, `decodeSampledBitmapFromFile()`, `decodeSampledOrientedFromUri()`, `cropAndScale()` with intermediate recycling, and `sampleTopLeftColor()`.
- **Modernized** `utils/DeviceUtil.java`: Adopted `WindowManager.getMaximumWindowMetrics()` (API 30+), added `getPortraitDisplaySize()`, safe null fallbacks, and Android 13+ storage permission detection.
- **Hardened** `utils/WallpaperUtil.java`: Serialized all I/O and `WallpaperManager` calls onto single-threaded `WALLPAPER_EXECUTOR`, added atomic `.tmp` file writes, closed all streams with `try-with-resources`, added `Looper.getMainLooper()`, added `saveFromUri()`, `savePlainColor()`, `saveGradientColor()`, `deleteWallpaper()`, and API 33+ `getUriExtra()`.
- **Added** `ui/activity/CropWallpaperActivity.java`, `ui/view/CropImageView.java`, `res/layout/activity_crop_wallpaper.xml`: Pure-Java One UI pinch-zoom & pan screen-aspect wallpaper framing activity (Upstream #8 & #28).
- **Fixed** `ui/activity/MainActivity.java`: Fixed null-action NPE, preserved `PreferencesFragment` across Activity recreation, supported `ACTION_SEND` + `onNewIntent`, removed launch-time storage permission request & FGS notification channel, added bounds-checked result handling, routed picks through `CropWallpaperActivity`.
- **Fixed** `ui/adapter/ViewPagerAdapter.java`: Eliminated P0 `0×0` crash, moved preview decoding to bounded 2-thread executor with `inSampleSize` and generation-tag race protection, clamped preview dimensions for landscape/foldable viewports, added dynamic TalkBack `contentDescription`.
- **Hardened** `ui/fragment/PreferencesFragment.java` & `res/xml/preferences.xml`: Fixed 12h clock bug (`Calendar.HOUR_OF_DAY`), added 1-tap `live_wallpaper_status` activation prompt when in Theme mode without active Live Wallpaper, replaced obsolete "Service Notification" link, wrapped external intents in `safeStartActivity()`, added null checks.
- **Optimized** `ui/dialog/WallpaperActionsDialog.java`, `ColorPickerDialog.java`, `GradientPickerDialog.java`: Switched to Android 13+ Photo Picker / `ACTION_OPEN_DOCUMENT`, moved color sampling & plain/gradient generation off UI thread, added null/bounds checks in `ColorPickerDialog`, replaced raw-thread bitmap gradient preview with instant zero-allocation `GradientDrawable`.
- **Cleaned up** `ui/activity/AboutActivity.java`, `res/layout/activity_about.xml`, deleted `utils/PlayUpdater.java`.
- **Refined** `viewpager_page_layout.xml`, `dialog_gradient_picker.xml`, `styles.xml`, `strings.xml`.

## Group 4 — Regression Unit Tests
- **Added** `app/src/test/java/de/dlyt/yanndroid/dualwallpaper/trigger/TimeTriggerTest.java` (5 test cases).
- **Added** `app/src/test/java/de/dlyt/yanndroid/dualwallpaper/utils/BitmapUtilTest.java` (3 test cases).
- **Added** `app/src/test/java/de/dlyt/yanndroid/dualwallpaper/trigger/ThemeTriggerTest.java` (2 test cases).
