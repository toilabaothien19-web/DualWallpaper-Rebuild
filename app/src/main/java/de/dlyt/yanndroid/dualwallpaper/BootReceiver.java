package de.dlyt.yanndroid.dualwallpaper;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.UserManager;

import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperService;
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;

public class BootReceiver extends BroadcastReceiver {

    private static final String ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON";
    private static final String ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        if (!isSupportedAction(action)) {
            return;
        }

        Context appContext = context.getApplicationContext();
        UserManager userManager = (UserManager) appContext.getSystemService(Context.USER_SERVICE);
        if (userManager != null && !userManager.isUserUnlocked()) {
            // Credential-encrypted SharedPreferences are not accessible prior to user unlock.
            return;
        }

        Preferences preferences = new Preferences(appContext);
        if (!preferences.isEnabled()) {
            return;
        }

        PendingResult pendingResult = goAsync();
        Runnable finish = () -> {
            try {
                pendingResult.finish();
            } catch (IllegalStateException ignored) {
            }
        };

        if (preferences.isAutomationPaused()) {
            if (!preferences.changeWithTheme()) {
                TimeTrigger.scheduleAlarms(appContext);
            }
            preferences.recordApplyEvent("boot", Preferences.STATUS_PAUSED, "");
            finish.run();
            return;
        }

        boolean forceApply = preferences.isPendingApply() || Intent.ACTION_USER_UNLOCKED.equals(action);

        if (preferences.changeWithTheme()) {
            // DualWallpaperService is automatically bound by WallpaperManagerService on boot;
            // never launch a Foreground Service from BootReceiver.
            boolean isDark = preferences.getEffectiveNightMode(appContext);
            if (ThemeTrigger.isWallpaperServiceActive(appContext)) {
                if (preferences.isApplyHomeEnabled()) {
                    DualWallpaperService.requestRefresh(appContext);
                }
                new WallpaperUtil(appContext).applyLockWallpaperAsync(isDark, forceApply, "boot", false, finish);
            } else {
                new WallpaperUtil(appContext).applyWallpapersAsync(isDark, forceApply, "boot", false, finish);
            }
        } else {
            TimeTrigger.scheduleAlarms(appContext);
            boolean isDark = preferences.getEffectiveNightMode(appContext);
            new WallpaperUtil(appContext).applyWallpapersAsync(isDark, forceApply, "boot", false, finish);
        }
    }

    private static boolean isSupportedAction(String action) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || ACTION_QUICKBOOT_POWERON.equals(action)
                || ACTION_HTC_QUICKBOOT_POWERON.equals(action)) {
            return true;
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action);
    }
}
