# Dependency Audit

## 1. Existing Dependencies in Upstream `v2.0.2`

| Dependency | Version | Purpose | Maintenance Status | Action in Reborn | Rationale |
|---|---|---|---|---|---|
| `com.android.application` (AGP) | `7.4.2` | Android build plugin | End-of-life; incompatible with JDK 21 | **Upgrade to `8.5.2`** | Stable AGP 8.x supporting Gradle 8.8, JDK 17–21, compileSdk 34/35, and Java 8/11 cleanly. |
| `com.github.hyperdevs-team:poeditor-android-gradle-plugin` | `3.3.1` | External POEditor translation sync | Unmaintained for project (POEditor project deleted — Issue #27) | **Remove** | Referenced nonexistent `../../_POEditor/dualwallpaper.gradle`, breaking every clone/build. |
| `io.github.oneuiproject:design` | `1.2.5` | Samsung One UI layouts (`ToolbarLayout`, `AppInfoLayout`, `MarginsTabLayout`, `StartEndTimePickerDialog`, `SwitchBarPreference`) | Latest release in `OneUIProject/oneui-design` `manifest.gradle` is `1.2.6` (2023-06) | **Bump to `1.2.6`** | Drop-in patch release on Maven Central preserving full API compatibility with Java & SESL 1.4/1.5. |
| `io.github.oneuiproject.sesl:appcompat` | `1.4.0` | Samsung SESL AppCompat replacement | Latest in `OneUIProject/oneui-core` (`sesl4`) | **Preserve `1.4.0`** | Required by `oneuiproject:design:1.2.6`. |
| `io.github.oneuiproject.sesl:material` | `1.5.0` | Samsung SESL Material / TabLayout | Latest in `OneUIProject/oneui-core` (`sesl4`) | **Preserve `1.5.0`** | Required for `seslSetSubTabStyle()` and One UI theming. |
| `io.github.oneuiproject.sesl:recyclerview` | `1.4.0` | Samsung SESL RecyclerView / ViewPager2 list | Latest in `OneUIProject/oneui-core` | **Preserve `1.4.0`** | Required by `ViewPager2` and `PreferenceFragmentCompat`. |
| `io.github.oneuiproject.sesl:preference` | `1.1.0` | Samsung SESL PreferenceFragmentCompat | Latest in `OneUIProject/oneui-core` | **Preserve `1.1.0`** | Required for `PreferencesFragment` & One UI preference styling. |
| `io.github.oneuiproject.sesl:picker-color` | `1.1.0` | Samsung SESL Color Picker Dialog | Latest in `OneUIProject/oneui-core` | **Preserve `1.1.0`** | Required for plain & gradient color pickers. |
| `io.github.oneuiproject.sesl:picker-basic` | `1.2.0` | Samsung SESL Time Picker | Latest in `OneUIProject/oneui-core` | **Preserve `1.2.0`** | Required by `StartEndTimePickerDialog`. |
| `com.google.android.play:app-update` | `2.1.0` | Google Play In-App Updates (`PlayUpdater`) | Proprietary GMS library | **Remove** | Always fails on independent APKs, violates offline/no-network requirement, blocks F-Droid (Issue #18), requires `ACCESS_NETWORK_STATE`. |

## 2. Test Dependencies Added

| Dependency | Version | Scope | Purpose |
|---|---|---|---|
| `junit:junit` | `4.13.2` | `testImplementation` | Standard JVM unit tests for schedule logic, crop/aspect math, EXIF matrix, state deduplication. |

## 3. Evaluated & Declined Dependencies

- **`CanHub/Android-Image-Cropper:4.7.0`**: Verified latest stable release (2025-11-28, Apache 2.0, fixes URI security issue #613/#680). Declined because it transitively depends on Kotlin stdlib, `kotlinx-coroutines`, and modern `androidx.core:core-ktx` / `androidx.appcompat`, which conflict with DualWallpaper's SESL `configurations.all` exclusions of `androidx.appcompat` and `androidx.core`. Solved cleanly with a zero-dependency native Java `CropWallpaperActivity`.
- **`androidx.exifinterface:exifinterface`**: Not needed because `minSdk` is `26`, and `android.media.ExifInterface(InputStream)` is natively available in the Android platform SDK since API 24!
- **`androidx.work:work-runtime`**: Not needed; `WorkManager` cannot provide immediate theme-change callbacks (15-min minimum periodic interval) and adds unnecessary SQLite/Room transitive dependencies (Rule 10: do not introduce unnecessary database systems).
