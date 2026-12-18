package de.dlyt.yanndroid.dualwallpaper.utils;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperService;
import de.dlyt.yanndroid.dualwallpaper.trigger.ScreenOffQueue;
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.ImageEffects;

public class WallpaperUtil {

    private static final String TAG = "WallpaperUtil";

    /**
     * Single-threaded serialized executor for all wallpaper disk I/O, bitmap pre-rendering, and
     * WallpaperManager IPC calls, preventing race conditions and main-thread blocking.
     */
    private static final ExecutorService WALLPAPER_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualWallpaper-IO");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public enum WallpaperType {
        HOME_LIGHT(true, true, 0),
        HOME_DARK(true, false, 1),
        LOCK_LIGHT(false, true, 2),
        LOCK_DARK(false, false, 3);

        public final boolean home;
        public final boolean light;
        public final String fileName;
        public final int index;

        WallpaperType(boolean home, boolean light, int index) {
            this.index = index;
            this.home = home;
            this.light = light;
            this.fileName = String.format("/wallpaper_%s_%s", home ? "home" : "lock", light ? "light" : "dark");
        }

        public WallpaperType oppositeTheme() {
            if (home) {
                return light ? HOME_DARK : HOME_LIGHT;
            } else {
                return light ? LOCK_DARK : LOCK_LIGHT;
            }
        }
    }

    public interface SaveCallback {
        void onSuccess(WallpaperType type);

        void onError(Exception e);
    }

    public interface GenerateDarkCallback {
        void onSuccess(int generatedCount);

        void onNoLightSource();

        void onError(Exception e);
    }

    private final Context mContext;
    private final WallpaperManager mWallpaperManager;

    public WallpaperUtil(Context context) {
        this.mContext = context.getApplicationContext();
        this.mWallpaperManager = WallpaperManager.getInstance(this.mContext);
    }

    /**
     * Pure JVM-testable helper determining whether a Home or Lock screen slot may be modified.
     */
    public static boolean shouldApplySlot(boolean isHome, boolean applyHomeEnabled, boolean applyLockEnabled) {
        return isHome ? applyHomeEnabled : applyLockEnabled;
    }

    /**
     * Pure JVM-testable helper determining whether a trigger should defer until ACTION_SCREEN_OFF.
     */
    public static boolean shouldDeferForScreenOff(boolean waitForScreenOff, boolean isInteractive, boolean forceImmediate) {
        return waitForScreenOff && isInteractive && !forceImmediate;
    }

    /**
     * Pure JVM-testable helper determining whether automatic switching should be skipped while paused.
     */
    public static boolean shouldSkipBecausePaused(boolean automationPaused, boolean forceManual) {
        return automationPaused && !forceManual;
    }

    /**
     * Pure JVM-testable helper determining whether Home screen updates should be rendered through
     * DualWallpaperService (only when DualWallpaperService is active, Device Theme trigger is selected,
     * AND Static-Only mode is disabled), versus applied statically via WallpaperManager.setStream(..., FLAG_SYSTEM).
     */
    public static boolean shouldUseLiveServiceForHome(boolean liveWallpaperActive, boolean isThemeMode) {
        return shouldUseLiveServiceForHome(liveWallpaperActive, isThemeMode, false);
    }

    public static boolean shouldUseLiveServiceForHome(boolean liveWallpaperActive,
                                                      boolean isThemeMode,
                                                      boolean staticOnlyMode) {
        return liveWallpaperActive && isThemeMode && !staticOnlyMode;
    }

    /**
     * Pure JVM-testable helper determining whether DualWallpaperService needs a refresh for Home.
     * Prevents redundant redraws and Diagnostics timestamp overwrites on startup when Home already
     * displays the exact target mode and wallpaper file stamp.
     */
    public static boolean shouldRefreshLiveHome(boolean force,
                                                boolean pendingApply,
                                                boolean homeAlreadyApplied,
                                                int lastAppliedNightMode,
                                                boolean targetDarkMode) {
        if (force || pendingApply) {
            return true;
        }
        if (lastAppliedNightMode < 0 || (lastAppliedNightMode == 1) != targetDarkMode) {
            return true;
        }
        return !homeAlreadyApplied;
    }

    /**
     * Pure JVM-testable helper determining whether an automatic apply call is a pure no-op
     * (neither Home nor Lock needs an update), preventing bogus Wait-for-Screen-Off queuing
     * and Diagnostics overwrites when merely opening MainActivity.
     */
    public static boolean shouldSkipNoOpAutoApply(boolean force,
                                                  boolean forceManual,
                                                  boolean pendingApply,
                                                  boolean homeNeedsApply,
                                                  boolean lockNeedsApply) {
        return !force && !forceManual && !pendingApply && !homeNeedsApply && !lockNeedsApply;
    }

    public static final String[] ALL_BACKUP_WALLPAPER_FILENAMES = new String[]{
            "wallpaper_home_light",
            "wallpaper_home_dark",
            "wallpaper_lock_light",
            "wallpaper_lock_dark",
            "wallpaper_home_light_cover",
            "wallpaper_home_dark_cover",
            "wallpaper_lock_light_cover",
            "wallpaper_lock_dark_cover"
    };

    public String getWallpaperTypePath(WallpaperType type) {
        return getWallpaperTypePath(type, false);
    }

    public String getWallpaperTypePath(WallpaperType type, boolean coverDisplay) {
        return mContext.getFilesDir().getPath() + type.fileName + (coverDisplay ? "_cover" : "");
    }

    public File getWallpaperFile(WallpaperType type) {
        return getWallpaperFile(type, false);
    }

    public File getWallpaperFile(WallpaperType type, boolean coverDisplay) {
        return new File(getWallpaperTypePath(type, coverDisplay));
    }

    public boolean hasWallpaper(WallpaperType type) {
        File file = getWallpaperFile(type, false);
        return file.exists() && file.isFile() && file.length() > 0;
    }

    public void loadWallpapers(boolean darkMode) {
        applyWallpapersAsync(darkMode, false, "auto", false, null);
    }

    public void applyWallpapersAsync(boolean darkMode, boolean force, Runnable onComplete) {
        applyWallpapersAsync(darkMode, force, "auto", false, onComplete);
    }

    /**
     * Applies the appropriate Home and Lock wallpapers asynchronously on the serialized I/O thread,
     * respecting independent Home/Lock switches, automation pause, Static-Only mode, and Wait-for-Screen-Off deferral.
     */
    public void applyWallpapersAsync(boolean darkMode, boolean force, String source,
                                     boolean forceManual, Runnable onComplete) {
        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                Preferences prefs = new Preferences(mContext);
                if (shouldSkipBecausePaused(prefs.isAutomationPaused(), forceManual)) {
                    prefs.recordApplyEvent(source, Preferences.STATUS_PAUSED, "");
                    return;
                }

                boolean homeEnabled = prefs.isApplyHomeEnabled();
                boolean lockEnabled = prefs.isApplyLockEnabled();
                boolean pendingApply = prefs.isPendingApply();
                int lastAppliedNightMode = prefs.getLastAppliedNightMode();

                if (!homeEnabled && !lockEnabled) {
                    if (force || forceManual || lastAppliedNightMode < 0
                            || (lastAppliedNightMode == 1) != darkMode) {
                        prefs.recordApplyEvent(source, Preferences.STATUS_SKIPPED, "screens_disabled");
                    }
                    return;
                }

                boolean useLiveHome = shouldUseLiveServiceForHome(
                        ThemeTrigger.isWallpaperServiceActive(mContext),
                        prefs.changeWithTheme(),
                        prefs.isStaticOnlyMode());

                WallpaperType homeType = darkMode ? WallpaperType.HOME_DARK : WallpaperType.HOME_LIGHT;
                WallpaperType lockType = darkMode ? WallpaperType.LOCK_DARK : WallpaperType.LOCK_LIGHT;
                File homeFile = getWallpaperFile(homeType);
                File lockFile = getWallpaperFile(lockType);
                boolean homeFileReady = homeFile.exists() && homeFile.isFile() && homeFile.length() > 0;
                boolean lockFileReady = lockFile.exists() && lockFile.isFile() && lockFile.length() > 0;
                long homeStamp = homeFileReady ? homeFile.lastModified() : 0L;
                long lockStamp = lockFileReady ? lockFile.lastModified() : 0L;

                boolean homeNeedsApply = false;
                if (shouldApplySlot(true, homeEnabled, lockEnabled)) {
                    if (useLiveHome) {
                        homeNeedsApply = shouldRefreshLiveHome(
                                force,
                                pendingApply,
                                prefs.isAlreadyApplied(homeType, darkMode, homeStamp),
                                lastAppliedNightMode,
                                darkMode);
                    } else if (homeFileReady) {
                        homeNeedsApply = force || pendingApply
                                || !prefs.isAlreadyApplied(homeType, darkMode, homeStamp);
                    }
                }

                boolean lockNeedsApply = false;
                if (shouldApplySlot(false, homeEnabled, lockEnabled) && lockFileReady) {
                    lockNeedsApply = force || pendingApply
                            || !prefs.isAlreadyApplied(lockType, darkMode, lockStamp);
                }

                if (shouldSkipNoOpAutoApply(force, forceManual, pendingApply, homeNeedsApply, lockNeedsApply)) {
                    return;
                }

                if (shouldDeferForScreenOff(prefs.isWaitForScreenOff(),
                        DeviceUtil.isDeviceInteractive(mContext), forceManual)) {
                    ScreenOffQueue.enqueue(mContext, darkMode, source);
                    return;
                }

                ScreenOffQueue.cancel(mContext);

                boolean anyApplied = false;
                String lastError = null;

                if (useLiveHome) {
                    if (homeNeedsApply) {
                        boolean refreshed = DualWallpaperService.requestRefresh(mContext);
                        if (refreshed) {
                            prefs.markApplied(homeType, darkMode, homeStamp);
                            anyApplied = true;
                        } else {
                            // No active Engine received the signal; apply static Home wallpaper so it is never stale.
                            ApplyResult homeRes = applyStaticWallpaperIfNeeded(homeType, darkMode, force);
                            if (homeRes.applied) anyApplied = true;
                            if (homeRes.error != null) lastError = homeRes.error;
                        }
                    }
                    if (lockNeedsApply) {
                        ApplyResult lockRes = applyStaticWallpaperIfNeeded(lockType, darkMode, force);
                        if (lockRes.applied) anyApplied = true;
                        if (lockRes.error != null) lastError = lockRes.error;
                    }
                } else {
                    if (homeNeedsApply) {
                        ApplyResult homeRes = applyStaticWallpaperIfNeeded(homeType, darkMode, force);
                        if (homeRes.applied) anyApplied = true;
                        if (homeRes.error != null) lastError = homeRes.error;
                    }
                    if (lockNeedsApply) {
                        ApplyResult lockRes = applyStaticWallpaperIfNeeded(lockType, darkMode, force);
                        if (lockRes.applied) anyApplied = true;
                        if (lockRes.error != null) lastError = lockRes.error;
                    }
                }

                if (lastError != null && !anyApplied) {
                    prefs.recordApplyEvent(source, Preferences.STATUS_ERROR, lastError);
                } else if (anyApplied) {
                    prefs.setLastAppliedNightMode(darkMode);
                    prefs.recordApplyEvent(source, Preferences.STATUS_SUCCESS, darkMode ? "dark" : "light");
                }
            } finally {
                if (onComplete != null) {
                    onComplete.run();
                }
            }
        });
    }

    public void applyLockWallpaperAsync(boolean darkMode, boolean force, Runnable onComplete) {
        applyLockWallpaperAsync(darkMode, force, "theme", false, onComplete);
    }

    /**
     * Updates ONLY the Lock Screen wallpaper asynchronously (used by DualWallpaperService when
     * the Home Screen is rendered directly on the Engine surface), strictly respecting apply_lock_enabled.
     */
    public void applyLockWallpaperAsync(boolean darkMode, boolean force, String source,
                                        boolean forceManual, Runnable onComplete) {
        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                Preferences prefs = new Preferences(mContext);
                if (shouldSkipBecausePaused(prefs.isAutomationPaused(), forceManual)) {
                    prefs.recordApplyEvent(source, Preferences.STATUS_PAUSED, "");
                    return;
                }
                if (!shouldApplySlot(false, prefs.isApplyHomeEnabled(), prefs.isApplyLockEnabled())) {
                    return;
                }
                WallpaperType lockType = darkMode ? WallpaperType.LOCK_DARK : WallpaperType.LOCK_LIGHT;
                ApplyResult res = applyStaticWallpaperIfNeeded(lockType, darkMode, force);
                if (res.error != null) {
                    prefs.recordApplyEvent(source, Preferences.STATUS_ERROR, res.error);
                } else if (res.applied) {
                    prefs.recordApplyEvent(source, Preferences.STATUS_SUCCESS, darkMode ? "dark" : "light");
                }
            } finally {
                if (onComplete != null) {
                    onComplete.run();
                }
            }
        });
    }

    private static class ApplyResult {
        final boolean applied;
        final String error;

        ApplyResult(boolean applied, String error) {
            this.applied = applied;
            this.error = error;
        }
    }

    private ApplyResult applyStaticWallpaperIfNeeded(WallpaperType type, boolean darkMode, boolean force) {
        File file = getWallpaperFile(type);
        if (!file.exists() || !file.isFile() || file.length() <= 0) {
            return new ApplyResult(false, null);
        }

        Preferences preferences = new Preferences(mContext);
        if (!shouldApplySlot(type.home, preferences.isApplyHomeEnabled(), preferences.isApplyLockEnabled())) {
            return new ApplyResult(false, null);
        }

        long stamp = file.lastModified();
        if (!force && !preferences.isPendingApply() && preferences.isAlreadyApplied(type, darkMode, stamp)) {
            return new ApplyResult(false, null);
        }

        // Always apply FLAG_SYSTEM and FLAG_LOCK in separate WallpaperManager calls for OEM ROM reliability.
        int which = type.home ? WallpaperManager.FLAG_SYSTEM : WallpaperManager.FLAG_LOCK;
        boolean applied = false;
        String errorMessage = null;
        try (InputStream inputStream = new FileInputStream(file)) {
            mWallpaperManager.setStream(inputStream, null, true, which);
            applied = true;
        } catch (IOException | RuntimeException streamError) {
            Log.w(TAG, "setStream failed for " + type + ", falling back to setBitmap", streamError);
            Bitmap fallbackBitmap = null;
            try {
                Point portraitSize = DeviceUtil.getPortraitDisplaySize(mContext);
                fallbackBitmap = BitmapUtil.decodeSampledBitmapFromFile(
                        file.getPath(), portraitSize.x, portraitSize.y);
                if (fallbackBitmap != null) {
                    mWallpaperManager.setBitmap(fallbackBitmap, null, true, which);
                    applied = true;
                } else {
                    errorMessage = "decode_failed";
                }
            } catch (IOException | RuntimeException bitmapError) {
                Log.e(TAG, "Fallback setBitmap also failed for " + type, bitmapError);
                errorMessage = bitmapError.getClass().getSimpleName();
            } finally {
                if (fallbackBitmap != null && !fallbackBitmap.isRecycled()) {
                    fallbackBitmap.recycle();
                }
            }
        }

        if (applied) {
            preferences.markApplied(type, darkMode, stamp);
            return new ApplyResult(true, null);
        } else {
            // Keep state un-committed so ACTION_USER_UNLOCKED or the next trigger retries safely.
            preferences.setPendingApply(true);
            return new ApplyResult(false, errorMessage != null ? errorMessage : "apply_failed");
        }
    }

    @SuppressWarnings("deprecation")
    public static Uri getUriExtra(Intent intent, String key) {
        if (intent == null) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return intent.getParcelableExtra(key, Uri.class);
        }
        return intent.getParcelableExtra(key);
    }

    public void saveFromUri(Uri uri, WallpaperType type, RectF normalizedCrop, SaveCallback callback) {
        saveFromUri(uri, type, normalizedCrop, ImageEffects.identity(), false, callback);
    }

    public void saveFromUri(Uri uri, WallpaperType type, RectF normalizedCrop,
                            ImageEffects effects, SaveCallback callback) {
        saveFromUri(uri, type, normalizedCrop, effects, false, callback);
    }

    public void saveFromUri(Uri uri, WallpaperType type, RectF normalizedCrop,
                            ImageEffects effects, boolean coverDisplay, SaveCallback callback) {
        if (uri == null) {
            postError(callback, new FileNotFoundException("Null image URI"));
            return;
        }

        final ImageEffects fx = effects != null ? effects : ImageEffects.identity();
        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                Preferences prefs = new Preferences(mContext);
                DeviceUtil.DisplayProfile profile = coverDisplay
                        ? DeviceUtil.DisplayProfile.COVER
                        : (prefs.isFoldableSeparateDisplays() && DeviceUtil.isFoldableDevice(mContext)
                                ? DeviceUtil.DisplayProfile.MAIN
                                : DeviceUtil.DisplayProfile.DEFAULT);
                Point targetSize = DeviceUtil.getTargetDisplaySize(mContext, profile);
                int decodeMaxW = targetSize.x;
                int decodeMaxH = targetSize.y;
                if (fx.scaleMode == BitmapUtil.ScaleMode.FILL && normalizedCrop != null) {
                    float cropW = Math.max(0.25f, normalizedCrop.width());
                    float cropH = Math.max(0.25f, normalizedCrop.height());
                    decodeMaxW = Math.min(targetSize.x * 3, Math.round(targetSize.x / cropW));
                    decodeMaxH = Math.min(targetSize.y * 3, Math.round(targetSize.y / cropH));
                }

                Bitmap oriented = BitmapUtil.decodeSampledOrientedFromUri(mContext, uri, decodeMaxW, decodeMaxH);
                Bitmap finalBitmap = BitmapUtil.renderWallpaper(
                        oriented, normalizedCrop, targetSize.x, targetSize.y, fx, true);
                try {
                    writeBitmapAtomically(finalBitmap, type, false, coverDisplay);
                } finally {
                    if (finalBitmap != null && !finalBitmap.isRecycled()) {
                        finalBitmap.recycle();
                    }
                }
                onFileChangedInternal(type);
                postSuccess(callback, type);
            } catch (Exception e) {
                Log.e(TAG, "Failed to save wallpaper from URI for " + type, e);
                postError(callback, e);
            }
        });
    }

    /**
     * Pre-renders and saves a wallpaper starting from an existing local wallpaper file
     * (used by "Copy from Light/Dark" single-photo dimming/effects workflow).
     */
    public void saveFromFile(String sourcePath, WallpaperType type, RectF normalizedCrop,
                             ImageEffects effects, SaveCallback callback) {
        saveFromFile(sourcePath, type, normalizedCrop, effects, false, callback);
    }

    public void saveFromFile(String sourcePath, WallpaperType type, RectF normalizedCrop,
                             ImageEffects effects, boolean coverDisplay, SaveCallback callback) {
        if (sourcePath == null || sourcePath.isEmpty()) {
            postError(callback, new FileNotFoundException("Empty source file path"));
            return;
        }

        final ImageEffects fx = effects != null ? effects : ImageEffects.identity();
        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                Preferences prefs = new Preferences(mContext);
                DeviceUtil.DisplayProfile profile = coverDisplay
                        ? DeviceUtil.DisplayProfile.COVER
                        : (prefs.isFoldableSeparateDisplays() && DeviceUtil.isFoldableDevice(mContext)
                                ? DeviceUtil.DisplayProfile.MAIN
                                : DeviceUtil.DisplayProfile.DEFAULT);
                Point targetSize = DeviceUtil.getTargetDisplaySize(mContext, profile);
                Bitmap source = BitmapUtil.decodeSampledFilePreservingAspect(
                        sourcePath, targetSize.x * 2, targetSize.y * 2);
                if (source == null) {
                    throw new IOException("Unable to decode source wallpaper file");
                }
                Bitmap finalBitmap = BitmapUtil.renderWallpaper(
                        source, normalizedCrop, targetSize.x, targetSize.y, fx, true);
                try {
                    writeBitmapAtomically(finalBitmap, type, false, coverDisplay);
                } finally {
                    if (finalBitmap != null && !finalBitmap.isRecycled()) {
                        finalBitmap.recycle();
                    }
                }
                onFileChangedInternal(type);
                postSuccess(callback, type);
            } catch (Exception e) {
                Log.e(TAG, "Failed to save wallpaper from file for " + type, e);
                postError(callback, e);
            }
        });
    }

    public void savePlainColor(int color, WallpaperType type, SaveCallback callback) {
        WALLPAPER_EXECUTOR.execute(() -> {
            Bitmap bitmap = null;
            try {
                Point size = DeviceUtil.getPortraitDisplaySize(mContext);
                bitmap = BitmapUtil.plainColor(size, color);
                writeBitmapAtomically(bitmap, type, true, false);
                onFileChangedInternal(type);
                postSuccess(callback, type);
            } catch (Exception e) {
                Log.e(TAG, "Failed to save plain color wallpaper for " + type, e);
                postError(callback, e);
            } finally {
                if (bitmap != null && !bitmap.isRecycled()) {
                    bitmap.recycle();
                }
            }
        });
    }

    public void saveGradientColor(int startColor, int endColor, WallpaperType type, SaveCallback callback) {
        WALLPAPER_EXECUTOR.execute(() -> {
            Bitmap bitmap = null;
            try {
                Point size = DeviceUtil.getPortraitDisplaySize(mContext);
                bitmap = BitmapUtil.gradientColor(size, startColor, endColor);
                writeBitmapAtomically(bitmap, type, true, false);
                onFileChangedInternal(type);
                postSuccess(callback, type);
            } catch (Exception e) {
                Log.e(TAG, "Failed to save gradient wallpaper for " + type, e);
                postError(callback, e);
            } finally {
                if (bitmap != null && !bitmap.isRecycled()) {
                    bitmap.recycle();
                }
            }
        });
    }

    public void deleteWallpaper(WallpaperType type, Runnable onDeleted) {
        WALLPAPER_EXECUTOR.execute(() -> {
            File file = getWallpaperFile(type, false);
            File coverFile = getWallpaperFile(type, true);
            boolean deleted = !file.exists() || file.delete();
            if (coverFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                coverFile.delete();
            }
            if (deleted) {
                new Preferences(mContext).clearAppliedState(type.home);
                if (type.home && ThemeTrigger.isWallpaperServiceActive(mContext)) {
                    DualWallpaperService.requestRefresh(mContext);
                }
            }
            if (onDeleted != null) {
                MAIN_HANDLER.post(onDeleted);
            }
        });
    }

    private void writeBitmapAtomically(Bitmap bitmap, WallpaperType type, boolean png, boolean coverDisplay) throws IOException {
        if (bitmap == null || bitmap.isRecycled()) {
            throw new IOException("Invalid bitmap to save");
        }
        File targetFile = getWallpaperFile(type, coverDisplay);
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        File tempFile = new File(targetFile.getPath() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(tempFile)) {
            Bitmap.CompressFormat format = png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG;
            int quality = png ? 100 : 95;
            if (!bitmap.compress(format, quality, output)) {
                throw new IOException("Bitmap compression returned false");
            }
            output.flush();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            throw e;
        }

        if (!tempFile.renameTo(targetFile)) {
            if (targetFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                targetFile.delete();
            }
            if (!tempFile.renameTo(targetFile)) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
                throw new IOException("Failed to atomically replace wallpaper file");
            }
        }
    }

    /**
     * One-tap batch generator creating pre-rendered Dark wallpaper(s) from the saved Light
     * wallpaper(s) on the background executor with atomic temp-file swap.
     */
    public void generateDarkFromLightAsync(boolean includeHome, boolean includeLock,
                                           ImageEffects effects, GenerateDarkCallback callback) {
        final ImageEffects fx = effects != null ? effects : BitmapUtil.EffectPreset.GENTLE_DIM.toImageEffects();
        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                int generated = 0;
                if (includeHome && generateSingleDarkSlot(WallpaperType.HOME_LIGHT, WallpaperType.HOME_DARK, fx)) {
                    generated++;
                }
                if (includeLock && generateSingleDarkSlot(WallpaperType.LOCK_LIGHT, WallpaperType.LOCK_DARK, fx)) {
                    generated++;
                }

                if (generated == 0) {
                    if (callback != null) {
                        MAIN_HANDLER.post(callback::onNoLightSource);
                    }
                    return;
                }

                // Immediately apply if Dark mode is currently active (manual path, bypasses wait_for_screen_off).
                if (includeHome) {
                    onFileChangedInternal(WallpaperType.HOME_DARK);
                }
                if (includeLock) {
                    onFileChangedInternal(WallpaperType.LOCK_DARK);
                }

                final int count = generated;
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onSuccess(count));
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to generate Dark wallpapers from Light set", e);
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onError(e));
                }
            }
        });
    }

    private boolean generateSingleDarkSlot(WallpaperType lightSource, WallpaperType darkTarget,
                                           ImageEffects fx) throws IOException {
        File sourceFile = getWallpaperFile(lightSource, false);
        if (!sourceFile.exists() || !sourceFile.isFile() || sourceFile.length() <= 0) {
            return false;
        }
        renderAndSwapFile(sourceFile, darkTarget, false, fx);

        // Also transform the foldable Cover display variant if one exists for the Light source.
        File coverSource = getWallpaperFile(lightSource, true);
        if (coverSource.exists() && coverSource.isFile() && coverSource.length() > 0) {
            renderAndSwapFile(coverSource, darkTarget, true, fx);
        }
        return true;
    }

    private void renderAndSwapFile(File sourceFile, WallpaperType targetType,
                                   boolean coverDisplay, ImageEffects fx) throws IOException {
        Preferences prefs = new Preferences(mContext);
        DeviceUtil.DisplayProfile profile = coverDisplay
                ? DeviceUtil.DisplayProfile.COVER
                : (prefs.isFoldableSeparateDisplays() && DeviceUtil.isFoldableDevice(mContext)
                        ? DeviceUtil.DisplayProfile.MAIN
                        : DeviceUtil.DisplayProfile.DEFAULT);
        Point targetSize = DeviceUtil.getTargetDisplaySize(mContext, profile);
        Bitmap source = BitmapUtil.decodeSampledFilePreservingAspect(
                sourceFile.getPath(), targetSize.x * 2, targetSize.y * 2);
        if (source == null) {
            throw new IOException("Unable to decode Light source wallpaper: " + sourceFile.getName());
        }
        Bitmap rendered = BitmapUtil.renderWallpaper(
                source, null, targetSize.x, targetSize.y, fx, true);
        try {
            writeBitmapAtomically(rendered, targetType, false, coverDisplay);
        } finally {
            if (rendered != null && !rendered.isRecycled()) {
                rendered.recycle();
            }
        }
    }

    private void onFileChangedInternal(WallpaperType type) {
        Preferences preferences = new Preferences(mContext);
        preferences.clearAppliedState(type.home);
        if (!preferences.isEnabled() || preferences.isAutomationPaused()) {
            return;
        }
        if (!shouldApplySlot(type.home, preferences.isApplyHomeEnabled(), preferences.isApplyLockEnabled())) {
            return;
        }

        // Manual wallpaper edit/save always bypasses Wait-for-Screen-Off and cancels any pending queue.
        ScreenOffQueue.cancel(mContext);

        boolean isNowDark = preferences.getEffectiveNightMode(mContext);
        if (type.light != isNowDark) {
            boolean useLiveHome = type.home && shouldUseLiveServiceForHome(
                    ThemeTrigger.isWallpaperServiceActive(mContext),
                    preferences.changeWithTheme(),
                    preferences.isStaticOnlyMode());
            if (useLiveHome && DualWallpaperService.requestRefresh(mContext)) {
                File savedFile = getWallpaperFile(type);
                long stamp = (savedFile.exists() && savedFile.isFile()) ? savedFile.lastModified() : 0L;
                preferences.markApplied(type, isNowDark, stamp);
                preferences.setLastAppliedNightMode(isNowDark);
                preferences.recordApplyEvent("wallpaper_edit", Preferences.STATUS_SUCCESS, isNowDark ? "dark" : "light");
            } else {
                ApplyResult res = applyStaticWallpaperIfNeeded(type, isNowDark, true);
                if (res.applied) {
                    preferences.setLastAppliedNightMode(isNowDark);
                    preferences.recordApplyEvent("wallpaper_edit", Preferences.STATUS_SUCCESS, isNowDark ? "dark" : "light");
                }
            }
        }
    }

    private void postSuccess(SaveCallback callback, WallpaperType type) {
        if (callback != null) {
            MAIN_HANDLER.post(() -> callback.onSuccess(type));
        }
    }

    private void postError(SaveCallback callback, Exception e) {
        if (callback != null) {
            MAIN_HANDLER.post(() -> callback.onError(e));
        }
    }
}
