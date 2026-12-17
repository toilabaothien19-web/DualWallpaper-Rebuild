package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.Context;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperTileService;
import de.dlyt.yanndroid.dualwallpaper.trigger.ScreenOffQueue;
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;

public class TriggerUtil {

    public static void startThemeTrigger(Context context) {
        Context appContext = context.getApplicationContext();
        stopTimeTrigger(appContext);
        ThemeTrigger.start(appContext);
        DualWallpaperTileService.requestUpdate(appContext);
    }

    public static void startTimeTrigger(Context context) {
        Context appContext = context.getApplicationContext();
        stopAll(appContext);
        TimeTrigger.start(appContext);
        DualWallpaperTileService.requestUpdate(appContext);
    }

    /**
     * Immediately applies the active wallpaper profile (bypassing Pause and Wait-for-Screen-Off)
     * for manual sync / diagnostics verification, clearing any earlier manual Routine override.
     */
    public static void applyNow(Context context, String source) {
        Context appContext = context.getApplicationContext();
        Preferences preferences = new Preferences(appContext);
        preferences.clearManualDarkOverride();
        boolean desiredDark = preferences.isDesiredDarkMode(appContext);
        new WallpaperUtil(appContext).applyWallpapersAsync(desiredDark, true, source, true, null);
    }

    /**
     * Immediately applies a specific Light or Dark wallpaper profile (used by Samsung Modes &
     * Routines App Shortcuts), working seamlessly with both DualWallpaperService and static
     * WallpaperManager without being blocked by ThemeTrigger.
     */
    public static void applyForcedProfile(Context context, boolean darkMode, String source) {
        Context appContext = context.getApplicationContext();
        Preferences preferences = new Preferences(appContext);
        preferences.setManualDarkOverride(darkMode);
        preferences.clearAllAppliedState();
        new WallpaperUtil(appContext).applyWallpapersAsync(darkMode, true, source, true, null);
        DualWallpaperTileService.requestUpdate(appContext);
    }

    /**
     * Idempotent startup synchronization called from MainActivity.onCreate().
     * Ensures scheduled alarms are registered without redundantly re-applying already active
     * wallpapers (preventing Android 12+ Material You Activity reload loops).
     */
    public static void ensureTriggersSynced(Context context) {
        Context appContext = context.getApplicationContext();
        Preferences preferences = new Preferences(appContext);
        if (!preferences.isEnabled()) {
            stopAll(appContext);
            return;
        }
        if (preferences.isAutomationPaused()) {
            ScreenOffQueue.cancel(appContext);
            if (!preferences.changeWithTheme()) {
                TimeTrigger.scheduleAlarms(appContext);
            }
            DualWallpaperTileService.requestUpdate(appContext);
            return;
        }
        if (preferences.changeWithTheme()) {
            stopTimeTrigger(appContext);
            ThemeTrigger.start(appContext);
        } else {
            TimeTrigger.scheduleAlarms(appContext);
            boolean desiredDark = TimeTrigger.isNowDark(preferences);
            new WallpaperUtil(appContext).applyWallpapersAsync(desiredDark, false, "time", false, null);
        }
        DualWallpaperTileService.requestUpdate(appContext);
    }

    public static boolean isLiveWallpaperActive(Context context) {
        return ThemeTrigger.isWallpaperServiceActive(context);
    }

    public static void stopAll(Context context) {
        Context appContext = context.getApplicationContext();
        ScreenOffQueue.cancel(appContext);
        stopThemeTrigger(appContext);
        stopTimeTrigger(appContext);
        DualWallpaperTileService.requestUpdate(appContext);
    }

    private static void stopThemeTrigger(Context context) {
        ThemeTrigger.stop(context);
    }

    private static void stopTimeTrigger(Context context) {
        TimeTrigger.stop(context);
    }
}
