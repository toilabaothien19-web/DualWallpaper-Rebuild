package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.Context;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;

public class TriggerUtil {

    public static void startThemeTrigger(Context context) {
        Context appContext = context.getApplicationContext();
        stopTimeTrigger(appContext);
        ThemeTrigger.start(appContext);
    }

    public static void startTimeTrigger(Context context) {
        Context appContext = context.getApplicationContext();
        stopAll(appContext);
        TimeTrigger.start(appContext);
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
        if (preferences.changeWithTheme()) {
            stopTimeTrigger(appContext);
            ThemeTrigger.start(appContext);
        } else {
            TimeTrigger.scheduleAlarms(appContext);
            boolean desiredDark = TimeTrigger.isNowDark(preferences);
            new WallpaperUtil(appContext).applyWallpapersAsync(desiredDark, false, null);
        }
    }

    public static boolean isLiveWallpaperActive(Context context) {
        return ThemeTrigger.isWallpaperServiceActive(context);
    }

    public static void stopAll(Context context) {
        Context appContext = context.getApplicationContext();
        stopThemeTrigger(appContext);
        stopTimeTrigger(appContext);
    }

    private static void stopThemeTrigger(Context context) {
        ThemeTrigger.stop(context);
    }

    private static void stopTimeTrigger(Context context) {
        TimeTrigger.stop(context);
    }
}
