# Android Compatibility Matrix (API 26 – API 35+)

## 1. SDK Configuration

| Setting | Value | Rationale |
|---|---|---|
| `minSdk` | `26` (Android 8.0 Oreo) | Preserved from upstream; guarantees `WallpaperManager.FLAG_LOCK`, `ExifInterface(InputStream)`, adaptive icons, and `NotificationChannel` support. |
| `compileSdk` | `34` (Android 14) | Supports all modern APIs (`ACTION_PICK_IMAGES`, `getParcelableExtra(key, Class)`, `canScheduleExactAlarms`, `WindowMetrics`). |
| `targetSdk` | `34` (Android 14) | Safe and compliant now that the persistent Foreground Service (`ThemeTrigger`) has been eliminated. |

## 2. API-Level Behavior & Mitigations

### Android 8.0 – 9.0 (API 26 – 28)
- **Display metrics**: Uses `WindowManager.getDefaultDisplay().getRealSize()` fallback in `DeviceUtil`.
- **Wallpaper colors**: `WallpaperService.Engine.onComputeColors()` / `notifyColorsChanged()` guarded with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1` (API 27+).
- **Image picking**: Uses `Intent.ACTION_OPEN_DOCUMENT` (`CATEGORY_OPENABLE`, `image/*`) with `ACTION_GET_CONTENT` fallback — no global storage permission required.
- **"Use current"**: Supported on-demand after requesting `READ_EXTERNAL_STORAGE`.

### Android 10 – 11 (API 29 – 30)
- **Scoped Storage**: Image picking via SAF (`ACTION_OPEN_DOCUMENT`) reads through `ContentResolver.openInputStream(uri)` without legacy external storage paths.
- **WindowMetrics**: API 30+ switches to `WindowManager.getMaximumWindowMetrics().getBounds()`.
- **Multi-display Live Wallpaper**: `android:supportsMultipleDisplays="true"` in `res/xml/dual_wallpaper.xml` supported natively from API 29+.

### Android 12 – 12L (API 31 – 32)
- **Background FGS launch ban**: Resolved permanently because `BootReceiver` and `MainActivity` no longer start any Foreground Service.
- **Exact Alarms (`SCHEDULE_EXACT_ALARM`)**: `TimeTrigger` checks `alarmManager.canScheduleExactAlarms()` before calling `setExactAndAllowWhileIdle()`, gracefully falling back to `setAndAllowWhileIdle()` if revoked; `BootReceiver` listens for `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.
- **Material You / Monet dynamic colors**:
  - `DualWallpaperService.Engine` reports `WallpaperColors` via `onComputeColors()` + `notifyColorsChanged()`.
  - Idempotent applied-state tracking in `Preferences` prevents infinite `MainActivity` recreation loops when wallpaper colors update (Upstream #9).

### Android 13 (API 33)
- **Active Apps / FGS Task Manager**: Completely avoided because DualWallpaper runs zero Foreground Services.
- **`POST_NOTIFICATIONS` permission**: Removed completely (no persistent notification required).
- **Photo Picker**: `WallpaperActionsDialog` uses `MediaStore.ACTION_PICK_IMAGES` (zero storage permissions needed).
- **`getParcelableExtra` deprecation**: `WallpaperUtil.getUriExtra()` uses typed `intent.getParcelableExtra(key, Uri.class)`.
- **"Use current" limitation (Upstream #20)**: Android 13 removed `READ_EXTERNAL_STORAGE` access for `WallpaperManager.getWallpaperFile()`. Reborn detects API 33+ and informs the user clearly instead of looping on an ungrantable permission dialog.

### Android 14 – 15 (API 34 – 35)
- **Mandatory `foregroundServiceType`**: Completely bypassed by eliminating Foreground Services altogether.
- **`SCHEDULE_EXACT_ALARM` denied by default**: `TimeTrigger` catches `SecurityException` and checks `canScheduleExactAlarms()`, transparently falling back to `setAndAllowWhileIdle()` without crashing.
- **Manifest broadcast hygiene**: `BootReceiver` no longer declares unfiltered `PACKAGE_REPLACED` or unguarded `LOCKED_BOOT_COMPLETED`.
