package de.dlyt.yanndroid.dualwallpaper.ui.fragment;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.DropDownPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.dlyt.yanndroid.dualwallpaper.BuildConfig;
import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;
import de.dlyt.yanndroid.dualwallpaper.ui.activity.MainActivity;
import de.dlyt.yanndroid.dualwallpaper.ui.adapter.ViewPagerAdapter;
import de.dlyt.yanndroid.dualwallpaper.utils.TriggerUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import dev.oneuiproject.oneui.dialog.StartEndTimePickerDialog;
import dev.oneuiproject.oneui.preference.LayoutPreference;
import dev.oneuiproject.oneui.preference.SwitchBarPreference;
import dev.oneuiproject.oneui.preference.internal.PreferenceRelatedCard;
import dev.oneuiproject.oneui.utils.PreferenceUtils;

public class PreferencesFragment extends PreferenceFragmentCompat {

    private static final String TAG = "PreferencesFragment";
    private static final String SAMSUNG_DRESSROOM_PACKAGE = "com.samsung.android.app.dressroom";
    private static final String ANDROID_SETTINGS_PACKAGE = "com.android.settings";
    private static final String SAMSUNG_WALLPAPER_SETTING_ACTION = "com.samsung.intent.action.WALLPAPER_SETTING";
    private static final String SAMSUNG_ANDROID_WALLPAPER_SETTING_ACTION = "com.samsung.android.intent.action.WALLPAPER_SETTING";

    private Context mContext;
    private Preferences mPreferences;
    private WallpaperUtil mWallpaperUtil;
    private ViewPagerAdapter mAdapter;
    private PreferenceRelatedCard mRelativeLinkCard;
    private Preference mLiveWallpaperStatusPreference;
    private Preference mExactAlarmStatusPreference;
    private int mLastOrientation = Configuration.ORIENTATION_UNDEFINED;

    public void initFields(ViewPagerAdapter adapter, WallpaperUtil wallpaperUtil) {
        this.mAdapter = adapter;
        this.mWallpaperUtil = wallpaperUtil;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        mContext = context;
        mPreferences = new Preferences(mContext);
        if (mAdapter == null || mWallpaperUtil == null) {
            if (context instanceof MainActivity) {
                MainActivity activity = (MainActivity) context;
                mWallpaperUtil = activity.getWallpaperUtil();
                mAdapter = activity.getPagerAdapter();
            } else {
                mWallpaperUtil = new WallpaperUtil(context);
                mAdapter = new ViewPagerAdapter(context, mWallpaperUtil);
            }
        }
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.preferences, rootKey);
    }

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        mLastOrientation = getResources().getConfiguration().orientation;

        SwitchBarPreference switchBarPreference = findPreference("service_enabled");
        LayoutPreference previewPreference = findPreference("preview");
        mLiveWallpaperStatusPreference = findPreference("live_wallpaper_status");
        DropDownPreference modePreference = findPreference("service_mode");
        Preference schedulePreference = findPreference("schedule");
        mExactAlarmStatusPreference = findPreference("exact_alarm_status");

        if (switchBarPreference != null) {
            switchBarPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enabled = Boolean.TRUE.equals(newValue);
                if (enabled) {
                    if (mPreferences.changeWithTheme()) {
                        TriggerUtil.startThemeTrigger(mContext);
                        if (!TriggerUtil.isLiveWallpaperActive(mContext)) {
                            promptActivateLiveWallpaper();
                        }
                    } else {
                        TriggerUtil.startTimeTrigger(mContext);
                    }
                } else {
                    TriggerUtil.stopAll(mContext);
                }
                updateStatusPreferences(enabled, mPreferences.changeWithTheme());
                return true;
            });
        }

        if (previewPreference != null) {
            if (mAdapter != null && mWallpaperUtil != null) {
                ViewPager2 viewPager = previewPreference.findViewById(R.id.viewPager);
                if (viewPager != null) {
                    viewPager.seslGetListView().setNestedScrollingEnabled(false);
                    viewPager.setAdapter(mAdapter);
                    viewPager.setOffscreenPageLimit(1);

                    TabLayout tabLayout = previewPreference.findViewById(R.id.tabLayout);
                    if (tabLayout != null) {
                        tabLayout.seslSetSubTabStyle();
                        TypedValue colorPrimaryDark = new TypedValue();
                        mContext.getTheme().resolveAttribute(dev.oneuiproject.oneui.design.R.attr.colorPrimaryDark, colorPrimaryDark, true);
                        tabLayout.seslSetSubTabSelectedIndicatorColor(colorPrimaryDark.data);

                        new TabLayoutMediator(tabLayout, viewPager, (tab, position)
                                -> tab.setText(mAdapter.getTitle(position))).attach();
                    }
                }
            } else {
                getPreferenceScreen().removePreference(previewPreference);
            }
        }

        if (mLiveWallpaperStatusPreference != null) {
            mLiveWallpaperStatusPreference.seslSetSummaryColor(getColoredSummaryColor());
            mLiveWallpaperStatusPreference.setOnPreferenceClickListener(preference -> {
                promptActivateLiveWallpaper();
                return true;
            });
        }

        if (mExactAlarmStatusPreference != null) {
            mExactAlarmStatusPreference.seslSetSummaryColor(getColoredSummaryColor());
            mExactAlarmStatusPreference.setOnPreferenceClickListener(preference -> {
                openExactAlarmSettings();
                return true;
            });
        }

        if (modePreference != null) {
            modePreference.seslSetSummaryColor(getColoredSummaryColor());
            modePreference.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean isThemeMode = Preferences.MODE_THEME.equals(newValue);
                if (schedulePreference != null) {
                    schedulePreference.setVisible(!isThemeMode);
                }
                if (mPreferences.isEnabled()) {
                    if (isThemeMode) {
                        TriggerUtil.startThemeTrigger(mContext);
                        if (!TriggerUtil.isLiveWallpaperActive(mContext)) {
                            promptActivateLiveWallpaper();
                        }
                    } else {
                        TriggerUtil.startTimeTrigger(mContext);
                    }
                }
                updateStatusPreferences(mPreferences.isEnabled(), isThemeMode);
                return true;
            });
        }

        if (schedulePreference != null) {
            schedulePreference.setVisible(!mPreferences.changeWithTheme());
            schedulePreference.seslSetSummaryColor(getColoredSummaryColor());
            schedulePreference.setSummary(getScheduleSummary(mContext, mPreferences.getScheduleStart(), mPreferences.getScheduleEnd()));
            schedulePreference.setOnPreferenceClickListener(preference -> {
                new StartEndTimePickerDialog(mContext,
                        mPreferences.getScheduleStart(),
                        mPreferences.getScheduleEnd(),
                        DateFormat.is24HourFormat(mContext),
                        (startTime, endTime) -> {
                            schedulePreference.setSummary(getScheduleSummary(mContext, startTime, endTime));
                            mPreferences.setScheduleTime(startTime, endTime);
                            if (mPreferences.isEnabled() && !mPreferences.changeWithTheme()) {
                                TriggerUtil.startTimeTrigger(mContext);
                            }
                        }).show();
                return true;
            });
        }

        updateStatusPreferences(mPreferences.isEnabled(), mPreferences.changeWithTheme());
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        view.setBackgroundColor(mContext.getColor(dev.oneuiproject.oneui.design.R.color.oui_background_color));
        getListView().seslSetLastRoundedCorner(false);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (mAdapter != null && newConfig.orientation != mLastOrientation) {
            mLastOrientation = newConfig.orientation;
            mAdapter.notifyDataSetChanged();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateStatusPreferences(mPreferences.isEnabled(), mPreferences.changeWithTheme());
        if (mPreferences.isEnabled()) {
            if (mPreferences.changeWithTheme() && TriggerUtil.isLiveWallpaperActive(mContext)) {
                TriggerUtil.startThemeTrigger(mContext);
            } else if (!mPreferences.changeWithTheme()) {
                TimeTrigger.scheduleAlarms(mContext);
            }
        }
        setRelativeLinkCard();
    }

    private void updateStatusPreferences(boolean enabled, boolean isThemeMode) {
        if (mLiveWallpaperStatusPreference != null) {
            boolean showLivePrompt = enabled && isThemeMode && !TriggerUtil.isLiveWallpaperActive(mContext);
            mLiveWallpaperStatusPreference.setVisible(showLivePrompt);
        }
        if (mExactAlarmStatusPreference != null) {
            boolean showExactAlarmPrompt = enabled
                    && !isThemeMode
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && !TimeTrigger.canScheduleExactAlarms(mContext);
            mExactAlarmStatusPreference.setVisible(showExactAlarmPrompt);
        }
    }

    private void promptActivateLiveWallpaper() {
        safeStartActivityWithFallbacks(
                ThemeTrigger.createActivateWallpaperIntent(mContext),
                new Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
        );
    }

    private void openExactAlarmSettings() {
        List<Intent> candidates = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            candidates.add(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.fromParts("package", mContext.getPackageName(), null)));
            candidates.add(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
        }
        candidates.add(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", mContext.getPackageName(), null)));
        safeStartActivityWithFallbacks(candidates.toArray(new Intent[0]));
    }

    /**
     * Discovers and launches the public Wallpaper & Style Activity directly:
     * 1. Scans exported, unprotected Activities in com.samsung.android.app.dressroom
     * 2. Scans exported, unprotected Wallpaper/DressRoom Activities in com.android.settings
     * 3. Tries Samsung wallpaper setting actions (only if exported & unprotected)
     * 4. Falls back to Settings.ACTION_SETTINGS (with debug Logcat/Toast diagnostics)
     */
    private void openWallpaperAndStyle() {
        if (mContext == null) return;
        PackageManager pm = mContext.getPackageManager();
        if (pm == null) {
            safeStartActivityWithFallbacks(new Intent(Settings.ACTION_SETTINGS));
            return;
        }

        // Step 1: Direct scan of com.samsung.android.app.dressroom
        List<ActivityInfo> dressroomPublic = findPublicActivities(pm, SAMSUNG_DRESSROOM_PACKAGE);
        Collections.sort(dressroomPublic, (a, b) ->
                Integer.compare(scoreDressroomActivity(b.name), scoreDressroomActivity(a.name)));
        if (BuildConfig.DEBUG) {
            logPublicActivities("dressroom", dressroomPublic);
        }
        for (ActivityInfo ai : dressroomPublic) {
            Intent intent = new Intent().setComponent(new ComponentName(SAMSUNG_DRESSROOM_PACKAGE, ai.name));
            if (tryStartActivityDirect(intent)) {
                return;
            }
        }

        // Step 2: Direct scan of com.android.settings for Wallpaper / DressRoom entries (excluding LiveWallpaper)
        List<ActivityInfo> settingsPublic = findPublicActivities(pm, ANDROID_SETTINGS_PACKAGE);
        List<ActivityInfo> settingsWallpaper = new ArrayList<>();
        for (ActivityInfo ai : settingsPublic) {
            String lower = ai.name != null ? ai.name.toLowerCase(Locale.ROOT) : "";
            if (lower.contains("livewallpaper") || lower.contains("livepicker")) {
                continue;
            }
            if (lower.contains("wallpaper") || lower.contains("dressroom")) {
                settingsWallpaper.add(ai);
            }
        }
        Collections.sort(settingsWallpaper, (a, b) ->
                Integer.compare(scoreDressroomActivity(b.name), scoreDressroomActivity(a.name)));
        if (BuildConfig.DEBUG) {
            logPublicActivities("settings-wallpaper", settingsWallpaper);
        }
        for (ActivityInfo ai : settingsWallpaper) {
            Intent intent = new Intent().setComponent(new ComponentName(ANDROID_SETTINGS_PACKAGE, ai.name));
            if (tryStartActivityDirect(intent)) {
                return;
            }
        }

        // Step 3: Remaining Samsung wallpaper setting actions (only if exported && permission == null)
        String[] samsungActions = new String[]{
                SAMSUNG_WALLPAPER_SETTING_ACTION,
                SAMSUNG_ANDROID_WALLPAPER_SETTING_ACTION
        };
        for (String action : samsungActions) {
            Intent actionIntent = new Intent(action);
            ResolveInfo resolved = pm.resolveActivity(actionIntent, 0);
            if (resolved != null && resolved.activityInfo != null) {
                ActivityInfo ai = resolved.activityInfo;
                if (ai.enabled && ai.exported && ai.permission == null && tryStartActivityDirect(actionIntent)) {
                    return;
                }
            }
        }

        // Step 4: Final fallback to system Settings + debug diagnostic notice
        if (BuildConfig.DEBUG && dressroomPublic.isEmpty()) {
            Toast.makeText(mContext,
                    "Debug: dressroom không có Activity công khai nào (0)",
                    Toast.LENGTH_SHORT).show();
        }
        safeStartActivityWithFallbacks(new Intent(Settings.ACTION_SETTINGS));
    }

    private List<ActivityInfo> findPublicActivities(PackageManager pm, String packageName) {
        List<ActivityInfo> result = new ArrayList<>();
        PackageInfo pkgInfo = getPackageInfoWithActivities(pm, packageName);
        if (pkgInfo == null || pkgInfo.activities == null) {
            return result;
        }
        for (ActivityInfo ai : pkgInfo.activities) {
            if (ai != null && ai.name != null && ai.enabled && ai.exported && ai.permission == null) {
                result.add(ai);
            }
        }
        return result;
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private PackageInfo getPackageInfoWithActivities(PackageManager pm, String packageName) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return pm.getPackageInfo(packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES));
            }
            return pm.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    private static int scoreDressroomActivity(@Nullable String activityName) {
        if (activityName == null) return 0;
        String lower = activityName.toLowerCase(Locale.ROOT);
        int score = 0;

        if (lower.contains("wallpapersetting")) score += 120;
        if (lower.contains("dressroom")) score += 110;
        if (lower.contains("main")) score += 100;
        if (lower.contains("style")) score += 90;
        if (lower.contains("home")) score += 80;

        if (lower.contains("preview")) score -= 50;
        if (lower.contains("crop")) score -= 50;
        if (lower.contains("picker")) score -= 50;
        if (lower.contains("lock")) score -= 40;
        if (lower.contains("theme")) score -= 40;
        if (lower.contains("color")) score -= 40;
        if (lower.contains("livewallpaper") || lower.contains("livepicker")) score -= 200;

        return score;
    }

    private static void logPublicActivities(String label, List<ActivityInfo> activities) {
        StringBuilder sb = new StringBuilder();
        sb.append("Public activities [").append(label).append("] (").append(activities.size()).append("): ");
        for (int i = 0; i < activities.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(activities.get(i).name);
        }
        Log.d(TAG, sb.toString());
    }

    private boolean tryStartActivityDirect(Intent intent) {
        if (intent == null || mContext == null) return false;
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
        }
    }

    /**
     * Formats the Dark Mode schedule window using Calendar.HOUR_OF_DAY consistently so both
     * 12-hour and 24-hour locales render AM/PM accurately.
     */
    public static String getScheduleSummary(Context context, int startTime, int endTime) {
        int startHour = Math.max(0, Math.min(23, startTime / 60));
        int startMinute = Math.max(0, Math.min(59, startTime % 60));
        int endHour = Math.max(0, Math.min(23, endTime / 60));
        int endMinute = Math.max(0, Math.min(59, endTime % 60));

        java.text.DateFormat timeFormat = DateFormat.getTimeFormat(context);
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, startHour);
        calendar.set(Calendar.MINUTE, startMinute);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        String formattedStart = timeFormat.format(new Date(calendar.getTimeInMillis()));

        calendar.set(Calendar.HOUR_OF_DAY, endHour);
        calendar.set(Calendar.MINUTE, endMinute);
        String formattedEnd = timeFormat.format(new Date(calendar.getTimeInMillis()));

        StringBuilder sb = new StringBuilder();
        sb.append(formattedStart);
        sb.append(" - ");
        if (startTime >= endTime) {
            sb.append(context.getResources().getString(R.string.preference_time_next_day, formattedEnd));
        } else {
            sb.append(formattedEnd);
        }
        return sb.toString();
    }

    private ColorStateList getColoredSummaryColor() {
        TypedValue colorPrimaryDark = new TypedValue();
        mContext.getTheme().resolveAttribute(dev.oneuiproject.oneui.design.R.attr.colorPrimaryDark, colorPrimaryDark, true);
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_enabled},
                new int[]{-android.R.attr.state_enabled}
        };
        int[] colors = new int[]{
                Color.argb(0xff,
                        Color.red(colorPrimaryDark.data),
                        Color.green(colorPrimaryDark.data),
                        Color.blue(colorPrimaryDark.data)),
                Color.argb(0x4d,
                        Color.red(colorPrimaryDark.data),
                        Color.green(colorPrimaryDark.data),
                        Color.blue(colorPrimaryDark.data))
        };
        return new ColorStateList(states, colors);
    }

    private void setRelativeLinkCard() {
        if (mRelativeLinkCard == null) {
            mRelativeLinkCard = PreferenceUtils.createRelatedCard(mContext);
            mRelativeLinkCard.addButton(
                    mContext.getString(R.string.related_set_live_wallpaper),
                    v -> promptActivateLiveWallpaper()
            );
            mRelativeLinkCard.addButton(
                    mContext.getString(R.string.related_display_settings),
                    v -> safeStartActivityWithFallbacks(new Intent(Settings.ACTION_DISPLAY_SETTINGS))
            );
            mRelativeLinkCard.addButton(
                    mContext.getString(R.string.related_wallpaper_and_style),
                    v -> openWallpaperAndStyle()
            );
            mRelativeLinkCard.addButton(
                    mContext.getString(R.string.related_app_info),
                    v -> safeStartActivityWithFallbacks(new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", mContext.getPackageName(), null)))
            );

            mRelativeLinkCard.show(this);
        }
    }

    private void safeStartActivityWithFallbacks(Intent... intents) {
        if (mContext == null || intents == null || intents.length == 0) return;
        PackageManager pm = mContext.getPackageManager();
        for (Intent intent : intents) {
            if (intent == null) continue;
            if (pm != null && intent.resolveActivity(pm) == null) {
                continue;
            }
            try {
                startActivity(intent);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // Try the next safe fallback candidate
            }
        }
        Toast.makeText(mContext, R.string.error_settings_unavailable, Toast.LENGTH_SHORT).show();
    }
}
