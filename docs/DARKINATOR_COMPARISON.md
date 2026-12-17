# Darkinator Behavioral Reference & Image Cropper Comparison

## 1. Scope & Evidence Boundaries

No Darkinator APK or source code was provided in the workspace, and no reverse engineering or decompilation was performed. All observations below are strictly limited to:
1. User-reported runtime behavior on Samsung One UI (Darkinator does not appear in Samsung Active Apps).
2. User-provided About screen attribution identifying `https://github.com/ArthurHub/Android-Image-Cropper`.
3. Publicly published store description by Darkinator's developer (`com.tfuerholzer.darkmodewallpaper`, AppBrain/APKPure): *"The App works by using a customizable a Live-Wallpaper. It also allows you to easily share your Wallpapers from other Apps (like the Gallery) with Darkinator."*

## 2. Behavioral Comparison

| Dimension | Darkinator (Public Info & User Observation) | DualWallpaper v2.0.2 (Upstream) | DualWallpaper Reborn |
|---|---|---|---|
| **Active Apps visibility (One UI)** | Not listed (observed by user) | Listed 24/7 with Stop button | Eliminated (no Foreground Service) |
| **Background mechanism** | Live Wallpaper (`WallpaperService`, per public store listing) | Persistent Foreground Service (`ThemeTrigger` in `:ws`) | System-bound `DualWallpaperService` (`WallpaperService`) + `FLAG_LOCK` sync + `TimeTrigger` |
| **Independent Home & Lock profiles** | Public listing describes 2 wallpapers (Light / Dark) | 4 independent profiles (Home/Lock × Light/Dark) | **4 independent profiles preserved** |
| **Solid Color & Gradient wallpapers** | Not verified | Supported | **Preserved & optimized** |
| **Scheduled Time switching** | User reports exist (unverified internals) | Supported (`AlarmManager`) | **Preserved & hardened** |
| **Gallery Share (`ACTION_SEND`)** | Supported (per public store listing) | `ACTION_ATTACH_DATA` only | **Both `ACTION_ATTACH_DATA` and `ACTION_SEND` supported** |
| **Image cropping** | Acknowledges `ArthurHub/Android-Image-Cropper` | Missing (Upstream Issue #8) | **Built-in pure-Java pinch-zoom & pan `CropWallpaperActivity`** |

### Unverified Comparisons
- Exact internal threading, lock-screen handling, bitmap caching, and Samsung One UI edge-case handling inside Darkinator remain unverified because its source/APK is not available.

## 3. Image Cropper Library Evaluation (`ArthurHub` vs `CanHub` vs Native Java)

| Criterion | `ArthurHub/Android-Image-Cropper` | `CanHub/Android-Image-Cropper` | Custom Native Java `CropWallpaperActivity` |
|---|---|---|---|
| **Maintenance status** | **Abandoned / Unmaintained** (archived, last release years ago) | Actively maintained (latest verified release: `4.7.0`, published 2025-11-28, includes URI path traversal security fix #680 & FileProvider fix #659) | Maintained directly inside DualWallpaper Reborn |
| **License** | Apache 2.0 | Apache 2.0 | MIT (project native) |
| **Language & Runtime** | Java (legacy AndroidX/Support) | Kotlin + `kotlinx-coroutines` + `androidx.core:core-ktx` + `androidx.activity:activity-ktx` + `androidx.appcompat` | 100% pure Java |
| **Compatibility with OneUI SESL** | Conflicts with `configurations.all` AndroidX exclusions | **High conflict risk**: depends on modern `androidx.appcompat`, `androidx.core:core-ktx`, `androidx.activity:activity-ktx`, and `kotlinx-coroutines`, whereas DualWallpaper excludes standard `androidx.appcompat` and `androidx.core` in favor of `io.github.oneuiproject.sesl:*` (based on AppCompat 1.4)! | **Zero dependency conflicts** — uses project's own OneUI `ToolbarLayout` + standard Android `Matrix` + `ScaleGestureDetector` + `GestureDetector` + `android.media.ExifInterface` |
| **APK Size Impact** | Medium | Significant (+Kotlin stdlib + coroutines + cropper resources/translations) | Negligible (~12 KB Java + 1 XML layout) |
| **UX Consistency** | Generic Material cropper | Generic Material cropper | Matches Samsung One UI & Galaxy Gallery pinch-zoom wallpaper framing (Upstream #8) |

### Decision
Do **not** introduce `ArthurHub/Android-Image-Cropper` (abandoned) or `CanHub/Android-Image-Cropper` (high SESL/AndroidX exclusion conflict risk and unnecessary Kotlin/coroutines runtime overhead for a pure-Java One UI app). Instead, implement a lightweight, zero-conflict, EXIF-aware, screen-aspect-locked pinch-zoom/drag **`CropWallpaperActivity`** in pure Java.
