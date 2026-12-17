package de.dlyt.yanndroid.dualwallpaper;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.SunCalculator;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;

public class Preferences {

    public static final String KEY_SERVICE_ENABLED = "service_enabled";
    public static final String KEY_SERVICE_MODE = "service_mode";
    public static final String KEY_SCHEDULE_START = "schedule_start";
    public static final String KEY_SCHEDULE_END = "schedule_end";
    public static final String KEY_SUN_LAT = "sun_lat";
    public static final String KEY_SUN_LON = "sun_lon";
    public static final String KEY_SUN_LOCATION_LABEL = "sun_location_label";
    public static final String KEY_SUNRISE_OFFSET_MIN = "sunrise_offset_min";
    public static final String KEY_SUNSET_OFFSET_MIN = "sunset_offset_min";
    public static final String KEY_APPLY_HOME_ENABLED = "apply_home_enabled";
    public static final String KEY_APPLY_LOCK_ENABLED = "apply_lock_enabled";
    public static final String KEY_WAIT_FOR_SCREEN_OFF = "wait_for_screen_off";
    public static final String KEY_AUTOMATION_PAUSED = "automation_paused";
    public static final String KEY_FOLDABLE_SEPARATE_DISPLAYS = "foldable_separate_displays";
    public static final String KEY_POWER_SAVE_DARK_MODE = "power_save_dark_mode";
    public static final String KEY_STATIC_ONLY_MODE = "static_only_mode";

    public static final String MODE_THEME = "0";
    public static final String MODE_TIME = "1";
    public static final String MODE_SUN = "2";

    public static final String STATUS_SUCCESS = "success";
    public static final String STATUS_WAITING_SCREEN_OFF = "waiting_screen_off";
    public static final String STATUS_PAUSED = "paused";
    public static final String STATUS_SKIPPED = "skipped";
    public static final String STATUS_ERROR = "error";

    public enum ManualModeOverride {
        NONE,
        LIGHT,
        DARK
    }

    public static final String KEY_MANUAL_MODE_OVERRIDE = "manual_mode_override";
    private static final String KEY_LAST_OBSERVED_SYSTEM_NIGHT = "last_observed_system_night_mode";
    private static final String KEY_LAST_APPLIED_NIGHT_MODE = "last_applied_night_mode";
    private static final String KEY_FOLD_COVER_W = "fold_cover_width";
    private static final String KEY_FOLD_COVER_H = "fold_cover_height";
    private static final String KEY_FOLD_MAIN_W = "fold_main_width";
    private static final String KEY_FOLD_MAIN_H = "fold_main_height";
    private static final String KEY_LAST_APPLIED_PREFIX = "last_applied_stamp_";
    private static final String KEY_LAST_APPLIED_DARK_PREFIX = "last_applied_dark_";
    private static final String KEY_PENDING_APPLY = "pending_wallpaper_apply";
    private static final String KEY_PENDING_TARGET_DARK = "pending_target_dark";
    private static final String KEY_PENDING_TRIGGER_SOURCE = "pending_trigger_source";
    private static final String KEY_INCLUDE_PRERELEASES = "update_include_prereleases";
    private static final String KEY_LAST_UPDATE_CHECK_MS = "update_last_check_ms";
    private static final String KEY_IGNORED_UPDATE_TAG = "update_ignored_tag";
    private static final String KEY_CACHED_UPDATE_TAG = "update_cached_tag";
    private static final String KEY_CACHED_UPDATE_URL = "update_cached_url";
    private static final String KEY_CACHED_UPDATE_APK_URL = "update_cached_apk_url";
    private static final String KEY_CACHED_UPDATE_NOTES = "update_cached_notes";
    private static final String KEY_CACHED_UPDATE_PRERELEASE = "update_cached_prerelease";
    private static final String KEY_CACHED_INCLUDE_PRE = "update_cached_include_pre";
    private static final String KEY_DIAG_LAST_TIME_MS = "diag_last_apply_time_ms";
    private static final String KEY_DIAG_LAST_SOURCE = "diag_last_apply_source";
    private static final String KEY_DIAG_LAST_STATUS = "diag_last_apply_status";
    private static final String KEY_DIAG_LAST_DETAIL = "diag_last_apply_detail";

    private final Context mContext;
    private final SharedPreferences mSharedPreferences;

    public Preferences(Context context) {
        this.mContext = context.getApplicationContext();
        this.mSharedPreferences = PreferenceManager.getDefaultSharedPreferences(this.mContext);
    }

    /**
     * Pure JVM-testable resolver computing the effective Light/Dark target:
     * honors manual_mode_override when set to LIGHT or DARK; otherwise follows the trigger target.
     */
    public static boolean resolveEffectiveNightMode(ManualModeOverride override, boolean triggerNightMode) {
        return resolveEffectiveNightMode(override, triggerNightMode, false, false, false);
    }

    /**
     * Pure JVM-testable resolver computing the effective Light/Dark target with Battery Saver priority.
     * Precedence:
     * 1. Active manual_mode_override (LIGHT/DARK) set via App Shortcuts / Modes & Routines.
     * 2. Power Save Dark Mode (when enabled, device is in Battery Saver, and automation is active).
     * 3. Selected trigger (Device Theme, Fixed Schedule, or Sunrise/Sunset).
     */
    public static boolean resolveEffectiveNightMode(ManualModeOverride override,
                                                    boolean triggerNightMode,
                                                    boolean powerSaveDarkEnabled,
                                                    boolean isPowerSaveActive,
                                                    boolean automationPaused) {
        if (override == ManualModeOverride.DARK) {
            return true;
        }
        if (override == ManualModeOverride.LIGHT) {
            return false;
        }
        if (powerSaveDarkEnabled && isPowerSaveActive && !automationPaused) {
            return true;
        }
        return triggerNightMode;
    }

    /**
     * Pure JVM-testable helper determining which Light/Dark profile DualWallpaperService.Engine
     * should display: while a Wait-for-Screen-Off transition is pending on the live Home screen,
     * holds lastAppliedNightMode so the new wallpaper is NEVER drawn prematurely before screen off.
     */
    public static boolean resolveDisplayedNightMode(boolean effectiveNightMode,
                                                    boolean waitForScreenOff,
                                                    boolean pendingApply,
                                                    int lastAppliedNightMode,
                                                    boolean isPreview) {
        if (!isPreview && waitForScreenOff && pendingApply && lastAppliedNightMode >= 0) {
            return lastAppliedNightMode == 1;
        }
        return effectiveNightMode;
    }

    /**
     * Pure JVM-testable helper determining whether an incoming OS Night Mode event represents
     * an actual user/system toggle (which should clear manual_mode_override) versus merely
     * re-observing the same OS Night Mode during a redraw, rotation, or Material You event.
     *
     * @param lastObservedNight -1 if unknown, 0 for Light, 1 for Dark
     * @param currentSystemNight current OS uiMode night state
     */
    public static boolean shouldClearManualOverrideOnSystemNight(int lastObservedNight, boolean currentSystemNight) {
        if (lastObservedNight < 0) {
            return false;
        }
        boolean wasDark = (lastObservedNight == 1);
        return wasDark != currentSystemNight;
    }

    public static String sanitizeServiceMode(String mode) {
        if (MODE_TIME.equals(mode)) return MODE_TIME;
        if (MODE_SUN.equals(mode)) return MODE_SUN;
        return MODE_THEME;
    }

    public boolean isEnabled() {
        return mSharedPreferences.getBoolean(KEY_SERVICE_ENABLED, false);
    }

    public void setEnabled(boolean enabled) {
        mSharedPreferences.edit()
                .putBoolean(KEY_SERVICE_ENABLED, enabled)
                .putBoolean(KEY_AUTOMATION_PAUSED, !enabled)
                .apply();
    }

    public String getServiceMode() {
        return sanitizeServiceMode(mSharedPreferences.getString(KEY_SERVICE_MODE, MODE_THEME));
    }

    public void setServiceMode(String mode) {
        mSharedPreferences.edit().putString(KEY_SERVICE_MODE, sanitizeServiceMode(mode)).apply();
    }

    public boolean changeWithTheme() {
        return MODE_THEME.equals(getServiceMode());
    }

    public boolean isTimeMode() {
        return MODE_TIME.equals(getServiceMode());
    }

    public boolean isSunMode() {
        return MODE_SUN.equals(getServiceMode());
    }

    public boolean isScheduledMode() {
        return !changeWithTheme();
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

    public boolean hasSunLocation() {
        return SunCalculator.isValidCoordinates(getSunLat(), getSunLon());
    }

    public double getSunLat() {
        if (!mSharedPreferences.contains(KEY_SUN_LAT)) {
            return Double.NaN;
        }
        return mSharedPreferences.getFloat(KEY_SUN_LAT, Float.NaN);
    }

    public double getSunLon() {
        if (!mSharedPreferences.contains(KEY_SUN_LON)) {
            return Double.NaN;
        }
        return mSharedPreferences.getFloat(KEY_SUN_LON, Float.NaN);
    }

    public String getSunLocationLabel() {
        return mSharedPreferences.getString(KEY_SUN_LOCATION_LABEL, "");
    }

    public void setSunLocation(double lat, double lon, String label) {
        SharedPreferences.Editor editor = mSharedPreferences.edit();
        if (SunCalculator.isValidCoordinates(lat, lon)) {
            editor.putFloat(KEY_SUN_LAT, (float) lat)
                    .putFloat(KEY_SUN_LON, (float) lon)
                    .putString(KEY_SUN_LOCATION_LABEL, label != null ? label.trim() : "");
        } else {
            editor.remove(KEY_SUN_LAT)
                    .remove(KEY_SUN_LON)
                    .remove(KEY_SUN_LOCATION_LABEL);
        }
        editor.apply();
    }

    public int getSunriseOffsetMin() {
        return SunCalculator.clampOffsetMinutes(mSharedPreferences.getInt(KEY_SUNRISE_OFFSET_MIN, 0));
    }

    public int getSunsetOffsetMin() {
        return SunCalculator.clampOffsetMinutes(mSharedPreferences.getInt(KEY_SUNSET_OFFSET_MIN, 0));
    }

    public void setSunOffsets(int sunriseOffsetMin, int sunsetOffsetMin) {
        mSharedPreferences.edit()
                .putInt(KEY_SUNRISE_OFFSET_MIN, SunCalculator.clampOffsetMinutes(sunriseOffsetMin))
                .putInt(KEY_SUNSET_OFFSET_MIN, SunCalculator.clampOffsetMinutes(sunsetOffsetMin))
                .apply();
    }

    public SunCalculator.SunTimes getTodaySunTimes() {
        return SunCalculator.calculate(
                System.currentTimeMillis(),
                getSunLat(),
                getSunLon(),
                getSunriseOffsetMin(),
                getSunsetOffsetMin(),
                null
        );
    }

    public boolean isApplyHomeEnabled() {
        return mSharedPreferences.getBoolean(KEY_APPLY_HOME_ENABLED, true);
    }

    public void setApplyHomeEnabled(boolean enabled) {
        mSharedPreferences.edit().putBoolean(KEY_APPLY_HOME_ENABLED, enabled).apply();
    }

    public boolean isApplyLockEnabled() {
        return mSharedPreferences.getBoolean(KEY_APPLY_LOCK_ENABLED, true);
    }

    public void setApplyLockEnabled(boolean enabled) {
        mSharedPreferences.edit().putBoolean(KEY_APPLY_LOCK_ENABLED, enabled).apply();
    }

    public boolean isWaitForScreenOff() {
        return mSharedPreferences.getBoolean(KEY_WAIT_FOR_SCREEN_OFF, false);
    }

    public void setWaitForScreenOff(boolean enabled) {
        mSharedPreferences.edit().putBoolean(KEY_WAIT_FOR_SCREEN_OFF, enabled).apply();
    }

    public boolean isPowerSaveDarkMode() {
        return mSharedPreferences.getBoolean(KEY_POWER_SAVE_DARK_MODE, false);
    }

    public void setPowerSaveDarkMode(boolean enabled) {
        mSharedPreferences.edit().putBoolean(KEY_POWER_SAVE_DARK_MODE, enabled).apply();
    }

    public boolean isStaticOnlyMode() {
        return mSharedPreferences.getBoolean(KEY_STATIC_ONLY_MODE, false);
    }

    public void setStaticOnlyMode(boolean enabled) {
        mSharedPreferences.edit().putBoolean(KEY_STATIC_ONLY_MODE, enabled).apply();
    }

    public boolean isAutomationPaused() {
        return !isEnabled();
    }

    public void setAutomationPaused(boolean paused) {
        setEnabled(!paused);
    }

    public boolean isFoldableSeparateDisplays() {
        return mSharedPreferences.getBoolean(KEY_FOLDABLE_SEPARATE_DISPLAYS, false);
    }

    public void setFoldableSeparateDisplays(boolean enabled) {
        mSharedPreferences.edit().putBoolean(KEY_FOLDABLE_SEPARATE_DISPLAYS, enabled).apply();
    }

    public void saveFoldableDisplayDimensions(boolean isCover, int width, int height) {
        if (width <= 0 || height <= 0) return;
        int pW = Math.min(width, height);
        int pH = Math.max(width, height);
        mSharedPreferences.edit()
                .putInt(isCover ? KEY_FOLD_COVER_W : KEY_FOLD_MAIN_W, pW)
                .putInt(isCover ? KEY_FOLD_COVER_H : KEY_FOLD_MAIN_H, pH)
                .apply();
    }

    public int[] getSavedFoldableDisplayDimensions(boolean isCover) {
        int w = mSharedPreferences.getInt(isCover ? KEY_FOLD_COVER_W : KEY_FOLD_MAIN_W, 0);
        int h = mSharedPreferences.getInt(isCover ? KEY_FOLD_COVER_H : KEY_FOLD_MAIN_H, 0);
        return (w > 0 && h > 0) ? new int[]{w, h} : null;
    }

    public ManualModeOverride getManualModeOverride() {
        String raw = mSharedPreferences.getString(KEY_MANUAL_MODE_OVERRIDE, ManualModeOverride.NONE.name());
        if (ManualModeOverride.DARK.name().equals(raw)) {
            return ManualModeOverride.DARK;
        }
        if (ManualModeOverride.LIGHT.name().equals(raw)) {
            return ManualModeOverride.LIGHT;
        }
        return ManualModeOverride.NONE;
    }

    public void setManualModeOverride(ManualModeOverride override, boolean currentSystemNightMode) {
        ManualModeOverride safe = override != null ? override : ManualModeOverride.NONE;
        mSharedPreferences.edit()
                .putString(KEY_MANUAL_MODE_OVERRIDE, safe.name())
                .putInt(KEY_LAST_OBSERVED_SYSTEM_NIGHT, currentSystemNightMode ? 1 : 0)
                .commit();
    }

    public void clearManualModeOverride(boolean currentSystemNightMode) {
        setManualModeOverride(ManualModeOverride.NONE, currentSystemNightMode);
    }

    public void clearManualDarkOverride() {
        mSharedPreferences.edit()
                .putString(KEY_MANUAL_MODE_OVERRIDE, ManualModeOverride.NONE.name())
                .apply();
    }

    public int getLastObservedSystemNightMode() {
        return mSharedPreferences.getInt(KEY_LAST_OBSERVED_SYSTEM_NIGHT, -1);
    }

    public void setLastObservedSystemNightMode(boolean systemNightMode) {
        mSharedPreferences.edit()
                .putInt(KEY_LAST_OBSERVED_SYSTEM_NIGHT, systemNightMode ? 1 : 0)
                .apply();
    }

    /**
     * Reconciles a system Night Mode observation: clears manual_mode_override ONLY when the OS
     * actually changed its Night Mode compared to last_observed_system_night_mode.
     *
     * @return true if the OS Night Mode genuinely changed from the previously recorded state.
     */
    public boolean onSystemNightModeObserved(boolean currentSystemNightMode) {
        int last = getLastObservedSystemNightMode();
        boolean changed = shouldClearManualOverrideOnSystemNight(last, currentSystemNightMode);
        SharedPreferences.Editor editor = mSharedPreferences.edit()
                .putInt(KEY_LAST_OBSERVED_SYSTEM_NIGHT, currentSystemNightMode ? 1 : 0);
        if (changed) {
            editor.putString(KEY_MANUAL_MODE_OVERRIDE, ManualModeOverride.NONE.name());
        }
        editor.apply();
        return changed;
    }

    public boolean hasManualModeOverride() {
        return getManualModeOverride() != ManualModeOverride.NONE;
    }

    public Boolean getManualDarkOverride() {
        ManualModeOverride mode = getManualModeOverride();
        if (mode == ManualModeOverride.DARK) return Boolean.TRUE;
        if (mode == ManualModeOverride.LIGHT) return Boolean.FALSE;
        return null;
    }

    public int getLastAppliedNightMode() {
        return mSharedPreferences.getInt(KEY_LAST_APPLIED_NIGHT_MODE, -1);
    }

    public void setLastAppliedNightMode(boolean darkMode) {
        mSharedPreferences.edit().putInt(KEY_LAST_APPLIED_NIGHT_MODE, darkMode ? 1 : 0).apply();
    }

    public boolean isPendingApply() {
        return mSharedPreferences.getBoolean(KEY_PENDING_APPLY, false);
    }

    public void setPendingApply(boolean pending) {
        SharedPreferences.Editor editor = mSharedPreferences.edit().putBoolean(KEY_PENDING_APPLY, pending);
        if (!pending) {
            editor.remove(KEY_PENDING_TARGET_DARK).remove(KEY_PENDING_TRIGGER_SOURCE);
        }
        editor.commit();
    }

    public void setPendingScreenOffApply(boolean targetDark, String source) {
        mSharedPreferences.edit()
                .putBoolean(KEY_PENDING_APPLY, true)
                .putInt(KEY_PENDING_TARGET_DARK, targetDark ? 1 : 0)
                .putString(KEY_PENDING_TRIGGER_SOURCE, source != null ? source : "")
                .commit();
    }

    public int getPendingTargetDark() {
        return mSharedPreferences.getInt(KEY_PENDING_TARGET_DARK, -1);
    }

    public String getPendingTriggerSource() {
        return mSharedPreferences.getString(KEY_PENDING_TRIGGER_SOURCE, "");
    }

    public void recordApplyEvent(String source, String status, String detail) {
        mSharedPreferences.edit()
                .putLong(KEY_DIAG_LAST_TIME_MS, System.currentTimeMillis())
                .putString(KEY_DIAG_LAST_SOURCE, source != null ? source : "")
                .putString(KEY_DIAG_LAST_STATUS, status != null ? status : "")
                .putString(KEY_DIAG_LAST_DETAIL, detail != null ? detail : "")
                .apply();
    }

    public long getLastApplyTimeMs() {
        return mSharedPreferences.getLong(KEY_DIAG_LAST_TIME_MS, 0L);
    }

    public String getLastApplySource() {
        return mSharedPreferences.getString(KEY_DIAG_LAST_SOURCE, "");
    }

    public String getLastApplyStatus() {
        return mSharedPreferences.getString(KEY_DIAG_LAST_STATUS, "");
    }

    public String getLastApplyDetail() {
        return mSharedPreferences.getString(KEY_DIAG_LAST_DETAIL, "");
    }

    public boolean isIncludePrereleases() {
        return mSharedPreferences.getBoolean(KEY_INCLUDE_PRERELEASES, true);
    }

    public void setIncludePrereleases(boolean include) {
        mSharedPreferences.edit().putBoolean(KEY_INCLUDE_PRERELEASES, include).apply();
    }

    public long getLastUpdateCheckMs() {
        return mSharedPreferences.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L);
    }

    public String getIgnoredUpdateTag() {
        return mSharedPreferences.getString(KEY_IGNORED_UPDATE_TAG, "");
    }

    public void setIgnoredUpdateTag(String tag) {
        mSharedPreferences.edit()
                .putString(KEY_IGNORED_UPDATE_TAG, tag != null ? tag.trim() : "")
                .apply();
    }

    public boolean isUpdateCacheMatchingPref(boolean includePrereleases) {
        return mSharedPreferences.getBoolean(KEY_CACHED_INCLUDE_PRE, !includePrereleases) == includePrereleases;
    }

    public void saveUpdateCheckCache(long timestampMs, boolean includePrereleases,
                                     String tag, String htmlUrl, String apkUrl,
                                     String notes, boolean isPrerelease) {
        SharedPreferences.Editor editor = mSharedPreferences.edit()
                .putLong(KEY_LAST_UPDATE_CHECK_MS, timestampMs)
                .putBoolean(KEY_CACHED_INCLUDE_PRE, includePrereleases);
        if (tag != null && !tag.isEmpty()) {
            editor.putString(KEY_CACHED_UPDATE_TAG, tag)
                    .putString(KEY_CACHED_UPDATE_URL, htmlUrl != null ? htmlUrl : "")
                    .putString(KEY_CACHED_UPDATE_APK_URL, apkUrl != null ? apkUrl : "")
                    .putString(KEY_CACHED_UPDATE_NOTES, notes != null ? notes : "")
                    .putBoolean(KEY_CACHED_UPDATE_PRERELEASE, isPrerelease);
        } else {
            editor.remove(KEY_CACHED_UPDATE_TAG)
                    .remove(KEY_CACHED_UPDATE_URL)
                    .remove(KEY_CACHED_UPDATE_APK_URL)
                    .remove(KEY_CACHED_UPDATE_NOTES)
                    .remove(KEY_CACHED_UPDATE_PRERELEASE);
        }
        editor.apply();
    }

    public String getCachedUpdateTag() {
        return mSharedPreferences.getString(KEY_CACHED_UPDATE_TAG, "");
    }

    public String getCachedUpdateUrl() {
        return mSharedPreferences.getString(KEY_CACHED_UPDATE_URL, "");
    }

    public String getCachedUpdateApkUrl() {
        return mSharedPreferences.getString(KEY_CACHED_UPDATE_APK_URL, "");
    }

    public String getCachedUpdateNotes() {
        return mSharedPreferences.getString(KEY_CACHED_UPDATE_NOTES, "");
    }

    public boolean getCachedUpdatePrerelease() {
        return mSharedPreferences.getBoolean(KEY_CACHED_UPDATE_PRERELEASE, false);
    }

    /**
     * Unified single source of truth for the active Light/Dark wallpaper state across
     * DualWallpaperService, WallpaperUtil, ThemeTrigger, TimeTrigger, and App Shortcuts.
     * Prioritizes manual_mode_override (LIGHT/DARK) when active; otherwise uses Device Theme or Schedule.
     */
    public boolean getEffectiveNightMode(Context context) {
        boolean triggerDark = changeWithTheme()
                ? ThemeTrigger.isNowDark(context.getResources().getConfiguration())
                : TimeTrigger.isNowDark(this);
        return resolveEffectiveNightMode(
                getManualModeOverride(),
                triggerDark,
                isPowerSaveDarkMode(),
                DeviceUtil.isPowerSaveMode(context),
                isAutomationPaused()
        );
    }

    /**
     * Returns whether Dark Mode wallpaper should currently be active according to the selected trigger
     * and any active manual_mode_override.
     */
    public boolean isDesiredDarkMode(Context context) {
        return getEffectiveNightMode(context);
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
