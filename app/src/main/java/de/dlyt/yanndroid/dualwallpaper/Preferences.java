package de.dlyt.yanndroid.dualwallpaper;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;

public class Preferences {

    public static final String KEY_SERVICE_ENABLED = "service_enabled";
    public static final String KEY_SERVICE_MODE = "service_mode";
    public static final String KEY_SCHEDULE_START = "schedule_start";
    public static final String KEY_SCHEDULE_END = "schedule_end";

    public static final String MODE_THEME = "0";
    public static final String MODE_TIME = "1";

    private static final String KEY_LAST_APPLIED_PREFIX = "last_applied_stamp_";
    private static final String KEY_LAST_APPLIED_DARK_PREFIX = "last_applied_dark_";
    private static final String KEY_PENDING_APPLY = "pending_wallpaper_apply";
    private static final String KEY_INCLUDE_PRERELEASES = "update_include_prereleases";

    private final Context mContext;
    private final SharedPreferences mSharedPreferences;

    public Preferences(Context context) {
        this.mContext = context.getApplicationContext();
        this.mSharedPreferences = PreferenceManager.getDefaultSharedPreferences(this.mContext);
    }

    public boolean isEnabled() {
        return mSharedPreferences.getBoolean(KEY_SERVICE_ENABLED, false);
    }

    public void setEnabled(boolean enabled) {
        mSharedPreferences.edit().putBoolean(KEY_SERVICE_ENABLED, enabled).apply();
    }

    public boolean changeWithTheme() {
        String mode = mSharedPreferences.getString(KEY_SERVICE_MODE, MODE_THEME);
        return MODE_THEME.equals(mode);
    }

    public int getScheduleStart() {
        return mSharedPreferences.getInt(KEY_SCHEDULE_START, 1140);
    }

    public int getScheduleEnd() {
        return mSharedPreferences.getInt(KEY_SCHEDULE_END, 420);
    }

    public void setScheduleTime(int startTime, int endTime) {
        mSharedPreferences.edit()
                .putInt(KEY_SCHEDULE_START, startTime)
                .putInt(KEY_SCHEDULE_END, endTime)
                .apply();
    }

    public boolean isPendingApply() {
        return mSharedPreferences.getBoolean(KEY_PENDING_APPLY, false);
    }

    public void setPendingApply(boolean pending) {
        mSharedPreferences.edit().putBoolean(KEY_PENDING_APPLY, pending).apply();
    }

    public boolean isIncludePrereleases() {
        return mSharedPreferences.getBoolean(KEY_INCLUDE_PRERELEASES, true);
    }

    public void setIncludePrereleases(boolean include) {
        mSharedPreferences.edit().putBoolean(KEY_INCLUDE_PRERELEASES, include).apply();
    }

    /**
     * Returns whether Dark Mode wallpaper should currently be active according to the selected trigger.
     */
    public boolean isDesiredDarkMode(Context context) {
        if (changeWithTheme()) {
            return ThemeTrigger.isNowDark(context.getResources().getConfiguration());
        } else {
            return TimeTrigger.isNowDark(this);
        }
    }

    /**
     * Checks whether the exact wallpaper file (identified by target screen, dark state, and file timestamp)
     * was already applied, preventing redundant WallpaperManager calls and Material You reload loops.
     */
    public boolean isAlreadyApplied(WallpaperType type, boolean darkMode, long fileLastModified) {
        String slot = type.home ? "home" : "lock";
        long lastStamp = mSharedPreferences.getLong(KEY_LAST_APPLIED_PREFIX + slot, -1L);
        int lastDark = mSharedPreferences.getInt(KEY_LAST_APPLIED_DARK_PREFIX + slot, -1);
        return lastStamp == fileLastModified && lastDark == (darkMode ? 1 : 0);
    }

    public void markApplied(WallpaperType type, boolean darkMode, long fileLastModified) {
        String slot = type.home ? "home" : "lock";
        mSharedPreferences.edit()
                .putLong(KEY_LAST_APPLIED_PREFIX + slot, fileLastModified)
                .putInt(KEY_LAST_APPLIED_DARK_PREFIX + slot, darkMode ? 1 : 0)
                .putBoolean(KEY_PENDING_APPLY, false)
                .apply();
    }

    public void clearAppliedState(boolean home) {
        String slot = home ? "home" : "lock";
        mSharedPreferences.edit()
                .remove(KEY_LAST_APPLIED_PREFIX + slot)
                .remove(KEY_LAST_APPLIED_DARK_PREFIX + slot)
                .apply();
    }

    public void clearAllAppliedState() {
        mSharedPreferences.edit()
                .remove(KEY_LAST_APPLIED_PREFIX + "home")
                .remove(KEY_LAST_APPLIED_DARK_PREFIX + "home")
                .remove(KEY_LAST_APPLIED_PREFIX + "lock")
                .remove(KEY_LAST_APPLIED_DARK_PREFIX + "lock")
                .apply();
    }
}
