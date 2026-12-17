# <img align="left" loading="lazy" src="readme-res/icon_day.png" height="48"/><img align="left" loading="lazy" src="readme-res/icon_night.png" height="48"/> DualWallpaper Rebuild

A lightweight, modernized continuation of [Yanndroid/DualWallpaper](https://github.com/Yanndroid/DualWallpaper) built in pure **Java + XML** with authentic **Samsung One UI (SESL)** styling. Automatically switch separate **Light** and **Dark** static wallpapers for your **Home Screen** and **Lock Screen** — with near-zero background battery usage, no persistent foreground service, no ads, no root, and zero storage permissions.

> **Credits & License:** Rebuilt and maintained by **FadeX**, forked from [Yanndroid/DualWallpaper](https://github.com/Yanndroid/DualWallpaper) under the original [MIT License](LICENSE).

---

## Highlights (`v0.3.0`)

- **Android 13–16 & Samsung One UI 7–8+ Ready:** Compiled and targeted against SDK 35 with full edge-to-edge inset handling, themed **Monochrome Adaptive Icon** (square & round), safe `RECEIVER_NOT_EXPORTED` registration, and Play Protect–clean minimal permissions (`INTERNET`, `SET_WALLPAPER`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM` — zero storage, location, or package-install permissions).
- **Zero Persistent Foreground Service & Optional Static-Only Mode:** Uses a strictly event-driven, 0-FPS system-bound `WallpaperService` (`DualWallpaperService`) for instant Device Theme & Battery Saver switching without appearing in Samsung's *Active Apps* task manager (with live **Material You / Color Palette** extraction). Includes an optional **Static Wallpapers Only** mode for users who prefer standard static Home wallpapers without the `Live` badge in *Wallpaper & Style*.
- **4 Independent Wallpaper Profiles:** Separate **Light Home**, **Dark Home**, **Light Lock**, and **Dark Lock** profiles supporting Images (JPG, PNG, WebP, HEIC, AVIF with automatic EXIF orientation), Solid Colors, and Gradients, plus independent **Apply to Home** and **Apply to Lock** switches.
- **Built-in Crop, 1-Tap Effect Presets & Dark-from-Light Generator:**
  - Scale modes: **Fill** (pinch/pan), **Fit** (Blur / Black / White background), and **Stretch**, plus **Lock Clock** & **Home Icon Grid** alignment overlays.
  - **1-Tap Effect Presets** (**Original**, **Gentle Dim 30%**, **Deep Night 55%**, **Lock Blur**) alongside live **Dimming**, pure-Java **StackBlur** (no RenderScript), **Contrast**, **Vignette**, and **Grayscale** — pre-rendered once on a background thread at save time.
  - **1-Tap "Create Dark set from Light set":** Batch-generate dimmed/blurred Dark wallpapers for Home, Lock, or Both directly from your Light set.
- **Flexible, Zero-GPS Triggers:**
  - **Device Theme** (with Material You loop protection & debounce), **Fixed Schedule**, or offline **Sunrise / Sunset** (pure astronomical NOAA math with 14 quick-select cities, manual Lat/Lon, ±60 min offsets, DST handling, and polar safety — zero GPS/network).
  - **Battery Saver Dark Mode:** Automatically switches to Dark wallpapers while Android Power Saving is active.
  - **Wait for Screen Off:** Defers automatic wallpaper transitions until `ACTION_SCREEN_OFF` (+600 ms settle check) while keeping manual actions instant, preventing stutter during games or video playback.
  - **Quick Settings Tile:** One-tap On/Off control synced directly with the main switch bar.
- **Samsung Modes & Routines Integration:** 4 static Android App Shortcuts (**Light / Dark**, **On / Off**, **Light Set**, **Dark Set**) with distinct icons available directly inside **Samsung Modes & Routines** and launcher long-press menus.
- **Android Photo Picker & Share Sheet:** Zero storage permissions; share any image directly from Gallery or Browser into any of the 4 slots.
- **Zero-Permission Backup & Restore (SAF):** Export/import all preferences (including Sun schedule, Power Save, and Static-Only settings) and saved wallpapers as a `.zip` archive via Android's Storage Access Framework with strict Zip Slip protection and manifest validation.
- **Foldable Optimization (Z Fold / Z Flip):** Smooth aspect-ratio re-framing when folding/unfolding and optional separate **Cover / Main** display crops (shown only on foldable hardware).
- **Background Diagnostics, One UI Dimming Tip & GitHub Releases Updater:** Inspect battery optimization status, exact alarm permission, and last apply history; One UI double-dimming tip; lightweight GitHub Releases update notifications (with optional pre-releases) handed off cleanly to your browser.

---

## Installation

1. Open the [**Releases**](https://github.com/toilabaothien19-web/DualWallpaper-Rebuild/releases) page of this repository.
2. Download the latest `.apk` file directly from the release assets (no `.zip` unpacking needed).
3. Install the APK on your Android 8.0+ / Samsung Galaxy device.
4. Select your Light and Dark wallpapers, enable the top switch, and (if using **Device Theme** mode) tap the prompt to activate **DualWallpaper** as your static wallpaper service.

---

## Quick Guide: Samsung Modes & Routines

Connect DualWallpaper to any Samsung Mode or Routine (e.g., Sleep, Work, Battery Saver, or sunset/location triggers):

1. Open **Settings → Modes and Routines → Routines** and tap **+** to create a routine.
2. Set your **If** condition (time, location, charging, app opened, etc.).
3. Under **Then**, tap **Apps → Open an app or do an app action → DualWallpaper**, and pick one of the 4 instant actions:
   - *Light / Dark* (flip between Light and Dark sets)
   - *On / Off* (toggle automatic switching)
   - *Light set* (apply Light wallpapers)
   - *Dark set* (apply Dark wallpapers)

---

## Credits & Maintainer

- **Maintainer (Rebuild):** **FadeX**
- **Original Author:** [Yanndroid](https://github.com/Yanndroid/DualWallpaper) (MIT License)

---

## Building from Source & CI Signing

### Requirements
- **JDK 17**
- **Android SDK 35** (`compileSdk 35`, `minSdk 26`)

### Local Build
```bash
./gradlew clean testDebugUnitTest lintDebug assembleDebug
```
- Debug builds are signed deterministically with [`app/ci-debug.keystore`](app/ci-debug.keystore) so successive test builds can be installed over each other without uninstalling.

### Configuring Release Signing in GitHub Actions
To produce permanently signed Release APKs via `.github/workflows/release.yml`, add these **4 repository secrets** under **Settings → Secrets and variables → Actions**:

| Secret Name | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded release `.jks` / `.keystore` file (`base64 -w 0 release.keystore`) |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Signing key password |

Push a tag matching `v*` (e.g. `v0.3.0` or `v0.3.0-beta.1`) or trigger **Release DualWallpaper Rebuild APK** manually from the **Actions** tab to publish the `.apk` directly to GitHub Releases.

---

## Screenshots

<img loading="lazy" src="readme-res/1.png" height="320"/> <img loading="lazy" src="readme-res/2.png" height="320"/> <img loading="lazy" src="readme-res/3.png" height="320"/> <img loading="lazy" src="readme-res/4.png" height="320"/>