# DualWallpaper Rebuild v0.1.0 (Pre-release) — Release Notes

Fork continuation of [Yanndroid/DualWallpaper](https://github.com/Yanndroid/DualWallpaper) `v2.0.2` (MIT License).

## Highlights

### 1. Eliminated Persistent Foreground Service & Samsung Active Apps Entry
- Replaced the legacy persistent `ThemeTrigger` Foreground Service and separate `:ws` process with **`DualWallpaperService`**, an event-driven, system-bound Android `WallpaperService`.
- Removed `FOREGROUND_SERVICE` and `POST_NOTIFICATIONS` permissions and persistent service notifications.
- DualWallpaper no longer appears in Samsung One UI's **Active apps** / Android 13+ Task Manager.
- Preserved all **4 independent wallpaper profiles** (Light Home, Dark Home, Light Lock, Dark Lock): Home Screen renders on `DualWallpaperService` (0 FPS when idle), while Lock Screen updates independently via `WallpaperManager.FLAG_LOCK` (and stays untouched if left empty, preserving Samsung Dynamic Lock Screen).
- Added `onComputeColors()` / `notifyColorsChanged()` (API 27+) and `android:supportsMultipleDisplays="true"` for Material You colors and Galaxy Z Fold/Flip displays.

### 2. Built-in Wallpaper Cropper & Image Pipeline Overhaul
- Added pure-Java One UI **`CropWallpaperActivity`** with pinch-to-zoom, drag, double-tap reset, and exact screen-aspect framing (addresses Upstream Issues #8 and #28).
- Added automatic EXIF orientation correction so portrait camera photos are never saved sideways.
- Added two-pass `inSampleSize` downsampling, background serialized I/O, atomic file writes, and proper bitmap recycling to prevent OOM crashes on high-megapixel Samsung photos.
- Adopted Android 13+ Photo Picker (`ACTION_PICK_IMAGES`) and `ACTION_OPEN_DOCUMENT` — removed unnecessary launch-time storage permission prompts.
- Added Gallery Share (`ACTION_SEND`) support alongside "Set wallpaper as" (`ACTION_ATTACH_DATA`).

### 3. Critical Bug Fixes & Reliability
- Fixed P0 `0×0` `IllegalArgumentException` crash in `ViewPagerAdapter` before initial layout.
- Fixed P0 `NullPointerException` in `MainActivity` when launched with a `null` intent action.
- Fixed fragment recreation state loss on Dark Mode switch / process death.
- Fixed `TimeTrigger` off-by-one `<` dark-schedule start boundary bug (`[startTime, endTime)`).
- Upgraded `TimeTrigger` from inexact `setRepeating()` to Doze-resilient single-shot `setExactAndAllowWhileIdle()` (with safe `setAndAllowWhileIdle()` fallback on Android 14+) and `goAsync()` background execution.
- Added `TIME_SET`, `TIMEZONE_CHANGED`, and exact-alarm permission recovery in `BootReceiver`, while fixing Direct-Boot crash and unfiltered `PACKAGE_REPLACED` wakeups.
- Fixed `MainActivity` Android 12+ Material You reload loop (Upstream #9) via idempotent applied-state tracking.
- Fixed 12-hour schedule summary formatting bug in `PreferencesFragment`.
- Improved Android 13+ "Use current" error handling (Upstream #20).

### 4. Build, Privacy & Independence
- Fixed broken out-of-the-box Gradle build (removed missing external POEditor script).
- Removed proprietary Google Play In-App Update SDK (`PlayUpdater`) and `ACCESS_NETWORK_STATE` permission for 100% offline, F-Droid / independent APK distribution (Upstream #18).
- Modernized to Gradle `8.8`, AGP `8.5.2`, `targetSdk 34`, `io.github.oneuiproject:design:1.2.6`, and added JUnit regression tests.

## Upgrade Compatibility
- Keeps package ID `de.dlyt.yanndroid.dualwallpaper`, all existing `SharedPreferences` keys, and all 4 wallpaper file paths intact — existing users upgrading from `v2.0.2` keep all configured wallpapers and schedules automatically.
