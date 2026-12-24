package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.app.UiModeManager;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;

import androidx.annotation.Nullable;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;

/**
 * Helper for Device Theme trigger detection and DualWallpaperService activation.
 *
 * Previously a persistent Foreground Service running in a separate :ws process;
 * now replaced by the system-bound DualWallpaperService (WallpaperService) so
 * DualWallpaper no longer appears in Samsung One UI Active Apps / Task Manager.
 */
public class ThemeTrigger {

    public static void start(Context context) {
        Context appContext = context.getApplicationContext();
        Preferences prefs = new Preferences(appContext);
        if (prefs.isAutomationPaused()) {
            return;
        }
        boolean effectiveDark = prefs.getEffectiveNightMode(appContext);
        new WallpaperUtil(appContext).applyWallpapersAsync(effectiveDark, false, "theme", false, null);
    }

    public static void stop(Context context) {
        // No persistent Foreground Service to stop; DualWallpaperService checks Preferences.isEnabled().
    }

    public static boolean isWallpaperServiceActive(Context context) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(context.getApplicationContext());
            if (wm == null) return false;
            WallpaperInfo info = wm.getWallpaperInfo();
            if (info == null) return false;
            ComponentName expected = new ComponentName(context.getApplicationContext(), DualWallpaperService.class);
            return expected.getPackageName().equals(info.getPackageName())
                    && expected.getClassName().equals(info.getServiceName());
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static Intent createActivateWallpaperIntent(Context context) {
        ComponentName component = new ComponentName(context.getApplicationContext(), DualWallpaperService.class);
        Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        intent.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component);
        if (intent.resolveActivity(context.getPackageManager()) != null) {
            return intent;
        }
        return new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER);
    }

    /**
     * Pure JVM-testable helper resolving OS Night Mode from Configuration.uiMode and
     * UiModeManager.getNightMode().
     *
     * Rules:
     * - UiModeManager.MODE_NIGHT_YES forces Dark Mode system-wide immediately.
     * - UiModeManager.MODE_NIGHT_NO forces Light Mode system-wide UNLESS Battery Saver is active
     *   (on Android/One UI, Battery Saver can force UI_MODE_NIGHT_YES while getNightMode() stays NO).
     * - Scheduled modes (MODE_NIGHT_AUTO / MODE_NIGHT_CUSTOM) and unknown values fall back to
     *   Configuration.uiMode & UI_MODE_NIGHT_MASK.
     */
    public static boolean resolveSystemNightMode(int configUiMode,
                                                 int uiModeManagerNightMode,
                                                 boolean isPowerSaveActive) {
        if (uiModeManagerNightMode == UiModeManager.MODE_NIGHT_YES) {
            return true;
        }
        if (uiModeManagerNightMode == UiModeManager.MODE_NIGHT_NO && !isPowerSaveActive) {
            return false;
        }
        return (configUiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static boolean isNowDark(Context context) {
        return isNowDark(context, null);
    }

    public static boolean isNowDark(Context context, @Nullable Configuration configOverride) {
        if (context == null) {
            return isNowDark(configOverride);
        }
        Context appContext = context.getApplicationContext();
        Configuration config = configOverride != null
                ? configOverride
                : appContext.getResources().getConfiguration();
        int configUiMode = config != null ? config.uiMode : Configuration.UI_MODE_NIGHT_UNDEFINED;

        int managerNightMode = -1;
        try {
            UiModeManager uiModeManager = (UiModeManager) appContext.getSystemService(Context.UI_MODE_SERVICE);
            if (uiModeManager != null) {
                managerNightMode = uiModeManager.getNightMode();
            }
        } catch (RuntimeException ignored) {
        }

        boolean isPowerSave = DeviceUtil.isPowerSaveMode(appContext);
        return resolveSystemNightMode(configUiMode, managerNightMode, isPowerSave);
    }

    public static boolean isNowDark(Configuration configuration) {
        if (configuration == null) return false;
        return (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}