# Performance Audit & Optimization Analysis

> **Measurement honesty note**: Because no physical Android device or Android emulator is available in this remote sandbox, runtime RAM/CPU profiler traces (`adb shell dumpsys meminfo` / `gfxinfo` / `batterystats`) could not be collected on-device. All quantitative figures below are derived from deterministic algorithmic/memory footprint analysis of the source code; on-device benchmarking commands are provided in Section 5.

## 1. Memory & Bitmap Allocation Improvements

| Operation | Upstream v2.0.2 | DualWallpaper Reborn | Analytical Impact |
|---|---|---|---|
| **Decoding a 108MP (12000×9000) camera photo** | Unsampled full decode on UI thread: `12000 × 9000 × 4B ≈ 432 MB` peak RAM (instant OOM) + unrecycled scaled copy | Two-pass `inJustDecodeBounds` + `inSampleSize = 2` (or `4` for taller sensors) off UI thread → `~108 MB` transient, immediately cropped to screen size (`1080×2400×4B ≈ 10.4 MB`) & intermediates recycled | **≥75% reduction in peak transient decode allocation**; prevents OOM crashes |
| **4 Preview thumbnails in `ViewPagerAdapter`** | Decoded 4 full-screen bitmaps without `inSampleSize` + created 4 scaled bitmaps without recycling originals (`~4 × 2 × 10.4 MB ≈ 83 MB` transient) | Two-pass `inSampleSize` matched to preview card (`~385×850`, `inSampleSize = 2` or `4`) + immediate intermediate recycling (`~4 × 1.3 MB ≈ 5.2 MB`) | **~90% reduction in preview decode memory** |
| **Plain color initial pixel sample** | Decoded full-screen wallpaper on UI thread (`~10.4 MB`) and never recycled it | `BitmapUtil.sampleTopLeftColor()` decodes at `16×16` (`~1 KB`) on background thread & recycles in `finally` | **>99.9% reduction** & zero UI jank |
| **Gradient picker preview** | Spawned raw `new Thread` allocating `300×500×4B` (`~600 KB`) bitmap on every color/shuffle tap without recycling previous bitmap | Hardware-accelerated `GradientDrawable` (`0 bytes` bitmap allocation) | **100% elimination of preview bitmap allocations & thread churn** |
| **Secondary `:ws` process** | Separate ART process resident 24/7 (`~25–45 MB` PSS typical baseline for Android process) | Eliminated completely; `DualWallpaperService` runs in primary process | Eliminates an entire redundant Android OS process |

## 2. CPU & Main-Thread Responsiveness

- **Eliminated main-thread blocking**:
  - `WallpaperUtil.saveFromUri()`, `saveFromCurrent()`, `savePlainColor()`, `saveGradientColor()`, and `applyWallpapersAsync()` all execute on a single serialized background thread (`DualWallpaper-IO`).
  - `TimeTrigger.onReceive()` and `BootReceiver.onReceive()` use `goAsync()` instead of running synchronous `WallpaperManager.setStream()` IPC on the main BroadcastReceiver thread.
  - `DualWallpaperService.DualWallpaperEngine` decodes and renders on a dedicated single-thread render executor (`DualWallpaper-Render`).
- **Eliminated redundant wallpaper re-application**:
  - Added `(mode, fileLastModified)` applied-state tracking in `Preferences`, eliminating redundant `WallpaperManager.setStream()` calls on `MainActivity.onCreate()`, repeated config changes, and Material You reload loops (Upstream #9).

## 3. Battery & Background Execution

- **Zero continuous polling / zero periodic jobs**: No `WorkManager` polling, no timers, no wake locks acquired by app code.
- **Zero-FPS idle rendering**: Unlike upstream v1 `LiveWallpaper.java` (which called `handler.post(runnable)` in an infinite loop while visible), `DualWallpaperService` draws strictly once per surface/theme/file event and executes zero instructions while idle or screen-off.
- **Cache release under memory pressure**: `DualWallpaperService.onTrimMemory()` releases cached bitmaps for invisible engines when Android signals background memory trim.

## 4. Thread Pool Governance

Replaced unbounded `new Thread(...).start()` calls across `WallpaperUtil`, `ViewPagerAdapter`, and `GradientPickerDialog` with bounded, named executors (`DualWallpaper-IO` single-thread, `DualWallpaper-Render` single-thread, `DualWallpaper-Preview` fixed 2-thread pool), preventing thread explosion and disk/IPC race conditions.

## 5. On-Device Verification Commands (For Physical Samsung Testing)

```bash
# Measure memory footprint (verify no :ws process exists)
adb shell dumpsys meminfo de.dlyt.yanndroid.dualwallpaper
adb shell ps -A | grep dualwallpaper

# Verify zero Foreground Services are running
adb shell dumpsys activity services de.dlyt.yanndroid.dualwallpaper | grep -E "isForeground|ServiceRecord"

# Measure battery & wakeup stats over 24h
adb shell dumpsys batterystats de.dlyt.yanndroid.dualwallpaper

# Measure UI frame drops (jank) while scrolling and picking wallpapers
adb shell dumpsys gfxinfo de.dlyt.yanndroid.dualwallpaper framestats
```
