package de.dlyt.yanndroid.dualwallpaper.utils;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Point;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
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
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;

public class WallpaperUtil {

    private static final String TAG = "WallpaperUtil";

    /**
     * Single-threaded serialized executor for all wallpaper disk I/O, bitmap encoding, and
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
    }

    public interface SaveCallback {
        void onSuccess(WallpaperType type);

        void onError(Exception e);
    }

    public static class Android13WallpaperAccessException extends SecurityException {
        public Android13WallpaperAccessException() {
            super("Android 13+ restricts reading the current system wallpaper.");
        }
    }

    private final Context mContext;
    private final WallpaperManager mWallpaperManager;

    public WallpaperUtil(Context context) {
        this.mContext = context.getApplicationContext();
        this.mWallpaperManager = WallpaperManager.getInstance(this.mContext);
    }

    public String getWallpaperTypePath(WallpaperType type) {
        return mContext.getFilesDir().getPath() + type.fileName;
    }

    public File getWallpaperFile(WallpaperType type) {
        return new File(getWallpaperTypePath(type));
    }

    public boolean hasWallpaper(WallpaperType type) {
        File file = getWallpaperFile(type);
        return file.exists() && file.isFile() && file.length() > 0;
    }

    public void loadWallpapers(boolean darkMode) {
        applyWallpapersAsync(darkMode, false, null);
    }

    /**
     * Applies the appropriate Home and Lock wallpapers asynchronously on the serialized I/O thread.
     * When DualWallpaperService is active as the system Live Wallpaper, Home Screen rendering is
     * delegated directly to the WallpaperService Engine while Lock Screen is independently updated
     * via WallpaperManager.FLAG_LOCK (if a Lock wallpaper is configured).
     */
    public void applyWallpapersAsync(boolean darkMode, boolean force, Runnable onComplete) {
        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                boolean liveWallpaperActive = ThemeTrigger.isWallpaperServiceActive(mContext);
                if (liveWallpaperActive) {
                    DualWallpaperService.requestRefresh(mContext);
                    WallpaperType lockType = darkMode ? WallpaperType.LOCK_DARK : WallpaperType.LOCK_LIGHT;
                    applyStaticWallpaperIfNeeded(lockType, darkMode, force);
                } else {
                    for (WallpaperType wallpaperType : WallpaperType.values()) {
                        if (wallpaperType.light != darkMode) {
                            applyStaticWallpaperIfNeeded(wallpaperType, darkMode, force);
                        }
                    }
                }
            } finally {
                if (onComplete != null) {
                    onComplete.run();
                }
            }
        });
    }

    /**
     * Updates ONLY the Lock Screen wallpaper asynchronously (used by DualWallpaperService when
     * the Home Screen is already rendered directly on the Engine surface).
     */
    public void applyLockWallpaperAsync(boolean darkMode, boolean force, Runnable onComplete) {
        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                WallpaperType lockType = darkMode ? WallpaperType.LOCK_DARK : WallpaperType.LOCK_LIGHT;
                applyStaticWallpaperIfNeeded(lockType, darkMode, force);
            } finally {
                if (onComplete != null) {
                    onComplete.run();
                }
            }
        });
    }

    private void applyStaticWallpaperIfNeeded(WallpaperType type, boolean darkMode, boolean force) {
        File file = getWallpaperFile(type);
        if (!file.exists() || !file.isFile() || file.length() <= 0) {
            return;
        }

        Preferences preferences = new Preferences(mContext);
        long stamp = file.lastModified();
        if (!force && !preferences.isPendingApply() && preferences.isAlreadyApplied(type, darkMode, stamp)) {
            return;
        }

        // Always apply FLAG_SYSTEM and FLAG_LOCK in separate WallpaperManager calls for OEM ROM reliability.
        int which = type.home ? WallpaperManager.FLAG_SYSTEM : WallpaperManager.FLAG_LOCK;
        boolean applied = false;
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
                }
            } catch (IOException | RuntimeException bitmapError) {
                Log.e(TAG, "Fallback setBitmap also failed for " + type, bitmapError);
            } finally {
                if (fallbackBitmap != null && !fallbackBitmap.isRecycled()) {
                    fallbackBitmap.recycle();
                }
            }
        }

        if (applied) {
            preferences.markApplied(type, darkMode, stamp);
        } else {
            // Keep state un-committed so ACTION_USER_UNLOCKED or the next trigger retries safely.
            preferences.setPendingApply(true);
        }
    }

    public void saveFromCurrent(WallpaperType type, SaveCallback callback) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            postError(callback, new Android13WallpaperAccessException());
            return;
        }

        WALLPAPER_EXECUTOR.execute(() -> {
            try (ParcelFileDescriptor pfd = mWallpaperManager.getWallpaperFile(
                    type.home ? WallpaperManager.FLAG_SYSTEM : WallpaperManager.FLAG_LOCK)) {
                if (pfd == null) {
                    throw new FileNotFoundException("Current wallpaper file descriptor is null");
                }

                Point targetSize = DeviceUtil.getPortraitDisplaySize(mContext);
                Bitmap decoded;
                try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(pfd)) {
                    decoded = BitmapFactory.decodeStream(in);
                }
                if (decoded == null) {
                    throw new IOException("Failed to decode current wallpaper");
                }

                Bitmap processed = BitmapUtil.cropAndScale(decoded, null, targetSize.x, targetSize.y, true);
                try {
                    writeBitmapAtomically(processed, type, false);
                } finally {
                    if (processed != null && !processed.isRecycled()) {
                        processed.recycle();
                    }
                }
                onFileChangedInternal(type);
                postSuccess(callback, type);
            } catch (Exception e) {
                Log.e(TAG, "Failed to save current wallpaper for " + type, e);
                postError(callback, e);
            }
        });
    }

    public void saveFromIntent(Intent intent, WallpaperType type, SaveCallback callback) {
        if (intent == null) {
            postError(callback, new FileNotFoundException("Null intent"));
            return;
        }
        Uri data = intent.getData();
        if (data == null && Intent.ACTION_SEND.equals(intent.getAction())) {
            data = getUriExtra(intent, Intent.EXTRA_STREAM);
        }
        saveFromUri(data, type, null, callback);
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
        if (uri == null) {
            postError(callback, new FileNotFoundException("Null image URI"));
            return;
        }

        WALLPAPER_EXECUTOR.execute(() -> {
            try {
                Point targetSize = DeviceUtil.getPortraitDisplaySize(mContext);
                // Decode with headroom if user zoomed into a sub-region
                int decodeMaxW = targetSize.x;
                int decodeMaxH = targetSize.y;
                if (normalizedCrop != null) {
                    float cropW = Math.max(0.25f, normalizedCrop.width());
                    float cropH = Math.max(0.25f, normalizedCrop.height());
                    decodeMaxW = Math.min(targetSize.x * 3, Math.round(targetSize.x / cropW));
                    decodeMaxH = Math.min(targetSize.y * 3, Math.round(targetSize.y / cropH));
                }

                Bitmap oriented = BitmapUtil.decodeSampledOrientedFromUri(mContext, uri, decodeMaxW, decodeMaxH);
                Bitmap finalBitmap = BitmapUtil.cropAndScale(oriented, normalizedCrop, targetSize.x, targetSize.y, true);
                try {
                    writeBitmapAtomically(finalBitmap, type, false);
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

    public void savePlainColor(int color, WallpaperType type, SaveCallback callback) {
        WALLPAPER_EXECUTOR.execute(() -> {
            Bitmap bitmap = null;
            try {
                Point size = DeviceUtil.getPortraitDisplaySize(mContext);
                bitmap = BitmapUtil.plainColor(size, color);
                writeBitmapAtomically(bitmap, type, true);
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
                writeBitmapAtomically(bitmap, type, true);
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

    public void saveFromBitmap(Bitmap bitmap, WallpaperType type, boolean scaleToScreen, boolean png, SaveCallback callback) {
        if (bitmap == null || bitmap.isRecycled()) {
            postError(callback, new IllegalArgumentException("Bitmap is null or recycled"));
            return;
        }
        WALLPAPER_EXECUTOR.execute(() -> {
            Bitmap processed = null;
            try {
                if (scaleToScreen) {
                    Point size = DeviceUtil.getPortraitDisplaySize(mContext);
                    processed = BitmapUtil.cropAndScale(bitmap, null, size.x, size.y, false);
                } else {
                    processed = bitmap;
                }
                writeBitmapAtomically(processed, type, png);
                onFileChangedInternal(type);
                postSuccess(callback, type);
            } catch (Exception e) {
                Log.e(TAG, "Failed to save bitmap for " + type, e);
                postError(callback, e);
            } finally {
                if (processed != null && processed != bitmap && !processed.isRecycled()) {
                    processed.recycle();
                }
            }
        });
    }

    public void deleteWallpaper(WallpaperType type, Runnable onDeleted) {
        WALLPAPER_EXECUTOR.execute(() -> {
            File file = getWallpaperFile(type);
            boolean deleted = !file.exists() || file.delete();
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

    private void writeBitmapAtomically(Bitmap bitmap, WallpaperType type, boolean png) throws IOException {
        if (bitmap == null || bitmap.isRecycled()) {
            throw new IOException("Invalid bitmap to save");
        }
        File targetFile = getWallpaperFile(type);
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
            // Fallback copy-replace if renameTo fails on target filesystem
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

    private void onFileChangedInternal(WallpaperType type) {
        Preferences preferences = new Preferences(mContext);
        preferences.clearAppliedState(type.home);
        if (!preferences.isEnabled()) {
            return;
        }

        boolean isNowDark = preferences.isDesiredDarkMode(mContext);
        if (type.light != isNowDark) {
            if (type.home && ThemeTrigger.isWallpaperServiceActive(mContext)) {
                DualWallpaperService.requestRefresh(mContext);
            } else {
                applyStaticWallpaperIfNeeded(type, isNowDark, true);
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
