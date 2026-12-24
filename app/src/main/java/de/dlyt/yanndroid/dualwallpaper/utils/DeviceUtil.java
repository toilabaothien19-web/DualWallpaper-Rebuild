package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import android.view.WindowMetrics;

import java.util.ArrayList;
import java.util.List;

import de.dlyt.yanndroid.dualwallpaper.Preferences;

public class DeviceUtil {

    public static final int FALLBACK_WIDTH = 1080;
    public static final int FALLBACK_HEIGHT = 2400;

    // Sensible portrait fallbacks for foldable panels when the opposite panel isn't currently active
    public static final int FOLD_COVER_FALLBACK_W = 904;
    public static final int FOLD_COVER_FALLBACK_H = 2316;
    public static final int FOLD_MAIN_FALLBACK_W = 1812;
    public static final int FOLD_MAIN_FALLBACK_H = 2176;

    public enum DisplayProfile {
        DEFAULT,
        MAIN,
        COVER
    }

    /**
     * Pure JVM-testable helper returning {portraitWidth, portraitHeight} (min, max)
     * with safe fallback on non-positive inputs.
     */
    public static int[] normalizePortraitDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            return new int[]{FALLBACK_WIDTH, FALLBACK_HEIGHT};
        }
        return new int[]{Math.min(width, height), Math.max(width, height)};
    }

    /**
     * Pure helper that normalizes any panel dimensions into a stable natural portrait Point
     * (smaller dimension as width, larger dimension as height), falling back safely on invalid inputs.
     */
    public static Point normalizePortraitSize(int width, int height) {
        int[] dims = normalizePortraitDimensions(width, height);
        return new Point(dims[0], dims[1]);
    }

    /**
     * Pure JVM-testable helper detecting whether a set of physical display dimensions indicates a
     * foldable / dual-screen device (distinct built-in aspect ratios or a near-square unfolded inner panel).
     */
    public static boolean isFoldableDisplayProfile(int[][] displaySizes) {
        if (displaySizes == null || displaySizes.length == 0) {
            return false;
        }
        float minAspect = Float.MAX_VALUE;
        float maxAspect = 0f;
        int validCount = 0;

        for (int[] pair : displaySizes) {
            if (pair == null || pair.length < 2 || pair[0] <= 0 || pair[1] <= 0) {
                continue;
            }
            int minSide = Math.min(pair[0], pair[1]);
            int maxSide = Math.max(pair[0], pair[1]);
            float aspect = (float) minSide / (float) maxSide;
            if (aspect < minAspect) minAspect = aspect;
            if (aspect > maxAspect) maxAspect = aspect;
            validCount++;

            // Near-square large unfolded foldable main display (e.g. Galaxy Z Fold 1812x2176 -> aspect ~0.83)
            if (aspect >= 0.72f && minSide >= 1200 && maxSide <= 2800) {
                return true;
            }
        }
        return validCount >= 2 && (maxAspect - minAspect) >= 0.15f;
    }

    /**
     * Pure JVM-testable classifier distinguishing Cover vs Main display surfaces on foldable devices
     * (Z Fold narrow tall cover vs near-square main; Z Flip small outer cover vs tall main).
     */
    public static boolean isCoverDisplaySurface(int width, int height) {
        if (width <= 0 || height <= 0) {
            return false;
        }
        int minSide = Math.min(width, height);
        int maxSide = Math.max(width, height);
        float aspect = (float) minSide / (float) maxSide;

        // Z Flip small outer cover screen (e.g. 720x748, 260x512)
        if (maxSide <= 1200 && aspect >= 0.50f) {
            return true;
        }
        // Z Fold narrow cover screen (e.g. 904x2316 -> aspect ~0.39, 968x2376 -> aspect ~0.41)
        return aspect < 0.62f;
    }

    /**
     * Pure JVM-testable helper returning true when a surface transitions between substantially
     * different aspect ratios (such as folding/unfolding a Z Fold or Z Flip).
     */
    public static boolean isSignificantAspectChange(int oldW, int oldH, int newW, int newH) {
        if (oldW <= 0 || oldH <= 0 || newW <= 0 || newH <= 0) {
            return false;
        }
        float oldAspect = (float) oldW / (float) oldH;
        float newAspect = (float) newW / (float) newH;
        return Math.abs(newAspect - oldAspect) >= 0.12f;
    }

    /**
     * Pure JVM-testable helper computing target {width, height} for a foldable Cover or Main profile
     * without stretching or distorting aspect ratio.
     */
    public static int[] computeFoldableTargetDimensions(int currentW, int currentH,
                                                        boolean wantCover,
                                                        int[] savedCover,
                                                        int[] savedMain) {
        int[] saved = wantCover ? savedCover : savedMain;
        if (saved != null && saved.length >= 2 && saved[0] > 0 && saved[1] > 0) {
            return normalizePortraitDimensions(saved[0], saved[1]);
        }
        if (currentW > 0 && currentH > 0) {
            boolean currentIsCover = isCoverDisplaySurface(currentW, currentH);
            if (currentIsCover == wantCover) {
                return normalizePortraitDimensions(currentW, currentH);
            }
        }
        return wantCover
                ? new int[]{FOLD_COVER_FALLBACK_W, FOLD_COVER_FALLBACK_H}
                : new int[]{FOLD_MAIN_FALLBACK_W, FOLD_MAIN_FALLBACK_H};
    }

    /**
     * Detects foldable / dual-screen hardware using only standard public Android APIs:
     * PackageManager.FEATURE_SENSOR_HINGE_ANGLE (API 30+) and DisplayManager display profiles.
     */
    public static boolean isFoldableDevice(Context context) {
        if (context == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            PackageManager pm = context.getPackageManager();
            if (pm != null && pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)) {
                return true;
            }
        }
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dm != null) {
            Display[] displays = dm.getDisplays();
            if (displays != null && displays.length > 0) {
                List<int[]> sizes = new ArrayList<>();
                for (Display display : displays) {
                    if (display == null) continue;
                    Display.Mode mode = display.getMode();
                    if (mode != null && mode.getPhysicalWidth() > 0 && mode.getPhysicalHeight() > 0) {
                        sizes.add(new int[]{mode.getPhysicalWidth(), mode.getPhysicalHeight()});
                    }
                    Display.Mode[] supported = display.getSupportedModes();
                    if (supported != null) {
                        for (Display.Mode m : supported) {
                            if (m != null && m.getPhysicalWidth() > 0 && m.getPhysicalHeight() > 0) {
                                sizes.add(new int[]{m.getPhysicalWidth(), m.getPhysicalHeight()});
                            }
                        }
                    }
                }
                if (!sizes.isEmpty()) {
                    return isFoldableDisplayProfile(sizes.toArray(new int[0][]));
                }
            }
        }
        return false;
    }

    public static Point getTargetDisplaySize(Context context, DisplayProfile profile) {
        Point current = getPortraitDisplaySize(context);
        if (profile == null || profile == DisplayProfile.DEFAULT || context == null) {
            return current;
        }
        Preferences prefs = new Preferences(context);
        boolean wantCover = (profile == DisplayProfile.COVER);
        int[] dims = computeFoldableTargetDimensions(
                current.x, current.y, wantCover,
                prefs.getSavedFoldableDisplayDimensions(true),
                prefs.getSavedFoldableDisplayDimensions(false));
        return new Point(dims[0], dims[1]);
    }

    @SuppressWarnings("deprecation")
    public static Point getDisplaySize(Context context) {
        if (context == null) {
            return new Point(FALLBACK_WIDTH, FALLBACK_HEIGHT);
        }

        // 1. Prefer the hardware physical panel resolution (Display.Mode), which is independent of
        // current landscape rotation, multi-window split-screen, or One UI pop-up window sizing.
        DisplayManager dmService = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dmService != null) {
            Display defaultDisplay = dmService.getDisplay(Display.DEFAULT_DISPLAY);
            if (defaultDisplay != null) {
                Display.Mode mode = defaultDisplay.getMode();
                if (mode != null && mode.getPhysicalWidth() > 0 && mode.getPhysicalHeight() > 0) {
                    return new Point(mode.getPhysicalWidth(), mode.getPhysicalHeight());
                }
            }
        }

        // 2. Fallback to WindowManager maximum bounds / real display size.
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowMetrics metrics = wm.getMaximumWindowMetrics();
                Rect bounds = metrics.getBounds();
                if (bounds.width() > 0 && bounds.height() > 0) {
                    return new Point(bounds.width(), bounds.height());
                }
            } else {
                Display display = wm.getDefaultDisplay();
                if (display != null) {
                    Point size = new Point();
                    display.getRealSize(size);
                    if (size.x > 0 && size.y > 0) {
                        return size;
                    }
                }
            }
        }

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        if (dm != null && dm.widthPixels > 0 && dm.heightPixels > 0) {
            return new Point(dm.widthPixels, dm.heightPixels);
        }
        return new Point(FALLBACK_WIDTH, FALLBACK_HEIGHT);
    }

    /**
     * Returns the stable natural portrait screen dimensions (smaller dimension as width, larger as height)
     * so wallpapers are never cropped for landscape or zoomed-in when triggered while playing games
     * or watching horizontal videos.
     */
    public static Point getPortraitDisplaySize(Context context) {
        Point size = getDisplaySize(context);
        return normalizePortraitSize(size.x, size.y);
    }

    public static boolean isDeviceInteractive(Context context) {
        if (context == null) return false;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isInteractive();
    }

    public static boolean isIgnoringBatteryOptimizations(Context context) {
        if (context == null) return false;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
    }

    public static boolean isPowerSaveMode(Context context) {
        if (context == null) return false;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isPowerSaveMode();
    }

    public static boolean isSamsungDevice() {
        return "samsung".equalsIgnoreCase(Build.MANUFACTURER);
    }
}
