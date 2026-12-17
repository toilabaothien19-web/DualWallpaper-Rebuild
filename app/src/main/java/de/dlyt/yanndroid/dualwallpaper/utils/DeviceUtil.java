package de.dlyt.yanndroid.dualwallpaper.utils;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import android.view.WindowMetrics;

import androidx.core.app.ActivityCompat;

public class DeviceUtil {

    public static final int STORAGE_PERMISSION_REQUEST_CODE = 1001;

    public static final int FALLBACK_WIDTH = 1080;
    public static final int FALLBACK_HEIGHT = 2400;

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

    /**
     * On Android 13+ (API 33+), READ_EXTERNAL_STORAGE cannot be granted and
     * WallpaperManager.getWallpaperFile() requires system signature permission.
     */
    public static boolean isLegacyStoragePermissionSupported() {
        return Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2;
    }

    public static boolean hasStoragePermission(Context context) {
        if (!isLegacyStoragePermissionSupported()) {
            return false;
        }
        return ActivityCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestStoragePermission(Activity activity) {
        if (activity == null || !isLegacyStoragePermissionSupported()) {
            return;
        }
        ActivityCompat.requestPermissions(
                activity,
                new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                STORAGE_PERMISSION_REQUEST_CODE
        );
    }
}
