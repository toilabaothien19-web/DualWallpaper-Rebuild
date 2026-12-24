# Upstream Repository Audit (`Yanndroid/DualWallpaper`)

Audit conducted via official GitHub CLI (`gh`) against `https://github.com/Yanndroid/DualWallpaper` on 2026-12-17.

## 1. Repository Metadata & Release History

- **Upstream Repo**: `Yanndroid/DualWallpaper` (182 stars, MIT License, active default branch `master`, not archived, last push `2024-04-24T23:16:18Z`).
- **Fork Sync Status**: Current fork `master` is at `a34bcecfcd600d685dee6ed77fc281d4c28824e9` (`v2.0.2`), matching upstream HEAD.
- **Releases & Tags (8 total)**:
  - `v2.0.2` (2024-04-24): Refactoring, string updates, dependency bumps, PlayUpdater, attempted fix for #9 (`resConfigs`).
  - `v2.0.1` (2023-04-13): Fix crash with "Use current".
  - `v2.0.0` (2023-04-13): Removed buggy v1 Live Wallpaper mode; added Time trigger, plain & gradient colors, One UI 5 theming, monochrome adaptive icon.
  - `v1.1.3` (2022-09-12): Indonesian & Thai translations.
  - `v1.1.2` (2022-09-12): German, French, Hungarian, Italian, Vietnamese translations.
  - `v1.1.1` (2022-07-29): Fix crash with big wallpapers.
  - `v1.1.0` (2022-06-14): Removed internal updater; improved UI (PRs #1 & #2 by `salvogiangri` / BlackMesa123).
  - `v1.0.0` (2022-06-09): Initial release.

## 2. Pull Requests Audit (3 total, all merged)

| PR | Title | Author | State | Merged | Relevance / Findings |
|---|---|---|---|---|---|
| [#1](https://github.com/Yanndroid/DualWallpaper/pull/1) | `app: ui: improvements` | salvogiangri | MERGED | 2022-06-11 | Established `PreferencesFragment` + `ViewPagerAdapter` + `preference_preview.xml` UI architecture (preserved). |
| [#2](https://github.com/Yanndroid/DualWallpaper/pull/2) | `app: ui: minor bug fixes` | salvogiangri | MERGED | 2022-06-12 | Refined `viewpager_page_layout.xml` and `PreferencesFragment`. |
| [#5](https://github.com/Yanndroid/DualWallpaper/pull/5) | `Fixes` | eltos | MERGED | 2023-01-04 / 2023-04-10 | Fixed `uiMode & Configuration.UI_MODE_NIGHT_MASK` bitmasking (still used) and fixed float division aspect-ratio cropping in old `LiveWallpaper.java` (removed in `3a3d4de`, lesson applied to new `DualWallpaperService`). |

## 3. Complete GitHub Issues Audit (26 issues: #3–#4, #6–#29)

Every issue on `Yanndroid/DualWallpaper` was retrieved and inspected individually:

| # | Title | Reported | Status | Reproducible in v2.0.2? | Affects Android 13–15 / One UI? | Assessment & Reborn Action |
|---|---|---|---|---|---|---|
| [#3](https://github.com/Yanndroid/DualWallpaper/issues/3) | Switch wallpaper based on time | 2022-07-13 | CLOSED | Implemented in v2.0.0 | Yes | Preserved and hardened (exact/Doze alarms, `<` boundary fix, reboot/timezone/clock recovery). |
| [#4](https://github.com/Yanndroid/DualWallpaper/issues/4) | Choose plain fill color | 2022-07-13 | CLOSED | Implemented in v2.0.0 | Yes | Preserved and optimized (moved bitmap generation & pixel sampling off main thread). |
| [#6](https://github.com/Yanndroid/DualWallpaper/issues/6) | Fade between images? | 2023-01-15 | CLOSED | Feature request | N/A | Out of scope for core maintenance; static lock screen does not support continuous opacity blending. |
| [#7](https://github.com/Yanndroid/DualWallpaper/issues/7) | SystemUI keeps hanging | 2023-01-17 | CLOSED | **Partially still present** | Yes | Upstream reduced bitmap sizes in v2.0.0, **but** `ThemeTrigger.onConfigurationChanged()` and `TimeTrigger.onReceive()` STILL call `WallpaperManager.setStream()` synchronously on the main thread, and `WallpaperUtil.scaleToScreenSize()` still saves oversized wide images. **Fixed** by moving all wallpaper application to a serialized background executor, cropping to screen size, and rendering Home via `DualWallpaperService`. |
| [#8](https://github.com/Yanndroid/DualWallpaper/issues/8) | Feature Request: Crop image | 2023-04-13 | OPEN | Yes (no cropper exists; `TODO` in `MainActivity.java:91`) | Yes | **Addressed** via lightweight built-in pure-Java `CropWallpaperActivity` with pinch-zoom/drag and screen-aspect framing (no heavy third-party dependency conflicts). |
| [#9](https://github.com/Yanndroid/DualWallpaper/issues/9) | App keep changing color and freeze | 2023-04-18 | CLOSED | **Still partially present in Time mode** | Yes (Android 12+ Monet) | Upstream attempted fix in `a8fadc6` (ThemeTrigger), **but** `TimeTrigger.start()` line 40 still had `//TODO fix activity reload loop` — calling `loadWallpapers()` unconditionally inside `MainActivity.onCreate()` triggers Material You color reload → Activity recreation → infinite loop! **Fixed** via idempotent last-applied state tracking. |
| [#10](https://github.com/Yanndroid/DualWallpaper/issues/10) | Multiple wallpapers/slideshow | 2023-05-31 | CLOSED | Feature request (declined upstream) | N/A | Out of scope; DualWallpaper's purpose is Light/Dark dual profiles. |
| [#11](https://github.com/Yanndroid/DualWallpaper/issues/11) | Can we update color palette with background image? | 2023-08-03 | OPEN | Yes (One UI 4/5/6/7) | Yes (Samsung One UI) | **Improved**: `DualWallpaperService.Engine` now implements `onComputeColors()` (API 27+) and calls `notifyColorsChanged()` when wallpapers change, properly notifying Android Monet/WallpaperColors. Note: Samsung One UI's proprietary Color Palette auto-apply policy still requires physical Samsung verification and may require user confirmation in Wallpaper & Style settings. |
| [#12](https://github.com/Yanndroid/DualWallpaper/issues/12) | Feature request: Multiple Wallpapers (Lock screen rotation) | 2023-08-11 | CLOSED | Supported by leaving Lock screen unset | Yes (One UI) | **Preserved**: When Lock Screen slots are unset, DualWallpaper Reborn never touches `FLAG_LOCK`, keeping Samsung Dynamic Lock Screen intact. |
| [#13](https://github.com/Yanndroid/DualWallpaper/issues/13) | Day/night time based on current location (sunrise/sunset) | 2023-10-22 | OPEN | Feature request | N/A | Deferred (P4); requires location permission or network API, whereas project policy avoids unnecessary permissions and network services. |
| [#14](https://github.com/Yanndroid/DualWallpaper/issues/14) | Day and night icons for icon packs | 2023-10-24 | CLOSED | Informational (adaptive day/night icon) | Yes | Preserved intact (day/night adaptive icon + One UI monochrome + `meta_998_sesl_app.xml`). |
| [#15](https://github.com/Yanndroid/DualWallpaper/issues/15) | Scheduled dark mode update doesn't trigger wallpaper update | 2023-12-10 | OPEN | **Yes — Critical Root Cause** | Yes (One UI 5.1+, Android 13/14+) | Persistent `ThemeTrigger` Foreground Service is killed by aggressive OEM battery optimization (Samsung/MIUI/OnePlus) AND violates Android 14 FGS rules. **Addressed** by replacing `ThemeTrigger` FGS with OS-bound `DualWallpaperService` (`WallpaperService`), which Android's `WallpaperManagerService` keeps bound across scheduled dark mode transitions without FGS restrictions! |
| [#16](https://github.com/Yanndroid/DualWallpaper/issues/16) | Live wallpapers support (3rd party) | 2024-01-03 | CLOSED | Platform limitation | Yes | Android forbids third-party apps from silently switching between other apps' Live Wallpapers without `SET_WALLPAPER_COMPONENT` system permission. Documented. |
| [#17](https://github.com/Yanndroid/DualWallpaper/issues/17) | Small gallery of sample wallpapers | 2024-01-10 | OPEN | Feature request | N/A | Out of scope (P4); avoids bloating APK or adding network dependencies. |
| [#18](https://github.com/Yanndroid/DualWallpaper/issues/18) | Publish on F-Droid | 2024-03-20 | OPEN | Blocked by proprietary `com.google.android.play:app-update` | Yes | **Unblocked**: Removed `PlayUpdater` & proprietary Google Play In-App Update dependency so the app is 100% FOSS/independent APK ready. |
| [#19](https://github.com/Yanndroid/DualWallpaper/issues/19) | Option to set 1 wallpaper for both lock and home | 2024-04-06 | OPEN | Feature request | Yes | Evaluated (P4); preserved all 4 independent slots; can apply same image easily via picker/share. |
| [#20](https://github.com/Yanndroid/DualWallpaper/issues/20) | "Your current wallpaper is not supported" Toast message | 2024-04-20 | CLOSED | Yes on Android 13+ | Yes (Android 13/14/15) | Android 13/14 removed `READ_EXTERNAL_STORAGE` access to `WallpaperManager.getWallpaperFile()`. **Improved**: Instead of futilely re-prompting for storage permission on API 33+, DualWallpaper Reborn detects API 33+ and shows a clear message explaining the Android restriction, while keeping "Use current" functional on API 26–32. |
| [#21](https://github.com/Yanndroid/DualWallpaper/issues/21) | [Feature request] Animations (fade between lock & home) | 2024-04-25 | CLOSED | Upstream note on v1 LiveWallpaper | Yes | Upstream's comment confirms why v1 `LiveWallpaper.java` drained battery: its broken `handler.post(runnable)` loop redrew continuously like a video! Reborn's `DualWallpaperService` only draws on state/surface change (0 FPS when idle). |
| [#22](https://github.com/Yanndroid/DualWallpaper/issues/22) | [Suggestion] Add Live Wallpaper support | 2024-07-31 | CLOSED | Duplicate of #16 | Yes | Same Android platform restriction as #16. |
| [#23](https://github.com/Yanndroid/DualWallpaper/issues/23) | [Request] Foldable Devices (Z Fold 5 inner/outer display bug) | 2024-11-02 | OPEN | Yes | Yes (Samsung Galaxy Z Fold/Flip) | **Improved**: `DualWallpaperService` declares `android:supportsMultipleDisplays="true"` and each `Engine` renders using its own `SurfaceHolder` dimensions, cleanly adapting to both cover and inner foldable screens. (Separate image profiles per physical fold display remains a P4 enhancement requiring physical foldable testing.) |
| [#24](https://github.com/Yanndroid/DualWallpaper/issues/24) | More time slots | 2025-01-29 | OPEN | Feature request | N/A | Out of scope (P4); DualWallpaper focuses on Light/Dark pairs. |
| [#25](https://github.com/Yanndroid/DualWallpaper/issues/25) | Change only on some days of the week | 2025-03-28 | OPEN | Feature request | N/A | Out of scope (P4). |
| [#26](https://github.com/Yanndroid/DualWallpaper/issues/26) | Live support | 2025-10-28 | OPEN | Duplicate of #16 | Yes | Same Android platform restriction as #16. |
| [#27](https://github.com/Yanndroid/DualWallpaper/issues/27) | Localization project not found | 2025-12-31 | OPEN | Yes (`POEDITOR_URL` dead; `../../_POEditor/dualwallpaper.gradle` missing) | N/A | **Fixed**: Removed broken POEditor plugin/gradle include and removed broken POEditor button from `AboutActivity`. |
| [#28](https://github.com/Yanndroid/DualWallpaper/issues/28) | Scrollable wallpaper issue | 2026-03-06 | OPEN | **Yes — Confirmed Bug in `WallpaperUtil.scaleToScreenSize()`** | Yes | `scaleToScreenSize()` scales to `max(screenW/imgW, screenH/imgH)` without cropping the excess width, producing images wider than the screen that Android launchers treat as scrollable! **Fixed** via exact screen-aspect center-crop & interactive cropper. |
| [#29](https://github.com/Yanndroid/DualWallpaper/issues/29) | Suggestion: Dynamic Wallpaper Cycle (Fading) | 2026-08-28 | OPEN | Feature request (duplicate of #6) | N/A | Out of scope (P4). |
