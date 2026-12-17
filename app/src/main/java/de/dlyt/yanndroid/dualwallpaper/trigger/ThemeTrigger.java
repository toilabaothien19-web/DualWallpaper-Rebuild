package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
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
        boolean isDark = prefs.getEffectiveNightMode(appContext);
        if (isWallpaperServiceActive(appContext)) {
            if (prefs.isApplyHomeEnabled()) {
                DualWallpaperService.requestRefresh(appContext);
            }
            if (prefs.isApplyLockEnabled()) {
                new WallpaperUtil(appContext).applyLockWallpaperAsync(isDark, false, "theme", false, null);
            }
        } else {
            // Apply static wallpapers once for the current effective mode until DualWallpaperService is active.
            new WallpaperUtil(appContext).applyWallpapersAsync(isDark, false, "theme", false, null);
        }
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

    public static boolean isNowDark(Context context) {
        return isNowDark(context.getResources().getConfiguration());
    }

    public static boolean isNowDark(Configuration configuration) {
        if (configuration == null) return false;
        return (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}