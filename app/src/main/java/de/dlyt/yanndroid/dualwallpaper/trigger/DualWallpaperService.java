package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.app.WallpaperColors;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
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
 * - Strictly event-driven drawing: 0 FPS and 0 CPU when idle. Draws a single sharp CENTER_CROP
 *   frame on surface creation, resize, redraw requests, visibility changes, preview, theme shifts,
 *   power-save shifts, and explicit user updates.
 * - Immediately updates WallpaperColors and notifies the system so Samsung One UI Color Palette
 *   (Material You) extracts colors from the active Home wallpaper rather than any app icon.
 * - Preserves independent Home & Lock profiles: renders HOME_LIGHT / HOME_DARK directly on the
 *   Engine surface and asynchronously synchronizes LOCK_LIGHT / LOCK_DARK via WallpaperManager.FLAG_LOCK.
 */
public class DualWallpaperService extends WallpaperService {

    private static final String TAG = "DualWallpaperService";
    private static final String ACTION_INTERNAL_REFRESH =
            "de.dlyt.yanndroid.dualwallpaper.action.INTERNAL_REFRESH_HOME";
    private static final String EXTRA_FORCE_RELOAD = "extra_force_reload";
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
    private boolean mLastPowerSaveActive;

    private final BroadcastReceiver mInternalRefreshReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !ACTION_INTERNAL_REFRESH.equals(intent.getAction())) {
                return;
            }
            boolean force = intent.getBooleanExtra(EXTRA_FORCE_RELOAD, true);
            refreshAllEngines(force, true);
        }
    };
    private boolean mReceiverRegistered = false;

    private final BroadcastReceiver mPowerSaveReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(intent.getAction())) {
                return;
            }
            boolean isPowerSave = DeviceUtil.isPowerSaveMode(DualWallpaperService.this);
            if (isPowerSave == mLastPowerSaveActive) {
                return;
            }
            mLastPowerSaveActive = isPowerSave;
            if (mPreferences == null || !mPreferences.isEnabled()
                    || mPreferences.isAutomationPaused()
                    || !mPreferences.isPowerSaveDarkMode()) {
                return;
            }
            // Genuine Battery Saver toggle clears any stale manual override and routes through auto path.
            mPreferences.clearManualModeOverride(ThemeTrigger.isNowDark(DualWallpaperService.this));
            if (mWallpaperUtil != null) {
                boolean effectiveDark = mPreferences.getEffectiveNightMode(DualWallpaperService.this);
                mWallpaperUtil.applyWallpapersAsync(effectiveDark, false, "power_save", false, null);
            }
        }
    };
    private boolean mPowerSaveReceiverRegistered = false;

    private final Runnable mApplyThemeChangeRunnable = () -> {
        if (mPendingDark == mLastAppliedDark) {
            return;
        }
        mLastAppliedDark = mPendingDark;
        if (mPreferences == null || !mPreferences.isEnabled() || !mPreferences.changeWithTheme()) {
            return;
        }
        if (mWallpaperUtil != null) {
            boolean effectiveDark = mPreferences.getEffectiveNightMode(this);
            mWallpaperUtil.applyWallpapersAsync(effectiveDark, false, "theme", false, null);
        }
    };

    /**
     * Immediately refreshes all live Engine surfaces (even while MainActivity is in the foreground)
     * when a wallpaper file, trigger mode, Home/Lock switch, or manual sync changes.
     *
     * @return true if at least one active Engine received the refresh signal directly.
     */
    public static boolean requestRefresh(Context context) {
        boolean signaled = false;
        DualWallpaperService service = sRunningInstance.get();
        if (service != null) {
            service.refreshAllEngines(true, true);
            signaled = !ACTIVE_ENGINES.isEmpty();
        } else if (!ACTIVE_ENGINES.isEmpty()) {
            for (DualWallpaperEngine engine : ACTIVE_ENGINES) {
                engine.requestDraw(true, true);
            }
            signaled = true;
        }

        if (!signaled && context != null) {
            try {
                Intent refreshIntent = new Intent(ACTION_INTERNAL_REFRESH);
                refreshIntent.setPackage(context.getPackageName());
                refreshIntent.putExtra(EXTRA_FORCE_RELOAD, true);
                context.getApplicationContext().sendBroadcast(refreshIntent);
            } catch (RuntimeException ignored) {
            }
        }
        return signaled;
    }

    public static boolean hasActiveEngine() {
        return !ACTIVE_ENGINES.isEmpty();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sRunningInstance = new WeakReference<>(this);
        mPreferences = new Preferences(this);
        mWallpaperUtil = new WallpaperUtil(this);
        boolean currentSystemNight = ThemeTrigger.isNowDark(getResources().getConfiguration());
        mPreferences.onSystemNightModeObserved(currentSystemNight);
        mLastAppliedDark = currentSystemNight;
        mPendingDark = currentSystemNight;
        mLastPowerSaveActive = DeviceUtil.isPowerSaveMode(this);

        if (!mReceiverRegistered) {
            IntentFilter filter = new IntentFilter(ACTION_INTERNAL_REFRESH);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(mInternalRefreshReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    registerReceiver(mInternalRefreshReceiver, filter);
                }
                mReceiverRegistered = true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to register internal refresh receiver", e);
            }
        }

        if (!mPowerSaveReceiverRegistered) {
            IntentFilter powerFilter = new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(mPowerSaveReceiver, powerFilter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    registerReceiver(mPowerSaveReceiver, powerFilter);
                }
                mPowerSaveReceiverRegistered = true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to register power save mode receiver", e);
            }
        }

        // Recover any pending screen-off transition across service restarts, or sync Lock Screen if none pending.
        if (mPreferences.isPendingApply()) {
            ScreenOffQueue.recoverIfPending(this);
        } else if (mPreferences.isEnabled() && !mPreferences.isAutomationPaused() && mPreferences.isApplyLockEnabled()) {
            boolean effectiveDark = mPreferences.getEffectiveNightMode(this);
            mWallpaperUtil.applyLockWallpaperAsync(effectiveDark, false, "theme", false, null);
        }
    }

    @Override
    public void onDestroy() {
        mMainHandler.removeCallbacks(mApplyThemeChangeRunnable);
        if (mReceiverRegistered) {
            try {
                unregisterReceiver(mInternalRefreshReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            mReceiverRegistered = false;
        }
        if (mPowerSaveReceiverRegistered) {
            try {
                unregisterReceiver(mPowerSaveReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            mPowerSaveReceiverRegistered = false;
        }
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
        boolean newSystemDark = ThemeTrigger.isNowDark(newConfig);
        mPendingDark = newSystemDark;
        mMainHandler.removeCallbacks(mApplyThemeChangeRunnable);

        // Only clear manual_mode_override when OS Night Mode genuinely changed from last observed state
        // (ignores rotation, fold/unfold, or Material You config events with unchanged uiMode).
        boolean persistedChanged = mPreferences != null && mPreferences.onSystemNightModeObserved(newSystemDark);
        if (!persistedChanged && newSystemDark == mLastAppliedDark) {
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

    private void refreshAllEngines(boolean forceReload, boolean drawImmediately) {
        for (DualWallpaperEngine engine : ACTIVE_ENGINES) {
            engine.requestDraw(forceReload, drawImmediately);
        }
    }

    private boolean resolveActiveDarkMode() {
        if (mPreferences != null) {
            return mPreferences.getEffectiveNightMode(this);
        }
        return ThemeTrigger.isNowDark(getResources().getConfiguration());
    }

    @Nullable
    private File resolveHomeWallpaperFile(boolean isDark, boolean preferCover) {
        WallpaperType primaryType = isDark ? WallpaperType.HOME_DARK : WallpaperType.HOME_LIGHT;
        WallpaperType fallbackType = isDark ? WallpaperType.HOME_LIGHT : WallpaperType.HOME_DARK;

        if (preferCover && mPreferences != null && mPreferences.isFoldableSeparateDisplays()) {
            File coverPrimary = mWallpaperUtil.getWallpaperFile(primaryType, true);
            if (coverPrimary.exists() && coverPrimary.length() > 0) {
                return coverPrimary;
            }
        }

        File targetFile = mWallpaperUtil.getWallpaperFile(primaryType, false);
        if (targetFile.exists() && targetFile.length() > 0) {
            return targetFile;
        }
        if (preferCover && mPreferences != null && mPreferences.isFoldableSeparateDisplays()) {
            File coverFallback = mWallpaperUtil.getWallpaperFile(fallbackType, true);
            if (coverFallback.exists() && coverFallback.length() > 0) {
                return coverFallback;
            }
        }
        File fallbackFile = mWallpaperUtil.getWallpaperFile(fallbackType, false);
        if (fallbackFile.exists() && fallbackFile.length() > 0) {
            return fallbackFile;
        }
        return null;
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
        private volatile Boolean mLockedHomeDarkMode = null;

        private Bitmap mCachedBitmap;
        private String mCachedKey;
        private WallpaperColors mLastColors;
        private String mLastColorsKey;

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
                updateSurfaceMetrics(frame.width(), frame.height());
            }
            // Always paint the initial frame immediately (both live & preview) so the surface is never stale.
            requestDraw(true, true);
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            mSurfaceReady = true;
            if (width > 0 && height > 0) {
                int prevW = mSurfaceWidth;
                int prevH = mSurfaceHeight;
                boolean sizeChanged = (width != prevW || height != prevH);
                boolean aspectChanged = DeviceUtil.isSignificantAspectChange(prevW, prevH, width, height);
                updateSurfaceMetrics(width, height);
                if (sizeChanged || aspectChanged) {
                    clearCachedBitmap();
                }
                requestDraw(sizeChanged || aspectChanged || mNeedsRedraw, true);
            }
        }

        private void updateSurfaceMetrics(int width, int height) {
            mSurfaceWidth = width;
            mSurfaceHeight = height;
            if (mPreferences != null && DeviceUtil.isFoldableDevice(DualWallpaperService.this)) {
                boolean isCover = DeviceUtil.isCoverDisplaySurface(width, height);
                mPreferences.saveFoldableDisplayDimensions(isCover, width, height);
            }
        }

        private boolean isCurrentSurfaceCover() {
            return mSurfaceWidth > 0 && mSurfaceHeight > 0
                    && DeviceUtil.isCoverDisplaySurface(mSurfaceWidth, mSurfaceHeight);
        }

        @Override
        public void onSurfaceRedrawNeeded(SurfaceHolder holder) {
            super.onSurfaceRedrawNeeded(holder);
            mSurfaceReady = true;
            Rect frame = holder.getSurfaceFrame();
            if (frame != null && frame.width() > 0 && frame.height() > 0) {
                updateSurfaceMetrics(frame.width(), frame.height());
            }
            requestDraw(false, true);
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            super.onVisibilityChanged(visible);
            mVisible = visible;
            if (visible) {
                if (mNeedsRedraw || hasActiveWallpaperChanged()) {
                    requestDraw(false, true);
                }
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
                boolean isDark = resolveEngineDarkMode(false);
                File targetFile = resolveHomeWallpaperFile(isDark, isCurrentSurfaceCover());
                String expectedColorKey = targetFile != null
                        ? (targetFile.getPath() + "|" + targetFile.lastModified())
                        : ("fallback|" + (isDark ? "dark" : "light"));

                synchronized (mBitmapLock) {
                    if (mLastColors != null && expectedColorKey.equals(mLastColorsKey)) {
                        return mLastColors;
                    }
                    if (targetFile != null
                            && mCachedBitmap != null
                            && !mCachedBitmap.isRecycled()
                            && mCachedKey != null
                            && mCachedKey.startsWith(expectedColorKey + "|")) {
                        mLastColors = WallpaperColors.fromBitmap(mCachedBitmap);
                        mLastColorsKey = expectedColorKey;
                        return mLastColors;
                    }
                }

                // Compute colors from a lightweight thumbnail synchronously if queried before first draw
                // or immediately after a theme/file change.
                if (targetFile != null) {
                    Bitmap sample = BitmapUtil.decodeSampledBitmapFromFile(targetFile.getPath(), 144, 256);
                    if (sample != null) {
                        try {
                            WallpaperColors colors = WallpaperColors.fromBitmap(sample);
                            synchronized (mBitmapLock) {
                                mLastColors = colors;
                                mLastColorsKey = expectedColorKey;
                            }
                            return colors;
                        } finally {
                            sample.recycle();
                        }
                    }
                }
                int fallbackColor = isDark ? FALLBACK_DARK_COLOR : FALLBACK_LIGHT_COLOR;
                WallpaperColors fallback = new WallpaperColors(Color.valueOf(fallbackColor), null, null);
                synchronized (mBitmapLock) {
                    mLastColors = fallback;
                    mLastColorsKey = expectedColorKey;
                }
                return fallback;
            }
            return super.onComputeColors();
        }

        void releaseCacheIfInvisible() {
            if (!mVisible) {
                clearCachedBitmap();
                mNeedsRedraw = true;
            }
        }

        private boolean resolveEngineDarkMode(boolean forceRefresh) {
            boolean effectiveDark = resolveActiveDarkMode();
            if (mPreferences != null && !isPreview()
                    && mPreferences.isWaitForScreenOff() && mPreferences.isPendingApply()) {
                boolean heldDark = Preferences.resolveDisplayedNightMode(
                        effectiveDark, true, true,
                        mPreferences.getLastAppliedNightMode(), false);
                mLockedHomeDarkMode = heldDark;
                return heldDark;
            }

            boolean homeEnabled = mPreferences == null || mPreferences.isApplyHomeEnabled();
            boolean hasManualOverride = mPreferences != null && mPreferences.hasManualModeOverride();
            boolean allowHomeSwitch = isPreview()
                    || (homeEnabled && (forceRefresh || hasManualOverride || mPreferences == null || mPreferences.isEnabled()));
            if (allowHomeSwitch) {
                mLockedHomeDarkMode = effectiveDark;
                return effectiveDark;
            }
            // Keep the last drawn theme when automation is off or Home screen switching is disabled.
            if (mLockedHomeDarkMode == null) {
                mLockedHomeDarkMode = effectiveDark;
            }
            return mLockedHomeDarkMode;
        }

        private boolean hasActiveWallpaperChanged() {
            boolean isDark = resolveEngineDarkMode(false);
            File targetFile = resolveHomeWallpaperFile(isDark, isCurrentSurfaceCover());
            if (targetFile == null) {
                synchronized (mBitmapLock) {
                    return mCachedKey != null;
                }
            }
            String expectedKey = targetFile.getPath() + "|" + targetFile.lastModified()
                    + "|" + mSurfaceWidth + "x" + mSurfaceHeight;
            synchronized (mBitmapLock) {
                return !expectedKey.equals(mCachedKey)
                        || mCachedBitmap == null
                        || mCachedBitmap.isRecycled();
            }
        }

        void requestDraw(boolean forceReload, boolean drawEvenIfInvisible) {
            if (!mSurfaceReady) {
                mNeedsRedraw = true;
                return;
            }

            SurfaceHolder holder = getSurfaceHolder();
            if (holder != null && (mSurfaceWidth <= 0 || mSurfaceHeight <= 0)) {
                Rect frame = holder.getSurfaceFrame();
                if (frame != null && frame.width() > 0 && frame.height() > 0) {
                    updateSurfaceMetrics(frame.width(), frame.height());
                }
            }
            if (mSurfaceWidth <= 0 || mSurfaceHeight <= 0) {
                mNeedsRedraw = true;
                return;
            }

            if (!drawEvenIfInvisible && !mVisible && !isPreview()) {
                mNeedsRedraw = true;
                if (forceReload) {
                    clearCachedBitmap();
                }
                return;
            }

            final int generation = mDrawGeneration.incrementAndGet();
            final int targetWidth = mSurfaceWidth;
            final int targetHeight = mSurfaceHeight;
            final boolean isDark = resolveEngineDarkMode(forceReload);
            final boolean preferCover = isCurrentSurfaceCover();

            if (mRenderExecutor.isShutdown()) {
                return;
            }

            mRenderExecutor.execute(() -> {
                if (generation != mDrawGeneration.get() || !mSurfaceReady) {
                    return;
                }
                drawFrame(generation, targetWidth, targetHeight, isDark, preferCover, forceReload);
            });
        }

        private void drawFrame(int generation, int width, int height, boolean isDark, boolean preferCover, boolean forceReload) {
            File targetFile = resolveHomeWallpaperFile(isDark, preferCover);

            Bitmap bitmapToDraw = null;
            boolean colorsChanged = false;

            if (targetFile != null) {
                String fileColorKey = targetFile.getPath() + "|" + targetFile.lastModified();
                String cacheKey = fileColorKey + "|" + width + "x" + height;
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
                        WallpaperColors computedColors = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
                                ? WallpaperColors.fromBitmap(decoded)
                                : null;
                        synchronized (mBitmapLock) {
                            Bitmap old = mCachedBitmap;
                            mCachedBitmap = decoded;
                            mCachedKey = cacheKey;
                            bitmapToDraw = decoded;
                            if (computedColors != null) {
                                mLastColors = computedColors;
                                mLastColorsKey = fileColorKey;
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    int fallbackColor = isDark ? FALLBACK_DARK_COLOR : FALLBACK_LIGHT_COLOR;
                    String fallbackKey = "fallback|" + (isDark ? "dark" : "light");
                    synchronized (mBitmapLock) {
                        mLastColors = new WallpaperColors(Color.valueOf(fallbackColor), null, null);
                        mLastColorsKey = fallbackKey;
                    }
                }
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
                    if (!isPreview() && mPreferences != null
                            && !(mPreferences.isPendingApply() && mPreferences.isWaitForScreenOff())) {
                        mPreferences.setLastAppliedNightMode(isDark);
                    }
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

            if ((colorsChanged || forceReload) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                mMainHandler.post(() -> {
                    if (!mSurfaceReady) return;
                    try {
                        notifyColorsChanged();
                    } catch (RuntimeException e) {
                        Log.w(TAG, "Failed to notify wallpaper colors", e);
                    }
                });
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
