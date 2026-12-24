# Remaining Issues & Known Limitations

## 1. Environment / Build Blockers (Actionable on Online Machine)

1. **Gradle APK Build & Android Lint Not Executed in Offline Sandbox**
   - **Cause**: Outbound internet access to `dl.google.com`, `repo1.maven.org`, and `plugins.gradle.org` is blocked in this remote VM, and no local Gradle cache is preinstalled.
   - **Impact**: Debug APK, unsigned Release APK, `./gradlew testDebugUnitTest`, and `./gradlew lintDebug` could not be produced inside this sandbox (only `javac` compilation against `android-34/android.jar`, XML validation, and direct JVM unit tests were executed).
   - **Action**: Run `./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleRelease` on a machine or CI runner with Maven/Google repository access.

2. **No Physical Samsung Galaxy or Emulator Verification Performed**
   - **Cause**: Zero attached ADB devices and no Android emulator images in this VM.
   - **Action**: Execute `docs/TEST_PLAN.md` Sections 2–4 on physical Samsung One UI (6/7/8) and AOSP Android 13–15 devices.

## 2. Unavoidable Android / OEM Platform Limitations

3. **Android 13+ Restriction on "Use Current Wallpaper" (Upstream #20)**
   - Android 13+ revoked `READ_EXTERNAL_STORAGE` access to `WallpaperManager.getWallpaperFile()` (now restricted to signature-only `READ_WALLPAPER_INTERNAL`). Reborn handles this gracefully with a clear user explanation on API 33+ while preserving the feature on API 26–32.

4. **Explicit User Force-Stop Stops Automation**
   - If a user explicitly presses **Force Stop** in Android App Info, Android enters the stopped state, cancels pending alarms, and stops background broadcasts until the user manually reopens the app. No non-root Android app can bypass this security boundary.

5. **Third-Party Live Wallpapers Cannot Be Managed (Upstream #16, #22, #26)**
   - Android restricts programmatically changing the active `WallpaperService` component to apps holding system-only `SET_WALLPAPER_COMPONENT`. DualWallpaper cannot automatically alternate between other apps' Live Wallpapers.

6. **Samsung One UI Color Palette Auto-Refresh Behavior (Upstream #11)**
   - `DualWallpaperService.Engine` implements `onComputeColors()` and calls `notifyColorsChanged()`, which updates stock Android Material You. Samsung One UI's proprietary Color Palette engine may still require manual confirmation in Samsung's *Wallpaper and Style* settings depending on One UI version; requires physical Samsung verification.

7. **Samsung One UI Live Wallpaper Lock Screen Split Behavior**
   - Standard AOSP Android 7–15 splits Lock Screen independently when `WallpaperManager.setStream(..., FLAG_LOCK)` is called while a `WallpaperService` is active on Home Screen. Must be verified on physical Samsung One UI 6/7/8 when user selects either "Home screen" or "Home and Lock screens" in the Live Wallpaper confirmation prompt.

## 3. Deferred Optional Enhancements (P4)

- **Separate wallpaper profiles per physical foldable display (Cover vs Main)** (Upstream #23): Multi-display surface rendering is enabled (`android:supportsMultipleDisplays="true"`), while distinct per-screen profile slots remain deferred.
- **Location-based Sunrise/Sunset or Multi-Slot / Weekday Schedules** (Upstream #13, #24, #25): Deferred to avoid adding location/network permissions and breaking simple Light/Dark preference schema.
- **17 Non-English Locale Translations for Newly Added Strings**: All existing translations in `values-*/strings.xml` are preserved intact; newly added Reborn strings (cropper UI, Live Wallpaper activation banner, Android 13 guidance) currently fall back to English in `values/strings.xml` until translated.
- **Release APK Production Signing**: No production signing keystore is stored in the repository; release builds remain unsigned (`app-release-unsigned.apk`) until signed locally.
