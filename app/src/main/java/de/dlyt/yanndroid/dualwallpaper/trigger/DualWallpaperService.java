package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.app.WallpaperColors;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;

import androidx.annotation.Nullable;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;

/**
 * System-bound WallpaperService replacing the legacy persistent ThemeTrigger Foreground Service.
 *
 * Key properties:
 * - Bound by Android WallpaperManagerService via BIND_WALLPAPER (never calls startForeground(),
 *   eliminating the Samsung One UI Active Apps / Android 13+ Task Manager entry).
 * - Strictly event-driven drawing: 0 FPS and 0 CPU when idle or invisible.
 * - Supports multiple simultaneous engines (Home screen, Picker preview, foldable inner/outer screens).
 * - Preserves independent Home & Lock profiles: renders HOME_LIGHT / HOME_DARK directly on the
 *   Engine surface and asynchronously synchronizes LOCK_LIGHT / LOCK_DARK via WallpaperManager.FLAG_LOCK.
 */
public class DualWallpaperService extends WallpaperService {

    private static final String TAG = "DualWallpaperService";
    private static final long CONFIG_DEBOUNCE_MS = 300L;

    private static final int FALLBACK_LIGHT_COLOR = Color.parseColor("#F5F6F8");
    private static final int FALLBACK_DARK_COLOR = Color.parseColor("#121212");

    private static final Set<DualWallpaperEngine> ACTIVE_ENGINES = new CopyOnWriteArraySet<>();
    private static volatile WeakReference<DualWallpaperService> sRunningInstance = new WeakReference<>(null);

    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mRenderExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualWallpaper-Render");
        t.setPriority(Thread.NORM_PRIORITY);
        return t;
    });

    private Preferences mPreferences;
    private WallpaperUtil mWallpaperUtil;
    private boolean mLastAppliedDark;
    private boolean mPendingDark;
    private final Runnable mApplyThemeChangeRunnable = () -> {
        if (mPendingDark == mLastAppliedDark) {
            return;
        }
        mLastAppliedDark = mPendingDark;
        if (mPreferences == null || !mPreferences.isEnabled() || !mPreferences.changeWithTheme()) {
            return;
        }
        if (WallpaperUtil.shouldSkipBecausePaused(mPreferences.isAutomationPaused(), false)) {
            mPreferences.recordApplyEvent("theme", Preferences.STATUS_PAUSED, "");
            return;
        }
        if (WallpaperUtil.shouldDeferForScreenOff(
                mPreferences.isWaitForScreenOff(), DeviceUtil.isDeviceInteractive(this), false)) {
            ScreenOffQueue.enqueue(this, mLastAppliedDark, "theme");
            return;
        }
        if (mPreferences.isApplyHomeEnabled()) {
            refreshAllEngines(false);
            mPreferences.recordApplyEvent("theme", Preferences.STATUS_SUCCESS, mLastAppliedDark ? "dark" : "light");
        }
        if (mWallpaperUtil != null && mPreferences.isApplyLockEnabled()) {
            mWallpaperUtil.applyLockWallpaperAsync(mLastAppliedDark, false, "theme", false, null);
        }
    };

    /**
     * Immediately refreshes all live Engine surfaces when a wallpaper file, trigger mode,
     * or scheduled time transition changes.
     */
    public static void requestRefresh(Context context) {
        DualWallpaperService service = sRunningInstance.get();
        if (service != null) {
            service.refreshAllEngines(true);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sRunningInstance = new WeakReference<>(this);
        mPreferences = new Preferences(this);
        mWallpaperUtil = new WallpaperUtil(this);
        mLastAppliedDark = ThemeTrigger.isNowDark(getResources().getConfiguration());
        mPendingDark = mLastAppliedDark;

        // Ensure independent Lock Screen stays synchronized with current active mode on service bind.
        if (mPreferences.isEnabled() && !mPreferences.isAutomationPaused() && mPreferences.isApplyLockEnabled()) {
            boolean desiredDark = mPreferences.isDesiredDarkMode(this);
            mWallpaperUtil.applyLockWallpaperAsync(desiredDark, false, "theme", false, null);
        }
    }

    @Override
    public void onDestroy() {
        mMainHandler.removeCallbacks(mApplyThemeChangeRunnable);
        ACTIVE_ENGINES.clear();
        sRunningInstance.clear();
        mRenderExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public Engine onCreateEngine() {
        return new DualWallpaperEngine();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean newDark = ThemeTrigger.isNowDark(newConfig);
        mPendingDark = newDark;
        mMainHandler.removeCallbacks(mApplyThemeChangeRunnable);
        if (newDark == mLastAppliedDark) {
            return;
        }
        mMainHandler.postDelayed(mApplyThemeChangeRunnable, CONFIG_DEBOUNCE_MS);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            for (DualWallpaperEngine engine : ACTIVE_ENGINES) {
                engine.releaseCacheIfInvisible();
            }
        }
    }

    private void refreshAllEngines(boolean forceReload) {
        for (DualWallpaperEngine engine : ACTIVE_ENGINES) {
            engine.requestDraw(forceReload);
        }
    }

    private boolean resolveActiveDarkMode(boolean isPreview) {
        if (mPreferences != null && !mPreferences.changeWithTheme()) {
            return TimeTrigger.isNowDark(mPreferences);
        }
        return ThemeTrigger.isNowDark(getResources().getConfiguration());
    }

    private class DualWallpaperEngine extends Engine {

        private final Object mBitmapLock = new Object();
        private final AtomicInteger mDrawGeneration = new AtomicInteger(0);
        private final Paint mDrawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);

        private volatile boolean mVisible = false;
        private volatile boolean mSurfaceReady = false;
        private volatile boolean mNeedsRedraw = true;
        private volatile int mSurfaceWidth = 0;
        private volatile int mSurfaceHeight = 0;

        private Bitmap mCachedBitmap;
        private String mCachedKey;
        private WallpaperColors mLastColors;

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            ACTIVE_ENGINES.add(this);
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            mSurfaceReady = true;
            Rect frame = holder.getSurfaceFrame();
            if (frame != null && frame.width() > 0 && frame.height() > 0) {
                mSurfaceWidth = frame.width();
                mSurfaceHeight = frame.height();
                requestDraw(false);
            }
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            mSurfaceReady = true;
            if (width > 0 && height > 0) {
                boolean sizeChanged = (width != mSurfaceWidth || height != mSurfaceHeight);
                mSurfaceWidth = width;
                mSurfaceHeight = height;
                if (sizeChanged) {
                    clearCachedBitmap();
                }
                requestDraw(sizeChanged);
            }
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            super.onVisibilityChanged(visible);
            mVisible = visible;
            if (visible && mNeedsRedraw) {
                requestDraw(false);
            }
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            mSurfaceReady = false;
            mVisible = false;
            mDrawGeneration.incrementAndGet();
            clearCachedBitmap();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onDestroy() {
            ACTIVE_ENGINES.remove(this);
            mSurfaceReady = false;
            mVisible = false;
            mDrawGeneration.incrementAndGet();
            clearCachedBitmap();
            super.onDestroy();
        }

        @Nullable
        @Override
        public WallpaperColors onComputeColors() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                synchronized (mBitmapLock) {
                    if (mCachedBitmap != null && !mCachedBitmap.isRecycled()) {
                        mLastColors = WallpaperColors.fromBitmap(mCachedBitmap);
                        return mLastColors;
                    }
                    if (mLastColors != null) {
                        return mLastColors;
                    }
                }
            }
            return super.onComputeColors();
        }

        void releaseCacheIfInvisible() {
            if (!mVisible) {
                clearCachedBitmap();
                mNeedsRedraw = true;
            }
        }

        void requestDraw(boolean forceReload) {
            if (!mSurfaceReady || mSurfaceWidth <= 0 || mSurfaceHeight <= 0) {
                mNeedsRedraw = true;
                return;
            }
            if (!mVisible && !isPreview()) {
                // Defer drawing until the wallpaper becomes visible; avoids wasted background GPU/CPU work.
                mNeedsRedraw = true;
                if (forceReload) {
                    clearCachedBitmap();
                }
                return;
            }

            final int generation = mDrawGeneration.incrementAndGet();
            final int targetWidth = mSurfaceWidth;
            final int targetHeight = mSurfaceHeight;
            final boolean isDark = resolveActiveDarkMode(isPreview());

            if (mRenderExecutor.isShutdown()) {
                return;
            }

            mRenderExecutor.execute(() -> {
                if (generation != mDrawGeneration.get() || !mSurfaceReady) {
                    return;
                }
                drawFrame(generation, targetWidth, targetHeight, isDark, forceReload);
            });
        }

        private void drawFrame(int generation, int width, int height, boolean isDark, boolean forceReload) {
            WallpaperType primaryType = isDark ? WallpaperType.HOME_DARK : WallpaperType.HOME_LIGHT;
            WallpaperType fallbackType = isDark ? WallpaperType.HOME_LIGHT : WallpaperType.HOME_DARK;

            File targetFile = mWallpaperUtil.getWallpaperFile(primaryType);
            if (!targetFile.exists() || targetFile.length() <= 0) {
                File fallbackFile = mWallpaperUtil.getWallpaperFile(fallbackType);
                if (fallbackFile.exists() && fallbackFile.length() > 0) {
                    targetFile = fallbackFile;
                } else {
                    targetFile = null;
                }
            }

            Bitmap bitmapToDraw = null;
            boolean colorsChanged = false;

            if (targetFile != null) {
                String cacheKey = targetFile.getPath() + "|" + targetFile.lastModified() + "|" + width + "x" + height;
                synchronized (mBitmapLock) {
                    if (!forceReload && cacheKey.equals(mCachedKey)
                            && mCachedBitmap != null && !mCachedBitmap.isRecycled()) {
                        bitmapToDraw = mCachedBitmap;
                    }
                }

                if (bitmapToDraw == null) {
                    Bitmap decoded = BitmapUtil.decodeSampledBitmapFromFile(targetFile.getPath(), width, height);
                    if (generation != mDrawGeneration.get() || !mSurfaceReady) {
                        if (decoded != null && !decoded.isRecycled()) {
                            decoded.recycle();
                        }
                        return;
                    }
                    if (decoded != null) {
                        synchronized (mBitmapLock) {
                            Bitmap old = mCachedBitmap;
                            mCachedBitmap = decoded;
                            mCachedKey = cacheKey;
                            bitmapToDraw = decoded;
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                mLastColors = WallpaperColors.fromBitmap(decoded);
                            }
                            if (old != null && old != decoded && !old.isRecycled()) {
                                old.recycle();
                            }
                        }
                        colorsChanged = true;
                    }
                }
            } else {
                clearCachedBitmap();
                colorsChanged = true;
            }

            if (generation != mDrawGeneration.get() || !mSurfaceReady) {
                return;
            }

            SurfaceHolder holder = getSurfaceHolder();
            if (holder == null) return;
            Surface surface = holder.getSurface();
            if (surface == null || !surface.isValid()) return;

            Canvas canvas = null;
            try {
                canvas = holder.lockCanvas();
                if (canvas != null) {
                    synchronized (mBitmapLock) {
                        if (bitmapToDraw != null && !bitmapToDraw.isRecycled()) {
                            Rect src = BitmapUtil.computeCenterCropRect(
                                    bitmapToDraw.getWidth(), bitmapToDraw.getHeight(),
                                    canvas.getWidth(), canvas.getHeight());
                            Rect dst = new Rect(0, 0, canvas.getWidth(), canvas.getHeight());
                            canvas.drawBitmap(bitmapToDraw, src, dst, mDrawPaint);
                        } else {
                            canvas.drawColor(isDark ? FALLBACK_DARK_COLOR : FALLBACK_LIGHT_COLOR);
                        }
                    }
                    mNeedsRedraw = false;
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                Log.w(TAG, "Surface became invalid during draw", e);
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas);
                    } catch (IllegalArgumentException | IllegalStateException e) {
                        Log.w(TAG, "Failed to post canvas", e);
                    }
                }
            }

            if (colorsChanged && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                try {
                    notifyColorsChanged();
                } catch (RuntimeException e) {
                    Log.w(TAG, "Failed to notify wallpaper colors", e);
                }
            }
        }

        private void clearCachedBitmap() {
            synchronized (mBitmapLock) {
                if (mCachedBitmap != null && !mCachedBitmap.isRecycled()) {
                    mCachedBitmap.recycle();
                }
                mCachedBitmap = null;
                mCachedKey = null;
            }
        }
    }
}
