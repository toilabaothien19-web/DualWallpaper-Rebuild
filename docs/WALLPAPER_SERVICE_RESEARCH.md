# Android `WallpaperService` Research & Engineering Design

## 1. Official API Analysis

Reference documentation studied:
- `android.service.wallpaper.WallpaperService`
- `android.service.wallpaper.WallpaperService.Engine`
- Android Multi-Display System Decorations (`android:supportsMultipleDisplays="true"`)

### Key Lifecycle Callbacks & Design Rules

1. **`onCreateEngine()`**:
   - The system may create **multiple `Engine` instances simultaneously** (for example: one live Home Screen engine, one Preview engine in the Wallpaper Picker, and separate engines for cover + inner displays on Samsung Galaxy Z Fold devices).
   - **Design rule**: Track active engines in a thread-safe collection (`CopyOnWriteArraySet<DualWallpaperEngine>`) instead of a single field (fixing v1 `LiveWallpaper.java`'s single-reference overwrite bug).
2. **`onConfigurationChanged(Configuration newConfig)`**:
   - Invoked by the Android framework on the `WallpaperService` whenever system configuration changes, including manual Dark Mode toggles, scheduled Dark Mode, and Samsung Modes & Routines Dark Mode switches.
   - Always bitmask `(newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES` (preserving PR #5 fix) so unrelated configuration changes (keyboard, orientation, font scale, locale) do not falsely trigger wallpaper switches.
3. **`onSurfaceChanged(SurfaceHolder holder, int format, int width, int height)`**:
   - Invoked when the surface is first created, resized, rotated, or transitioned on a foldable display.
   - Records `mSurfaceWidth` / `mSurfaceHeight`, invalidates cached bitmap if dimensions changed, and schedules a single async decode + draw.
4. **`onVisibilityChanged(boolean visible)`**:
   - **Critical CPU & battery rule**: Never run a continuous draw loop!
   - When `visible == false`: do zero drawing and zero CPU work.
   - When `visible == true`: only redraw if the surface has not been drawn yet or if the active wallpaper/theme changed while invisible (`mNeedsRedraw == true`).
5. **`onSurfaceDestroyed(SurfaceHolder holder)` & `onDestroy()`**:
   - Cancel pending draw tasks for that engine, clear its cached bitmap reference, and unregister from the active engine set to prevent memory leaks.
6. **`onComputeColors()` & `notifyColorsChanged()` (API 27+)**:
   - Returns `WallpaperColors.fromBitmap(mCachedBitmap)` so Android 12+ Material You / Monet and compatible OEM color-extraction pipelines receive accurate primary/secondary/tertiary colors immediately after Light ↔ Dark switching (addressing Upstream Issue #11).
7. **`android:supportsMultipleDisplays="true"`**:
   - Declared in `res/xml/dual_wallpaper.xml` so Samsung Galaxy Z Fold / Z Flip and multi-display setups bind per-display engines sized accurately to each screen (addressing Upstream Issue #23).
8. **`onTrimMemory(int level)`**:
   - When `level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN` or low memory, releases any off-screen/invisible engine bitmap caches cleanly and marks `mNeedsRedraw = true` for next visibility.

## 2. Why Upstream v1 `LiveWallpaper.java` Failed vs. Reborn Design

| Defect in Upstream v1 (`3a3d4de^`) | Reborn `DualWallpaperService` Fix |
|---|---|
| Infinite `handler.post(runnable)` loop while visible (60+ bitmap decodes/sec!) | Strictly event-driven single draw on surface/visibility/theme/file change (0 FPS idle) |
| Synchronous `BitmapFactory.decodeFile()` on main thread | Bounded background `ExecutorService` with `inJustDecodeBounds` + `inSampleSize` |
| Single `Engine` reference field | `CopyOnWriteArraySet` supporting preview + live + multi-display engines |
| No null/0-dimension checks (`surfaceFrame.width() == 0`) | Strict `width > 0 && height > 0`, `surface.isValid()`, `lockCanvas()` null guard |
| Never recycled old bitmaps | Releases/recycles replaced bitmaps and clears invisible caches on `onTrimMemory()` |
| No `onComputeColors()` | Implements `onComputeColors()` + `notifyColorsChanged()` (API 27+) |
| Hardcoded portrait/landscape assumption | Exact float center-crop matrix for any surface aspect ratio (portrait, landscape, foldable) |
| Only checked Theme mode | Respects `Preferences.isEnabled()`, `changeWithTheme()` (Theme mode), and `TimeTrigger` (Time mode) |

## 3. Independent Home & Lock Screen Verification Analysis

- When `DualWallpaperService` is active on Home Screen:
  - Home Screen displays `HOME_LIGHT` or `HOME_DARK` directly on the `Engine` surface.
  - Lock Screen is updated asynchronously via `WallpaperManager.setStream(stream, null, true, WallpaperManager.FLAG_LOCK)` using `LOCK_LIGHT` or `LOCK_DARK` (if configured).
- **Platform caveat requiring physical Samsung validation**:
  - On standard AOSP Android 8–15, `WallpaperManager.setStream(..., FLAG_LOCK)` detaches Lock Screen from a shared Live Wallpaper and sets an independent static Lock Screen image while keeping the Live Wallpaper on Home Screen.
  - Some Samsung One UI versions also offer explicit "Home screen" vs "Home and Lock screens" selection in the Live Wallpaper confirmation UI. Physical Samsung One UI testing (documented in `docs/TEST_PLAN.md` and `docs/SAMSUNG_COMPATIBILITY.md`) is required to verify both selection paths on One UI 6/7/8.
