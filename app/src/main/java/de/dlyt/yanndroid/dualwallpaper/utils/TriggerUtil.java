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
     * for manual sync / diagnostics / shortcut Re-apply, clearing any earlier manual_mode_override.
     */
    public static void applyNow(Context context, String source) {
        applyNow(context, source, null);
    }

    public static void applyNow(Context context, String source, Runnable onComplete) {
        Context appContext = context.getApplicationContext();
        ScreenOffQueue.cancel(appContext);
        Preferences preferences = new Preferences(appContext);
        boolean currentSystemNight = ThemeTrigger.isNowDark(appContext);
        preferences.clearManualModeOverride(currentSystemNight);
        preferences.clearAllAppliedState();
        boolean effectiveDark = preferences.getEffectiveNightMode(appContext);
        new WallpaperUtil(appContext).applyWallpapersAsync(effectiveDark, true, source, true, onComplete);
    }

    /**
     * Immediately applies a specific Light or Dark wallpaper profile (used by App Shortcuts and
     * Samsung Modes & Routines), cancelling any pending screen-off queue and persisting
     * manual_mode_override alongside the current OS Night Mode baseline.
     */
    public static void applyForcedProfile(Context context, boolean darkMode, String source) {
        applyForcedProfile(context, darkMode, source, null);
    }

    public static void applyForcedProfile(Context context, boolean darkMode, String source, Runnable onComplete) {
        Context appContext = context.getApplicationContext();
        ScreenOffQueue.cancel(appContext);
        Preferences preferences = new Preferences(appContext);
        boolean currentSystemNight = ThemeTrigger.isNowDark(appContext);
        preferences.setManualModeOverride(
                darkMode ? Preferences.ManualModeOverride.DARK : Preferences.ManualModeOverride.LIGHT,
                currentSystemNight);
        preferences.clearAllAppliedState();
        new WallpaperUtil(appContext).applyWallpapersAsync(darkMode, true, source, true, () -> {
            DualWallpaperTileService.requestUpdate(appContext);
            if (onComplete != null) {
                onComplete.run();
            }
        });
    }

    /**
     * Idempotent startup synchronization called from MainActivity.onCreate().
     * Ensures scheduled alarms and any pending screen-off queue stay consistent without
     * redundantly re-applying already active wallpapers.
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
        if (preferences.isPendingApply()) {
            ScreenOffQueue.recoverIfPending(appContext);
        }
        if (preferences.changeWithTheme()) {
            stopTimeTrigger(appContext);
            if (!preferences.isPendingApply()) {
                ThemeTrigger.start(appContext);
            }
        } else {
            TimeTrigger.scheduleAlarms(appContext);
            if (!preferences.isPendingApply()) {
                boolean desiredDark = preferences.getEffectiveNightMode(appContext);
                String source = preferences.isSunMode() ? "sun" : "time";
                new WallpaperUtil(appContext).applyWallpapersAsync(desiredDark, false, source, false, null);
            }
        }
        DualWallpaperTileService.requestUpdate(appContext);
    }

    /**
     * Synchronizes scheduled alarms (or cancels them in Device Theme mode) without queuing an extra
     * automatic apply, intended to precede an immediate manual applyNow() call.
     */
    public static void syncSchedulesOnly(Context context) {
        Context appContext = context.getApplicationContext();
        Preferences preferences = new Preferences(appContext);
        if (!preferences.isEnabled()) {
            stopAll(appContext);
            return;
        }
        if (preferences.changeWithTheme()) {
            stopTimeTrigger(appContext);
        } else {
            TimeTrigger.scheduleAlarms(appContext);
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
