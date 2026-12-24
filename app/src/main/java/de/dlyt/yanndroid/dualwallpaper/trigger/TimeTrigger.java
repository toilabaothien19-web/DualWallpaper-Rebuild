package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.util.Calendar;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.utils.SunCalculator;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;

public class TimeTrigger extends BroadcastReceiver {

    private static final String TAG = "TimeTrigger";

    public static final String ACTION_SET_NIGHT = "de.dlyt.yanndroid.dualwallpaper.SET_NIGHT";
    public static final String ACTION_SET_DAY = "de.dlyt.yanndroid.dualwallpaper.SET_DAY";

    private static final int REQUEST_CODE_NIGHT = 2001;
    private static final int REQUEST_CODE_DAY = 2002;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        if (!ACTION_SET_NIGHT.equals(action) && !ACTION_SET_DAY.equals(action)) {
            return;
        }

        Context appContext = context.getApplicationContext();
        Preferences preferences = new Preferences(appContext);
        if (!preferences.isEnabled() || preferences.changeWithTheme()) {
            stop(appContext);
            return;
        }

        // Reaching a new scheduled or Sunrise/Sunset boundary clears any earlier manual override
        // and recalculates + reschedules the next transition alarm.
        preferences.clearManualModeOverride(ThemeTrigger.isNowDark(appContext));
        scheduleAlarms(appContext);

        boolean targetDark = ACTION_SET_NIGHT.equals(action);
        // Honor Battery Saver Dark override when active even on a Sunrise / Day boundary.
        boolean effectiveDark = preferences.isPowerSaveDarkMode() && !preferences.isAutomationPaused()
                ? preferences.getEffectiveNightMode(appContext)
                : targetDark;
        String source = preferences.isSunMode() ? "sun" : "time";
        PendingResult pendingResult = goAsync();
        new WallpaperUtil(appContext).applyWallpapersAsync(effectiveDark, false, source, false, () -> {
            try {
                pendingResult.finish();
            } catch (IllegalStateException ignored) {
            }
        });
    }

    public static void start(Context context) {
        Context appContext = context.getApplicationContext();
        scheduleAlarms(appContext);
        Preferences preferences = new Preferences(appContext);
        String source = preferences.isSunMode() ? "sun" : "time";
        new WallpaperUtil(appContext).applyWallpapersAsync(
                preferences.getEffectiveNightMode(appContext), false, source, false, null);
    }

    /**
     * Schedules both next Night (fixed start / Sunset) and next Day (fixed end / Sunrise)
     * transition alarms without redundantly re-applying wallpapers that are already active.
     */
    public static void scheduleAlarms(Context context) {
        Context appContext = context.getApplicationContext();
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        Preferences preferences = new Preferences(appContext);
        long now = System.currentTimeMillis();
        long nextNight;
        long nextDay;

        if (preferences.isSunMode()) {
            double lat = preferences.getSunLat();
            double lon = preferences.getSunLon();
            int riseOffset = preferences.getSunriseOffsetMin();
            int setOffset = preferences.getSunsetOffsetMin();
            nextNight = SunCalculator.computeNextSunEventMillis(now, true, lat, lon, riseOffset, setOffset, null);
            nextDay = SunCalculator.computeNextSunEventMillis(now, false, lat, lon, riseOffset, setOffset, null);
        } else {
            nextNight = getNextTimeMillis(now, preferences.getScheduleStart());
            nextDay = getNextTimeMillis(now, preferences.getScheduleEnd());
        }

        scheduleSingleAlarm(alarmManager, nextNight, getTriggerIntent(appContext, true));
        scheduleSingleAlarm(alarmManager, nextDay, getTriggerIntent(appContext, false));
    }

    public static boolean canScheduleExactAlarms(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        AlarmManager alarmManager = (AlarmManager) context.getApplicationContext().getSystemService(Context.ALARM_SERVICE);
        return alarmManager != null && alarmManager.canScheduleExactAlarms();
    }

    private static void scheduleSingleAlarm(AlarmManager alarmManager, long triggerAtMillis, PendingIntent pendingIntent) {
        boolean canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms();
        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Exact alarm permission unavailable; falling back to inexact idle-allowed alarm", e);
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
        }
    }

    public static void stop(Context context) {
        Context appContext = context.getApplicationContext();
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;
        alarmManager.cancel(getTriggerIntent(appContext, true));
        alarmManager.cancel(getTriggerIntent(appContext, false));
    }

    public static boolean isNowDark(Preferences preferences) {
        Calendar calendar = Calendar.getInstance();
        int timeOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE);
        if (preferences.isSunMode()) {
            SunCalculator.SunTimes sun = preferences.getTodaySunTimes();
            return isTimeInDarkRange(timeOfDay, sun.sunsetMinutes, sun.sunriseMinutes);
        }
        return isTimeInDarkRange(timeOfDay, preferences.getScheduleStart(), preferences.getScheduleEnd());
    }

    /**
     * Evaluates whether timeOfDay (minutes since midnight, 0..1439) falls inside the half-open
     * dark interval [startTime, endTime). Supports both same-day and midnight-wrapping schedules.
     */
    public static boolean isTimeInDarkRange(int timeOfDay, int startTime, int endTime) {
        if (startTime == endTime) {
            return false;
        }
        if (startTime < endTime) {
            return timeOfDay >= startTime && timeOfDay < endTime;
        } else {
            return timeOfDay >= startTime || timeOfDay < endTime;
        }
    }

    /**
     * Computes the next future epoch timestamp matching the given minute-of-day (0..1439).
     */
    public static long getNextTimeMillis(long nowMillis, int minutesOfDay) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(nowMillis);
        calendar.set(Calendar.HOUR_OF_DAY, minutesOfDay / 60);
        calendar.set(Calendar.MINUTE, minutesOfDay % 60);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        if (calendar.getTimeInMillis() <= nowMillis) {
            calendar.add(Calendar.DATE, 1);
        }
        return calendar.getTimeInMillis();
    }

    private static PendingIntent getTriggerIntent(Context context, boolean night) {
        Intent intent = new Intent(context, TimeTrigger.class);
        intent.setAction(night ? ACTION_SET_NIGHT : ACTION_SET_DAY);
        int requestCode = night ? REQUEST_CODE_NIGHT : REQUEST_CODE_DAY;
        return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}