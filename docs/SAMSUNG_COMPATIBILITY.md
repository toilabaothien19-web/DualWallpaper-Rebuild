# Samsung One UI Compatibility Analysis

> **Hardware verification disclosure**: No physical Samsung Galaxy device was available in this remote environment. All items below reflect code-level compatibility design and known Samsung One UI framework behavior, with physical validation steps listed in `docs/TEST_PLAN.md`.

## 1. Samsung One UI Active Apps / Task Manager

- **Previous behavior (v2.0.2)**: Because `ThemeTrigger` ran a persistent Foreground Service (`startForeground(3000, ...)`) in process `:ws`, Samsung One UI (One UI 5.0+ / Android 13+) permanently displayed **DualWallpaper** in the Quick Panel **Active apps** list with an elapsed timer and a **Stop** button.
- **Reborn behavior**: `ThemeTrigger` FGS, `FOREGROUND_SERVICE` permission, `POST_NOTIFICATIONS` permission, and process `:ws` have all been removed. Device Theme mode uses system-bound `DualWallpaperService` (`BIND_WALLPAPER`), and Time mode uses `AlarmManager` (`TimeTrigger`). Neither registers a Foreground Service, so DualWallpaper will not appear in Samsung Active Apps.

## 2. Independent Home & Lock Screen Wallpapers on One UI

- **Home Screen**: Rendered directly by `DualWallpaperService.Engine` (`HOME_LIGHT` / `HOME_DARK`), or static `FLAG_SYSTEM` in Time-only static mode.
- **Lock Screen**: Independently applied via `WallpaperManager.setStream(stream, null, true, WallpaperManager.FLAG_LOCK)` (`LOCK_LIGHT` / `LOCK_DARK`).
- **Dynamic Lock Screen / Samsung Wallpaper Services preservation (Upstream #12)**: If both Lock Screen slots are left empty, DualWallpaper never calls `WallpaperManager.setStream(..., FLAG_LOCK)`, leaving Samsung's native Lock Screen services untouched.
- **Physical verification item**: Verify on One UI 6 / 7 / 8 both when the user applies `DualWallpaperService` to "Home screen" only AND when applying to "Home and Lock screens" (confirming `FLAG_LOCK` detaches Lock Screen cleanly on One UI's custom `WallpaperManagerService`).

## 3. Scheduled Dark Mode & Samsung Modes and Routines (Upstream #15)

- **Why v2.0.2 failed**: Samsung Device Care / Adaptive Battery often restricted or killed the `:ws` Foreground Service overnight, preventing `ThemeTrigger.onConfigurationChanged()` from firing when One UI's Scheduled Dark Mode or a Samsung Mode/Routine toggled Dark Mode.
- **Reborn improvement**: Because `DualWallpaperService` is bound directly by Android's `WallpaperManagerService` as the active system wallpaper, One UI delivers `onConfigurationChanged(newConfig)` directly to `DualWallpaperService` whenever the system theme toggles (manual Quick Panel toggle, Scheduled Dark Mode, or Modes & Routines).
- **Time mode under Samsung Sleeping Apps**: If a user relies on **Time** trigger mode (AlarmManager) rather than Device Theme mode, Samsung's "Deep sleeping apps" list can still restrict alarms for unused apps. We preserved a direct "App Info" shortcut in the Related Links card so users can set Battery to **Unrestricted** if needed.

## 4. One UI Visual & Theming Fidelity

- Preserved all Samsung One UI metadata in `AndroidManifest.xml` (`SamsungBasicInteraction = SEP10`, `com.samsung.android.icon_container.*`, `theming-meta`, `meta_998_sesl_app.xml`, `com.sec.android.app.launcher.icon_theme = themeColor`).
- Preserved adaptive Day/Night + Material You monochrome launcher icon (`ic_launcher.xml`, `values-v31/colors.xml`, `values-night-v31/colors.xml`).
- Preserved `io.github.oneuiproject:design:1.2.6` + `io.github.oneuiproject.sesl:*` widgets (`ToolbarLayout`, `SwitchBarPreference`, `MarginsTabLayout`, `StartEndTimePickerDialog`, `SeslColorPickerDialog`, `AppInfoLayout`, `PreferenceRelatedCard`).
- Preserved Samsung `"com.samsung.intent.action.WALLPAPER_SETTING"` ("Wallpaper and Style") shortcut in Related Links card (safely resolved via `resolveActivity` + `try/catch`).
- Built new `CropWallpaperActivity` with One UI `ToolbarLayout` and `oui_round_and_bgcolor` bottom bar matching Samsung's native aesthetic.

## 5. Samsung Color Palette (Upstream #11) & Foldables (Upstream #23)

- **Color Palette**: `DualWallpaperService.Engine` implements `onComputeColors()` and calls `notifyColorsChanged()`. While standard Android Material You immediately refreshes accent colors, Samsung One UI's Color Palette implementation historically caches/gates palette auto-updates differently; physical Samsung testing is required to confirm whether One UI auto-updates or still requires manual Wallpaper & Style confirmation.
- **Galaxy Z Fold / Z Flip**: `res/xml/dual_wallpaper.xml` sets `android:supportsMultipleDisplays="true"`, and each `DualWallpaperEngine` caches and renders to its own `SurfaceHolder` dimensions. Separate image slots specifically for Cover vs Main foldable screens remain a documented P4 enhancement requiring foldable hardware testing.
