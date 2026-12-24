# Complete Issue Inventory

Severity totals across all verified findings:
- **P0 (Critical)**: 6
- **P1 (High)**: 13
- **P2 (Medium)**: 15
- **P3 (Low)**: 5
- **P4 (Optional / Deferred)**: 4
- **Total**: 43 issues

## P0 — Critical

| ID | Category | Affected Files | Root Cause | Resolution | Verification | Status |
|---|---|---|---|---|---|---|
| BUG-001 | Build | `app/build.gradle`, `build.gradle` | Missing external `../../_POEditor/dualwallpaper.gradle` and `com.hyperdevs.poeditor` plugin broke every build | Removed external include & POEditor plugin; preserved all 17 locale translations | Gradle parses `build.gradle` syntax cleanly; `app/build.gradle` verified | Fixed |
| BUG-002 | Build | `gradle-wrapper.properties`, `build.gradle`, `gradlew` | Gradle 7.5 + AGP 7.4.2 incompatible with JDK 21; `gradlew` missing `+x` bit | Upgraded to Gradle 8.8 + AGP 8.5.2; restored executable permission on `gradlew` | Verified Gradle 8.8 launcher; full plugin download blocked by offline VM sandbox | Fixed (pending online Gradle sync) |
| BUG-017 | Crash | `WallpaperUtil.java` | `openInputStream` & `decodeStream` unguarded for `null` / `SecurityException` → NPE in `scaleToScreenSize` | Added null/exception guards, `try-with-resources`, and unified `saveFromUri` pipeline | Verified via `javac` & code inspection | Fixed |
| BUG-018 | Crash / OOM | `WallpaperUtil.java` | Full-resolution `BitmapFactory.decodeStream` executed on main thread without `inSampleSize` | Moved all decoding off main thread onto `WALLPAPER_EXECUTOR` with 2-pass `inSampleSize` | Verified via `BitmapUtilTest` & `javac` | Fixed |
| BUG-024 | Crash | `MainActivity.java` | `getIntent().getAction().equals(...)` crashes with NPE when launched via explicit intent with `null` action | Switched to `Intent.ACTION_ATTACH_DATA.equals(action)` with null checks + `onNewIntent` | Verified via `javac` & inspection | Fixed |
| BUG-028 | Crash | `ViewPagerAdapter.java` | `imageView.getWidth()` returns `0` before layout → `createScaledBitmap(..., 0, 0)` throws `IllegalArgumentException` | Pre-computed positive preview dimensions from display metrics + 2-pass `inSampleSize` on bounded executor | Verified via `javac` & `BitmapUtilTest` | Fixed |

## P1 — High

| ID | Category | Affected Files | Root Cause | Resolution | Verification | Status |
|---|---|---|---|---|---|---|
| BUG-005 | Background / One UI | `AndroidManifest.xml`, `ThemeTrigger.java` | Persistent FGS in separate `:ws` process caused Samsung Active Apps entry & Android 14 FGS crash | Replaced with system-bound `DualWallpaperService` (`WallpaperService`) in main process + `FLAG_LOCK` sync | Manifest verified: zero FGS, zero `:ws` process; requires physical Samsung verification | Fixed (requires physical device verification) |
| BUG-006 | Scheduling | `AndroidManifest.xml`, `BootReceiver.java` | Missing `TIME_SET` and `TIMEZONE_CHANGED` broadcast handling broke scheduled transitions after clock/DST changes | Registered both actions and rescheduled alarms on receipt | Manifest & `javac` verified | Fixed |
| BUG-007 | Background / Crash | `AndroidManifest.xml`, `BootReceiver.java` | `LOCKED_BOOT_COMPLETED` crashed CE `SharedPreferences`; unfiltered `PACKAGE_REPLACED` woke app for every app update; invalid `ACTION_BOOT` | Removed invalid/unfiltered actions, added `UserManager.isUserUnlocked()` guard & `goAsync()` | Manifest & `javac` verified | Fixed |
| BUG-011 | Background / Android 12–14 | `ThemeTrigger.java`, `BootReceiver.java` | `BootReceiver` calling `startForegroundService()` throws `ForegroundServiceStartNotAllowedException` on API 31+ | Eliminated `startForegroundService()` completely; OS auto-binds `DualWallpaperService` on boot | `javac` & manifest verified | Fixed |
| BUG-012 | Performance / ANR | `ThemeTrigger.java`, `WallpaperUtil.java` | `loadWallpapers()` executed `WallpaperManager.setStream()` synchronously on main thread (Upstream #7) | Serialized all `WallpaperManager` calls onto dedicated background `WALLPAPER_EXECUTOR` | `javac` verified | Fixed |
| BUG-014 | Scheduling | `TimeTrigger.java` | `isNowDark()` used strict `startTime < timeOfDay`, returning `false` at exact dark start minute | Fixed to half-open `[startTime, endTime)` (`timeOfDay >= startTime`) | Verified via `TimeTriggerTest` (5/5 passing) | Fixed |
| BUG-015 | Scheduling | `TimeTrigger.java` | Inexact Doze-deferred `setRepeating()`, duplicate request code `0`, main-thread `onReceive()`, missing `isEnabled()` check | Single-shot `setExactAndAllowWhileIdle()` / `setAndAllowWhileIdle()` fallback, unique request codes, `goAsync()`, rescheduling on fire | Verified via `TimeTriggerTest` & `javac` | Fixed |
| BUG-019 | Image Quality | `WallpaperUtil.java`, `BitmapUtil.java` | Ignored EXIF orientation tags, rotating portrait camera photos sideways | Added `android.media.ExifInterface` parsing & matrix normalization | Verified via `BitmapUtilTest#isExifSwappingDimensions_checksAllOrientations` | Fixed |
| BUG-020 | Wallpaper Display | `WallpaperUtil.java`, `BitmapUtil.java` | `scaleToScreenSize()` retained excess width overhang, triggering unexpected scrollable wallpapers (Upstream #28) | Added float center-crop & built-in `CropWallpaperActivity` targeting exact portrait screen aspect | Verified via `javac` & crop math review | Fixed |
| BUG-021 | Reliability / Leaks | `WallpaperUtil.java` | Unclosed `InputStream`, non-atomic file writes, `new Handler()` without main Looper | Added `try-with-resources`, `.tmp` atomic rename, `Looper.getMainLooper()`, serialized executor | Verified via `javac` | Fixed |
| BUG-025 | Lifecycle | `MainActivity.java`, `PreferencesFragment.java` | `initFields()` lost references on Activity/Fragment recreation, removing preview preference | Tag-based fragment reuse + `onAttach()` recovery via `MainActivity` getters | Verified via `javac` | Fixed |
| BUG-026 | Privacy / Permissions | `MainActivity.java`, `WallpaperActionsDialog.java` | Unconditional `READ_EXTERNAL_STORAGE` prompt on every launch (broken on API 33+) | Removed launch prompt; adopted Android 13+ Photo Picker (`ACTION_PICK_IMAGES`) / `ACTION_OPEN_DOCUMENT` | Verified via `javac` & manifest check | Fixed |
| BUG-030 | UI / Time | `PreferencesFragment.java` | Magic calendar field `10` (`HOUR`) instead of `Calendar.HOUR_OF_DAY` in 12h locales | Always use `Calendar.HOUR_OF_DAY` with `DateFormat.getTimeFormat(context)` | Verified via `javac` | Fixed |

## P2 — Medium

| ID | Category | Affected Files | Root Cause | Resolution | Status |
|---|---|---|---|---|---|
| BUG-003 | Build | `app/build.gradle` | Nullable `File.list()` in `resConfigs` scan | Added null-safe check and sorted locale list | Fixed |
| BUG-004 | Dependencies | `app/build.gradle`, `PlayUpdater.java`, `AboutActivity.java` | Proprietary `play:app-update` failed on independent APKs & blocked F-Droid (Upstream #18) | Removed `PlayUpdater` & GMS dependency; set `AppInfoLayout.NOT_UPDATEABLE` | Fixed |
| BUG-008 | Security | `AndroidManifest.xml` | `AboutActivity` unnecessarily `exported="true"` | Set `android:exported="false"` | Fixed |
| BUG-009 | Permissions | `AndroidManifest.xml` | Unused `FOREGROUND_SERVICE`, `POST_NOTIFICATIONS`, `ACCESS_NETWORK_STATE` | Removed all three; added optional `SCHEDULE_EXACT_ALARM` | Fixed |
| BUG-013 | Performance | `Preferences.java`, `WallpaperUtil.java` | Redundant wallpaper re-application on unchanged state | Added `(mode, fileLastModified)` applied-state deduplication | Fixed |
| BUG-016 | Stability | `TimeTrigger.java`, `MainActivity.java`, `TriggerUtil.java` | `MainActivity.onCreate()` → `TimeTrigger.start()` → `loadWallpapers()` caused Android 12+ reload loop (Upstream #9) | Added idempotent `TriggerUtil.ensureTriggersSynced()` + state deduplication | Fixed |
| BUG-022 | Memory Leak | `WallpaperUtil.java`, `Preferences.java` | Retained raw `Activity` context across background threads | Stored `context.getApplicationContext()` everywhere | Fixed |
| BUG-023 | Compatibility | `WallpaperUtil.java`, `WallpaperActionsDialog.java` | `getWallpaperFile()` fails on Android 13+ (Upstream #20) while re-requesting revoked permission | Detected API 33+ and displayed clear guidance message | Fixed |
| BUG-027 | Crash | `MainActivity.java` | Bitshift `requestCode >> 2` check & missing `data != null` guard | Explicit bounds check + null guard | Fixed |
| BUG-029 | Responsive UI | `ViewPagerAdapter.java` | Unclamped preview card height in landscape/foldable layouts | Clamped preview width & height to viewport bounds | Fixed |
| BUG-031 | Crash / UX | `PreferencesFragment.java` | Unguarded `startActivity()` + obsolete "Service Notification" link | Wrapped in `safeStartActivity()` + replaced with "Set Live Wallpaper" & "App Info" | Fixed |
| BUG-034 | Performance | `WallpaperActionsDialog.java` | Decoded full-res wallpaper on UI thread just to read pixel `(0,0)` & leaked bitmap | Background `BitmapUtil.sampleTopLeftColor()` with 16×16 downsampling + recycle | Fixed |
| BUG-035 | Performance | `WallpaperActionsDialog.java`, `WallpaperUtil.java` | Full-screen plain & gradient bitmaps created synchronously on main thread | Added background `savePlainColor()` / `saveGradientColor()` with immediate recycle | Fixed |
| BUG-036 | Crash | `ColorPickerDialog.java` | Unchecked `container == null` and `childCount < 2` access | Added null and count guards | Fixed |
| BUG-039 | Deprecation | `DeviceUtil.java` | Deprecated `getDefaultDisplay().getRealSize()` + no null check on `WindowManager` | API 30+ `getMaximumWindowMetrics()` + safe fallback | Fixed |

## P3 — Low

| ID | Category | Affected Files | Root Cause | Resolution | Status |
|---|---|---|---|---|---|
| BUG-032 | Performance | `PreferencesFragment.java` | `notifyDataSetChanged()` ran on every config change | Restricted to actual orientation changes | Fixed |
| BUG-033 | Safety | `PreferencesFragment.java` | Unchecked `findPreference()` return values | Added null guards on all preference lookups | Fixed |
| BUG-037 | Code Quality / Perf | `GradientPickerDialog.java` | Cryptic random color bit-hack + raw thread allocating bitmaps per tap | Clean `Color.rgb()` + zero-bitmap `GradientDrawable` preview | Fixed |
| BUG-038 | Safety | `WallpaperActionsDialog.java` | Unsafe `(MainActivity) mContext` casts | Added `ContextWrapper`-unwrapping `resolveActivity()` helper | Fixed |
| BUG-040–045 | Accessibility / UI | `AboutActivity.java`, `viewpager_page_layout.xml`, `dialog_gradient_picker.xml`, `styles.xml` | Missing `contentDescription`, `fill_parent`, `10dp` textSize, raw-px gradient preview, dead POEditor link (#27) | Fixed layouts, `10sp` text, dp sizing, `contentDescription`, safe browser launch, removed dead POEditor link | Fixed |

## P4 — Optional / Deferred Enhancements

| ID | Description | Upstream Ref | Disposition |
|---|---|---|---|
| ENH-001 | Built-in interactive wallpaper cropper | Upstream #8 | **Implemented** (`CropWallpaperActivity` + `CropImageView`) |
| ENH-002 | Gallery Share (`ACTION_SEND`) support | Darkinator reference | **Implemented** (`MainActivity` + `AndroidManifest.xml`) |
| ENH-003 | Separate independent wallpaper profiles per foldable physical display (cover vs inner) | Upstream #23 | Deferred (requires physical Galaxy Z Fold testing; multi-display rendering via `supportsMultipleDisplays="true"` is implemented) |
| ENH-004 | Location-based sunrise/sunset or multi-slot/weekday schedules | Upstream #13, #24, #25 | Deferred (requires location/network permissions or significant preference schema redesign outside scope) |
