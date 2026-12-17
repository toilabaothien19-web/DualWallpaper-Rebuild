package de.dlyt.yanndroid.dualwallpaper.utils;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import android.view.WindowMetrics;

import androidx.core.app.ActivityCompat;

public class DeviceUtil {

    public static final int STORAGE_PERMISSION_REQUEST_CODE = 1001;

    private static final int FALLBACK_WIDTH = 1080;
    private static final int FALLBACK_HEIGHT = 2400;

    @SuppressWarnings("deprecation")
    public static Point getDisplaySize(Context context) {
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
     * Returns the portrait-oriented screen dimensions (smaller dimension as width, larger as height)
     * for consistent wallpaper target sizing even if the user interacts while rotated.
     */
    public static Point getPortraitDisplaySize(Context context) {
        Point size = getDisplaySize(context);
        return new Point(Math.min(size.x, size.y), Math.max(size.x, size.y));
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
