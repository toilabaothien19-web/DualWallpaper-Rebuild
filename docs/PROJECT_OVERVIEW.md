# DualWallpaper Reborn — Project Overview

## 1. Identity & Provenance

| Attribute | Value |
|---|---|
| **Project Name** | DualWallpaper Reborn (fork of DualWallpaper) |
| **Upstream Repository** | `https://github.com/Yanndroid/DualWallpaper` |
| **Fork Repository** | `https://github.com/toilabaothien19-web/DualWallpaper` |
| **Baseline Commit** | `a34bcecfcd600d685dee6ed77fc281d4c28824e9` (`v2.0.2`, 2024-04-24) |
| **Development Branch** | `rebuild` (preserving `master` cleanly at `a34bcec`) |
| **Application ID** | `de.dlyt.yanndroid.dualwallpaper` (debug suffix `.debug`) |
| **Language** | Java (preserved — no Kotlin/Compose rewrite) |
| **UI System** | Samsung One UI (`io.github.oneuiproject:design` + `io.github.oneuiproject.sesl:*`) |
| **Primary Target** | Samsung Galaxy devices running Samsung One UI |
| **Secondary Target** | Standard Android devices (API 26+ / Android 8.0+) |
| **Distribution** | Independent APK (offline, no ads, no analytics, no Google Play lock-in, no root) |
| **License** | MIT License — original copyright `Copyright (c) 2022 Yanndroid` preserved |

## 2. Preserved Core Capabilities

All existing working capabilities from upstream `v2.0.2` are preserved:

1. **Four Independent Wallpaper Profiles**:
   - Light Mode — Home Screen (`wallpaper_home_light`)
   - Dark Mode — Home Screen (`wallpaper_home_dark`)
   - Light Mode — Lock Screen (`wallpaper_lock_light`)
   - Dark Mode — Lock Screen (`wallpaper_lock_dark`)
2. **Wallpaper Sources**:
   - Local image selection (upgraded to Photo Picker / document picker without global storage permission prompts, plus built-in pinch-zoom/drag cropper and EXIF orientation correction).
   - "Use current" wallpaper import (preserved for Android 8–12 with clear Android 13+ platform-restriction explanation).
   - Solid plain color wallpaper (Samsung SESL Color Picker).
   - Vertical linear gradient wallpaper (two-stop SESL Color Picker + shuffle).
   - External "Set wallpaper as" intent (`ACTION_ATTACH_DATA`) and Gallery Share (`ACTION_SEND`).
3. **Automatic Switching Triggers**:
   - **Device Theme mode**: Event-driven system-bound `WallpaperService` (`DualWallpaperService`) for Home Screen + automatic independent `WallpaperManager.FLAG_LOCK` synchronization for Lock Screen — **zero persistent Foreground Service, zero Active Apps entry**.
   - **Scheduled Time mode**: Exact/Doze-resilient `AlarmManager` (`TimeTrigger`) with reboot, timezone, and clock-change recovery, working both with static wallpapers and with `DualWallpaperService`.
4. **User Data Preservation**:
   - All existing `SharedPreferences` keys (`service_enabled`, `service_mode`, `schedule_start`, `schedule_end`) and internal wallpaper file paths (`/wallpaper_{home|lock}_{light|dark}`) are preserved identically so existing users upgrading from `v2.0.2` keep all four wallpapers and settings without reconfiguration.

## 3. High-Level Architecture Modernization Summary

| Area | Upstream v2.0.2 | DualWallpaper Reborn |
|---|---|---|
| **Theme monitoring** | Persistent Foreground Service (`ThemeTrigger`) in separate `:ws` process | System-bound `DualWallpaperService` (`WallpaperService`) in main process + `FLAG_LOCK` sync |
| **Samsung Active Apps** | Permanently listed with "Stop" button & notification | Eliminated — no `startForeground()`, no `FOREGROUND_SERVICE` permission |
| **Time scheduling** | Inexact `setRepeating()` + off-by-one `<` boundary + main-thread `onReceive()` | Single-shot `setExactAndAllowWhileIdle()` / `setAndAllowWhileIdle()` + `goAsync()` + `[start, end)` fix + `TIME_SET`/`TIMEZONE_CHANGED` recovery |
| **Image decoding & memory** | Full-res main-thread `decodeStream()`, no EXIF, uncropped wide overhang, `0x0` preview crash | Two-pass `inSampleSize` off main thread, EXIF rotation, built-in pinch-zoom cropper, atomic temp-file writes, bitmap recycling |
| **Build system** | Broken external `../../_POEditor/dualwallpaper.gradle`, AGP 7.4.2 / Gradle 7.5 | Self-contained build, AGP 8.5.2 / Gradle 8.8, JDK 17/21 compatible, offline/independent (no Play Store SDK) |
| **Permissions** | `READ_EXTERNAL_STORAGE`, `SET_WALLPAPER`, `FOREGROUND_SERVICE`, `RECEIVE_BOOT_COMPLETED`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS` | Minimal: `SET_WALLPAPER`, `RECEIVE_BOOT_COMPLETED`, `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"` only, on-demand), optional `SCHEDULE_EXACT_ALARM` |
