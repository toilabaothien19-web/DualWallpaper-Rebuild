# Root Cause Analysis — Critical & High-Severity Defects

## 1. Samsung One UI "Active Apps" / Android 13+ Task Manager Entry (P1 — Highest Priority)

### Observed Symptom
Samsung One UI displays `DualWallpaper` continuously in the Quick Panel **Active apps** (Android 13+ Foreground Services Task Manager) with a running elapsed timer and a **Stop** button, alongside a persistent notification channel.

### Exact Root Cause
1. `ThemeTrigger.java` extends `android.app.Service` and calls `context.startForegroundService(...)` (`ThemeTrigger.java:26`) followed by `startForeground(3000, buildForegroundNotification())` (`ThemeTrigger.java:49`) returning `START_STICKY`.
2. `AndroidManifest.xml:64-67` pins `ThemeTrigger` to a separate OS process (`android:process=":ws"`) and declares `FOREGROUND_SERVICE` + `POST_NOTIFICATIONS`.
3. Starting in Android 13 (API 33), SystemUI's FGS Task Manager ("Active apps" on Samsung One UI) unconditionally lists **every app with an active Foreground Service**, regardless of whether the notification channel is set to `IMPORTANCE_MIN` or hidden by the user.
4. The *only* reason `ThemeTrigger` existed as a Foreground Service was to keep a component alive to receive `Service.onConfigurationChanged(Configuration)` when `uiMode` toggles between Light and Dark mode, because Android restricts implicit manifest receivers for `ACTION_CONFIGURATION_CHANGED`.
5. On Android 14+ (API 34+), keeping a persistent FGS for passive theme monitoring is actively incompatible with platform policy (`MissingForegroundServiceTypeException` without a valid FGS type) and is frequently killed by OEM battery optimizers (Upstream Issue #15).

### Architectural Resolution
Replace `ThemeTrigger` persistent FGS with a system-bound `WallpaperService` (`DualWallpaperService`) running in the primary process, paired with event-driven `WallpaperManager.FLAG_LOCK` synchronization for independent Lock Screen profiles and an exact/Doze-resilient `TimeTrigger` for scheduled switching. Because `WallpaperService` is bound by Android's `WallpaperManagerService` (`BIND_WALLPAPER`) and never calls `startForeground()`, it **never** registers as a Foreground Service and **never** appears in Samsung Active Apps.

---

## 2. Broken Out-of-the-Box Gradle Build (P0)

### Exact Root Cause
1. `app/build.gradle:47` contains `apply from: '../../_POEditor/dualwallpaper.gradle'`, referencing a private file outside the Git repository.
2. `gradle-wrapper.properties` specifies Gradle `7.5` with AGP `7.4.2`, which fails to initialize on modern JDK 21 toolchains.
3. `gradlew` lacked executable file mode bits (`0644` instead of `0755`).

---

## 3. `ViewPagerAdapter` `0×0` Preview Crash & Bitmap Memory Churn (P0)

### Exact Root Cause
In `ViewPagerAdapter.java:73-87`, `onBindViewHolder()` immediately launches `new Thread(...)` calling `imageView.getWidth()` and `imageView.getHeight()` before the first layout pass completes (returning `0`). Computing `scale = Math.max(0/w, 0/h) = 0.0` causes `Bitmap.createScaledBitmap(image, 0, 0, true)` to throw `IllegalArgumentException: width and height must be > 0` on the worker thread, crashing the app. Additionally, full-resolution images are decoded without `inSampleSize`, intermediate bitmaps are never recycled, and view dimensions are read off the UI thread.

---

## 4. `MainActivity` Startup `NullPointerException` & Fragment State Loss (P0)

### Exact Root Cause
1. `MainActivity.java:66`: `getIntent().getAction().equals(Intent.ACTION_ATTACH_DATA)` crashes with `NullPointerException` whenever launched by an explicit `Intent` without an action (including from Android's Live Wallpaper `settingsActivity` button or ADB launch).
2. `MainActivity.java:59-64` passes runtime references via `fragment.initFields(mAdapter, mWallpaperUtil)`. When `MainActivity` is recreated by Android (e.g., Dark Mode switch or process death), `FragmentManager` recreates `PreferencesFragment` before `initFields()` runs, causing `mAdapter == null` and dropping the wallpaper preview preference.

---

## 5. `WallpaperUtil` OOM, NPE, Missing EXIF, Uncropped Overhang & Main-Thread I/O (P0/P1)

### Exact Root Cause
1. `saveFromIntent()` calls `streamToBitmap(openInputStream(data))` synchronously on the main thread with no `inJustDecodeBounds`/`inSampleSize` downsampling — decoding a 50MP–200MP Samsung camera photo allocates hundreds of MB on the UI thread (OOM / ANR) and never closes the `InputStream`.
2. Null streams or unreadable images produce `bitmap == null`, causing NPE in `scaleToScreenSize(bitmap)`.
3. No EXIF orientation parsing is performed (`ExifInterface`), rotating portrait camera photos sideways.
4. `scaleToScreenSize()` uses `Math.max(screenW/imgW, screenH/imgH)` without cropping the overflowing axis, leaving images wider than the display and causing launchers to switch to scrollable wallpapers (Upstream Issue #28).
5. `loadWallpaper()` opens `Files.newInputStream(...)` without closing it and executes `WallpaperManager.setStream()` synchronously on whatever thread calls it (including the main thread from `ThemeTrigger` and `TimeTrigger`), causing SystemUI/App ANRs (Upstream Issue #7).

---

## 6. `TimeTrigger` Off-by-One Boundary, Inexact Alarms & Activity Reload Loop (P1)

### Exact Root Cause
1. `TimeTrigger.isNowDark()` (`TimeTrigger.java:55`) uses strict inequality `startTime < timeOfDay` instead of `startTime <= timeOfDay`. At the exact scheduled dark-mode start minute (e.g., 19:00), `isNowDark()` evaluates `false` (Light Mode)!
2. `TimeTrigger.start()` uses `AlarmManager.setRepeating()`, which Android makes inexact and defers aggressively under Doze mode, and `BootReceiver` does not listen to `TIME_SET` or `TIMEZONE_CHANGED`.
3. `TimeTrigger.onReceive()` executes `loadWallpapers()` synchronously on the main thread without `goAsync()` and without verifying `preferences.isEnabled() && !preferences.changeWithTheme()`.
4. `MainActivity.onCreate()` → `TriggerUtil.startTimeTrigger()` → `TimeTrigger.start()` unconditionally calls `loadWallpapers()`. On Android 12+, updating the wallpaper triggers Material You dynamic color recalculation → `MainActivity` configuration change & recreation → `onCreate()` → `loadWallpapers()` → infinite loop (Upstream Issue #9, noted by author's `//TODO fix activity reload loop`).

---

## 7. `BootReceiver` Direct-Boot Crash & Unfiltered Broadcast Wakeups (P1)

### Exact Root Cause
`AndroidManifest.xml:77-86` registers `BootReceiver` for `LOCKED_BOOT_COMPLETED` (without `directBootAware` or user-unlock check — accessing credential-encrypted `SharedPreferences` throws `IllegalStateException` before first unlock), registers `PACKAGE_REPLACED` without `<data android:scheme="package"/>` (firing on every app install/update on the device), and registers nonexistent `android.intent.action.BOOT`.
