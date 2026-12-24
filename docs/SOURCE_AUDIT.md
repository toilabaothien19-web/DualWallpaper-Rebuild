# Complete Source Code Audit (`v2.0.2` Baseline)

Baseline commit inspected: `a34bcecfcd600d685dee6ed77fc281d4c28824e9`.

## 1. Complete Source Code Map

### Build & Project Configuration
| File | Responsibility | Key Audit Findings |
|---|---|---|
| `build.gradle` | Top-level Gradle & plugins | AGP `7.4.2` (outdated, JDK 21 incompatible); `poeditor-android-gradle-plugin:3.3.1` unnecessary. |
| `settings.gradle` | Repositories & module include | Standard Google, MavenCentral, JitPack, `:app`. |
| `gradle.properties` | JVM & AndroidX flags | `useAndroidX=true`, `nonTransitiveRClass=true`, `-Xmx2048m`. |
| `gradle/wrapper/gradle-wrapper.properties` | Wrapper version | Gradle `7.5` (fails on JDK 21); `gradlew` lacked `+x` bit. |
| `app/build.gradle` | App module config & deps | **P0 broken `apply from: '../../_POEditor/dualwallpaper.gradle'`**; `compileSdk 34`, `minSdk 26`, `targetSdk 33`; SESL AndroidX exclusions; proprietary `play:app-update:2.1.0`; nullable `File.list()` in locale scan. |
| `app/proguard-rules.pro` | R8/ProGuard rules | Empty comments only (release minification relies on default rules). |
| `.github/workflows/release.yml` | Release workflow | Deprecated `actions/checkout@v2`, `::set-output`, `actions/create-release@v1`, uploads pre-committed APK. |

### Manifest & Resources
| File | Responsibility | Key Audit Findings |
|---|---|---|
| `app/src/main/AndroidManifest.xml` | Components & permissions | `ThemeTrigger` in `:ws` process without `foregroundServiceType`; `BootReceiver` missing `TIME_SET`/`TIMEZONE_CHANGED`, invalid `ACTION_BOOT`, unfiltered `PACKAGE_REPLACED`, unguarded `LOCKED_BOOT_COMPLETED`; `AboutActivity` unnecessarily `exported="true"`; unnecessary `FOREGROUND_SERVICE`, `POST_NOTIFICATIONS`, `ACCESS_NETWORK_STATE`. |
| `res/xml/preferences.xml` | Main preferences hierarchy | Clean One UI layout (`SwitchBarPreference`, `LayoutPreference` preview, `DropDownPreference` trigger, `Preference` schedule). |
| `res/xml/meta_998_sesl_app.xml` | Samsung One UI Theme Park metadata | Preserved intact. |
| `res/layout/activity_main.xml` | Main `ToolbarLayout` + fragment host | Clean One UI container. |
| `res/layout/activity_about.xml` | `AppInfoLayout` + 3 action buttons | Contains dead POEditor translations button. |
| `res/layout/preference_preview.xml` | `MarginsTabLayout` + `ViewPager2` | Clean One UI subtab preview header. |
| `res/layout/viewpager_page_layout.xml` | Lock + Home preview `CardView` pair | Deprecated `fill_parent`, missing `contentDescription`, fixed `16dp` badge height. |
| `res/layout/dialog_gradient_picker.xml` | Gradient preview + 2 color pickers + shuffle | Missing `contentDescription`; `wrap_content` preview relies on hardcoded `300x500` px bitmap. |
| `res/values/styles.xml` | `PreviewBadge` text style | Uses `10dp` textSize instead of `sp`. |
| `res/values*/strings.xml` | 18 locales (`default` + 17 translations) | Preserved intact; all new strings added cleanly in default `values/strings.xml`. |
| `res/values*/colors.xml` & `drawable*/ic_launcher*` | Adaptive day/night + Material You icon | Preserved intact. |

### Java Source Classes (16 original classes)
| Class | Lines | Responsibility | Key Audit Findings |
|---|---|---|---|
| `BootReceiver.java` | 22 | Restarts triggers on boot/update | No action validation; crashes on `LOCKED_BOOT_COMPLETED` (CE storage locked); calls `startForegroundService()` from background (throws `ForegroundServiceStartNotAllowedException` on API 31+); doesn't handle `TIME_SET`/`TIMEZONE_CHANGED`. |
| `Preferences.java` | 38 | SharedPreferences wrapper | Holds raw `Context` (instead of `applicationContext`); no last-applied state tracking for deduplication; missing safe `isEnabled`/`setEnabled` helpers. |
| `trigger/ThemeTrigger.java` | 90 | Persistent FGS watching `onConfigurationChanged` | **Root cause of Samsung Active Apps entry**; runs in separate `:ws` process; calls `loadWallpapers()` synchronously on main thread; re-applies unconditionally on `onCreate()`; breaks on targetSdk 34 (no `foregroundServiceType`). |
| `trigger/TimeTrigger.java` | 74 | Alarm-based `BroadcastReceiver` | **Off-by-one `<` bug in `isNowDark()`**; uses inexact Doze-deferred `setRepeating()`; runs `loadWallpapers()` synchronously on main thread in `onReceive()` (ANR risk); missing `isEnabled()` check in `onReceive()`; unconditional `loadWallpapers()` in `start()` causes `MainActivity` reload loop (Upstream #9). |
| `utils/TriggerUtil.java` | 37 | Coordinator to start/stop triggers | Tightly coupled to `ThemeTrigger` FGS; `startThemeTrigger` stops `TimeTrigger` and always starts FGS even on `MainActivity.onCreate()`. |
| `utils/WallpaperUtil.java` | 150 | Storage, decode, scale, `WallpaperManager` IPC | **Multiple P0/P1 defects**: main-thread full-res `decodeStream()` (OOM), NPE on null stream/bitmap, unclosed `InputStream` leaks, missing EXIF orientation, uncropped wide overhang (Upstream #28), `scaleToScreenSize()` can produce 0px width/height, non-atomic file writes, `new Handler()` without main Looper, holds Activity `Context`, synchronous `loadWallpapers()`, unguarded `getWallpaperFile()` on API 33+. |
| `utils/BitmapUtil.java` | 32 | Solid color & gradient bitmap generator | No dimension validation (`<= 0` crashes); no downsampled decode / EXIF / center-crop helpers. |
| `utils/DeviceUtil.java` | 29 | Screen metrics & storage permission helper | Uses deprecated `getDefaultDisplay().getRealSize()`; no null check on `WindowManager`; `hasStoragePermission` returns false on API 33+ even though `READ_EXTERNAL_STORAGE` has `maxSdkVersion="32"`. |
| `utils/PlayUpdater.java` | 62 | Google Play In-App Update checker | Fails on all independent APKs; uses deprecated `getActiveNetworkInfo()`; forces `ACCESS_NETWORK_STATE` and GMS dependency. |
| `ui/activity/MainActivity.java` | 129 | Launcher activity, intent handler, fragment host | **NPE on `getIntent().getAction().equals(...)`**; prompts `READ_EXTERNAL_STORAGE` on every launch; unsafe `requestCode >> 2` bitshift check & missing `data != null` guard; injects fragment fields via `initFields()` breaking on Activity recreation; restarts triggers unconditionally on every `onCreate()`. |
| `ui/activity/AboutActivity.java` | 83 | One UI `AppInfoLayout` screen | Calls `PlayUpdater` (always fails on independent APK); unguarded `startActivity` for web URLs; links to dead POEditor project; `exported="true"` in manifest. |
| `ui/adapter/ViewPagerAdapter.java` | 120 | Light/Dark tab preview cards | **P0 crash**: `imageView.getWidth()` is `0` before layout → `createScaledBitmap(..., 0, 0)` throws `IllegalArgumentException`! Also reads View dimensions off main thread, decodes full-res bitmaps without `inSampleSize`, leaks original bitmap, unbounded `new Thread()` per bind, no async race guard. |
| `ui/fragment/PreferencesFragment.java` | 213 | SwitchBar, preview pager, mode dropdown, schedule, related card | Magic numbers `11`/`10` in `getScheduleSummary()` (broken 12h clock handling); unguarded `startActivity()` in related card; obsolete "Service Notification" link; unguarded `findPreference()` calls; full `notifyDataSetChanged()` on every config change. |
| `ui/dialog/WallpaperActionsDialog.java` | 137 | 4-option picker dialog + delete | Decodes full-res wallpaper on main thread just to read pixel `(0,0)` and leaks bitmap; generates full-screen plain/gradient bitmaps on main thread; unsafe `(MainActivity) mContext` casts; requests storage permission on API 33+ where it cannot be granted. |
| `ui/dialog/ColorPickerDialog.java` | 25 | Wraps `SeslColorPickerDialog` | Unchecked `container == null` and `childCount < 2` access when hiding opacity/recent sections. |
| `ui/dialog/GradientPickerDialog.java` | 98 | 2-stop gradient dialog | Cryptic `-(random.nextInt(-Color.BLACK - 1) + 1)`; spawns raw `Thread` allocating bitmaps on every change instead of lightweight `GradientDrawable`; no recycle on previous preview bitmap. |

## 2. Historical `LiveWallpaper.java` Post-Mortem (Pre-v2.0.0 Commit `3a3d4de^`)

Inspecting git history (`git show 3a3d4de^:...LiveWallpaper.java`) revealed why upstream removed Live Wallpaper mode in v2.0.0:
1. **Infinite 100% CPU Draw Loop**: Lines 64–67 unconditionally executed `if (visible) handler.post(runnable);` at the end of `draw()`, causing the engine to decode the full bitmap from disk and redraw continuously as fast as the CPU could loop whenever visible!
2. **No Multi-Engine Support**: Stored a single `private DynamicThemeEngine dynamicThemeEngine` field on the Service, so opening the wallpaper preview overwrote the live engine reference.
3. **No Background Decoding or Caching**: Called `BitmapFactory.decodeFile()` synchronously on the main thread inside `draw()` with zero caching and zero `inSampleSize` downsampling.
4. **No Null Safety**: Did not check if `BitmapFactory.decodeFile()` returned `null` or if `surfaceFrame` had 0 width/height.

Every single one of those historical flaws was an implementation defect in v1 `LiveWallpaper.java` — **not** an inherent flaw of Android's `WallpaperService` API.
