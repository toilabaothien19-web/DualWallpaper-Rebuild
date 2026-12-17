# Comprehensive Test Plan

## 1. Automated Unit Tests (`./gradlew testDebugUnitTest`)

1. **`TimeTriggerTest`** (`app/src/test/java/de/dlyt/yanndroid/dualwallpaper/trigger/TimeTriggerTest.java`):
   - Midnight-wrapping dark range `[19:00, 07:00)`: exact start minute (`19:00`), `23:59`, `00:00`, `06:59` → dark; exact end minute (`07:00`), `12:00`, `18:59` → light.
   - Same-day dark range `[08:00, 18:00)`: exact start (`08:00`) → dark; exact end (`18:00`) → light.
   - Degenerate range `start == end` → light.
   - `getNextTimeMillis()`: future same-day schedules today; past or exact current timestamp schedules tomorrow.
2. **`BitmapUtilTest`** (`app/src/test/java/de/dlyt/yanndroid/dualwallpaper/utils/BitmapUtilTest.java`):
   - `calculateInSampleSize()` for high-res camera photos (108MP / 200MP), smaller images, and invalid (`<= 0`) inputs.
   - `isExifSwappingDimensions()` across all 8 `ExifInterface` orientations.
3. **`ThemeTriggerTest`** (`app/src/test/java/de/dlyt/yanndroid/dualwallpaper/trigger/ThemeTriggerTest.java`):
   - `isNowDark(Configuration)` correctly masks `UI_MODE_NIGHT_MASK` in presence of `UI_MODE_TYPE_DESK`, `UI_MODE_TYPE_CAR`, `UI_MODE_TYPE_NORMAL`, and `UI_MODE_NIGHT_UNDEFINED`.
   - `isNowDark((Configuration) null)` safely returns `false`.

## 2. Core Functional Test Matrix (Device / Emulator)

| Case | Steps | Expected Result |
|---|---|---|
| **F-01: 4 Independent Profiles** | Set distinct Light Home, Dark Home, Light Lock, Dark Lock wallpapers | All 4 previews update independently and persist across app restarts |
| **F-02: Image Pick & Crop** | Tap Light Home → Pick new image (portrait & wide landscape & 50MP+ EXIF-rotated photo) → Pinch-zoom/pan in `CropWallpaperActivity` → Done | Photo opens upright (EXIF corrected), crops accurately to screen aspect, no OOM, no unexpected scrollable overhang |
| **F-03: Solid Color & Gradient** | Set Plain Color on Dark Lock and Gradient on Light Lock; tap Shuffle | Smooth UI (no main-thread jank); exact colors saved & rendered |
| **F-04: External Share / Attach** | From Samsung Gallery, tap Share → DualWallpaper (and "Set as wallpaper" → DualWallpaper) | Dialog prompts which of the 4 slots to assign, opens cropper, saves cleanly |
| **F-05: Delete Profile** | Tap existing slot → Delete | Preview resets to "Select" placeholder; Home engine falls back gracefully without crash |
| **F-06: Upgrade Data Preservation** | Install v2.0.2, configure 4 wallpapers + schedule, upgrade to v2.1.0 | All 4 wallpapers, switch state, trigger mode, and schedule remain intact |
| **F-07: Android 13+ "Use Current"** | Tap "Use current" on Android 13/14/15 | Displays clear guidance Toast; does NOT loop storage permission dialog |
| **F-08: Repeated Theme Toggles** | Rapidly toggle Light ↔ Dark 10 times | Wallpaper switches cleanly without ANR, SystemUI freeze, or `MainActivity` reload loop |

## 3. Background & Samsung One UI Test Matrix (Physical Galaxy Device)

| Case | Procedure / ADB Verification | Expected Result |
|---|---|---|
| **B-01: Zero Active Apps Entry** | Enable DualWallpaper in **Device theme** mode, activate `DualWallpaperService`, close app, pull down Samsung Quick Panel | **DualWallpaper does NOT appear in "Active apps"**; `adb shell dumpsys activity services de.dlyt.yanndroid.dualwallpaper` shows `isForeground=false` (0 FGS) |
| **B-02: Zero `:ws` Process** | Run `adb shell ps -A \| grep dualwallpaper` | Only primary process `de.dlyt.yanndroid.dualwallpaper` exists; NO `:ws` process |
| **B-03: Theme Switch (App Closed)** | Swipe DualWallpaper from Recents, toggle Dark Mode via Quick Panel | Home Screen (`DualWallpaperService`) and Lock Screen (`FLAG_LOCK`) switch immediately |
| **B-04: Theme Switch (Screen Locked)** | Lock device, trigger scheduled Dark Mode or ADB `cmd uimode night yes`, wake Lock Screen & unlock | Lock Screen displays Dark Lock wallpaper; Home Screen displays Dark Home wallpaper |
| **B-05: Samsung Modes & Routines** | Configure a One UI Mode/Routine to toggle Dark Mode; trigger it | Both Home and Lock wallpapers switch automatically |
| **B-06: Scheduled Time Mode** | Set trigger to **Time**, schedule Dark start 2 minutes ahead and Light end 4 minutes ahead; lock screen (Doze) | Switches accurately at both boundaries; survives timezone/clock change (`TIME_SET`/`TIMEZONE_CHANGED`) |
| **B-07: Device Reboot** | Reboot device (`adb reboot`) in Theme mode and in Time mode | Theme mode: OS auto-rebinds `DualWallpaperService`, Lock syncs on boot; Time mode: `BootReceiver` restores alarms without FGS crash |
| **B-08: Empty Lock Screen (Issue #12)** | Leave both Lock Screen slots unset; toggle Dark Mode | Home switches cleanly; Samsung Dynamic Lock Screen remains untouched |
| **B-09: Explicit Force-Stop** | Tap Force Stop in Android App Info | OS stops app per Android security model (documented platform limitation until user reopens app) |

## 4. Reproducible ADB Test Commands

```bash
# Install & launch Debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n de.dlyt.yanndroid.dualwallpaper.debug/de.dlyt.yanndroid.dualwallpaper.ui.activity.MainActivity

# Verify no Foreground Services & no :ws process
adb shell ps -A | grep dualwallpaper
adb shell dumpsys activity services de.dlyt.yanndroid.dualwallpaper.debug

# Toggle system Dark/Light mode via ADB
adb shell cmd uimode night yes
adb shell cmd uimode night no

# Inspect scheduled TimeTrigger alarms
adb shell dumpsys alarm | grep dualwallpaper

# Simulate timezone / time change broadcasts
adb shell am broadcast -a android.intent.action.TIMEZONE_CHANGED -p de.dlyt.yanndroid.dualwallpaper.debug
adb shell am broadcast -a android.intent.action.TIME_SET -p de.dlyt.yanndroid.dualwallpaper.debug

# Check logcat for crashes or ANRs
adb logcat -d -s DualWallpaperService WallpaperUtil TimeTrigger AndroidRuntime
```
