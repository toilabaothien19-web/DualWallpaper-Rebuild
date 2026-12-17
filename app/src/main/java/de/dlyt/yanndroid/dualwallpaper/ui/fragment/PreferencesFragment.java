package de.dlyt.yanndroid.dualwallpaper.ui.fragment;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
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
import android.util.TypedValue;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.preference.DropDownPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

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

    private static final String SAMSUNG_DRESSROOM_PACKAGE = "com.samsung.android.app.dressroom";
    private static final String SAMSUNG_WALLPAPER_SETTING_ACTION = "com.samsung.intent.action.WALLPAPER_SETTING";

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
     * Opens system Wallpaper & Style across Samsung One UI 4–8+ and non-Samsung Android devices
     * without ever misrouting to the Live Wallpaper Picker (livepicker).
     *
     * Priority order:
     * 1. ACTION_SET_WALLPAPER explicitly targeting com.samsung.android.app.dressroom
     * 2. Query ACTION_SET_WALLPAPER activities matching dressroom / themecenter / android.settings
     *    (strictly excluding livepicker and our own package) and launch directly by ComponentName
     * 3. Legacy Samsung action com.samsung.intent.action.WALLPAPER_SETTING
     * 4. Non-Samsung fallback: chooser for ACTION_SET_WALLPAPER only if a non-livepicker handler
     *    exists (excluding livepicker components), otherwise Settings.ACTION_DISPLAY_SETTINGS.
     */
    private void openWallpaperAndStyle() {
        if (mContext == null) return;
        PackageManager pm = mContext.getPackageManager();
        String selfPkg = mContext.getPackageName();

        // Step 1: Direct ACTION_SET_WALLPAPER targeting Samsung Wallpaper & Style (dressroom)
        Intent dressroomIntent = new Intent(Intent.ACTION_SET_WALLPAPER)
                .setPackage(SAMSUNG_DRESSROOM_PACKAGE);
        if (tryStartResolvedActivity(pm, dressroomIntent)) {
            return;
        }

        // Step 2: Query ACTION_SET_WALLPAPER and pick dressroom / themecenter / android.settings
        Intent baseSetWallpaper = new Intent(Intent.ACTION_SET_WALLPAPER);
        List<ResolveInfo> resolved = pm != null ? pm.queryIntentActivities(baseSetWallpaper, 0) : null;
        if (resolved != null && !resolved.isEmpty()) {
            String[] preferredKeywords = new String[]{"dressroom", "themecenter", "android.settings"};
            for (String keyword : preferredKeywords) {
                for (ResolveInfo info : resolved) {
                    if (info == null || info.activityInfo == null) continue;
                    ActivityInfo ai = info.activityInfo;
                    String pkg = ai.packageName;
                    if (pkg == null || pkg.equals(selfPkg)) continue;
                    String pkgLower = pkg.toLowerCase(Locale.ROOT);
                    if (pkgLower.contains("livepicker")) continue;
                    if (pkgLower.contains(keyword)) {
                        Intent explicit = new Intent(Intent.ACTION_SET_WALLPAPER)
                                .setComponent(new ComponentName(pkg, ai.name));
                        if (tryStartActivityDirect(explicit)) {
                            return;
                        }
                    }
                }
            }
        }

        // Step 3: Legacy Samsung Wallpaper Setting action (older One UI versions)
        if (tryStartResolvedActivity(pm, new Intent(SAMSUNG_WALLPAPER_SETTING_ACTION))) {
            return;
        }

        // Step 4: Non-Samsung fallback — only open chooser if a valid non-livepicker activity exists
        if (resolved != null && !resolved.isEmpty()) {
            List<ComponentName> livePickerComponents = new ArrayList<>();
            boolean hasNonLivePicker = false;
            for (ResolveInfo info : resolved) {
                if (info == null || info.activityInfo == null) continue;
                ActivityInfo ai = info.activityInfo;
                String pkg = ai.packageName;
                if (pkg == null || pkg.equals(selfPkg)) continue;
                if (pkg.toLowerCase(Locale.ROOT).contains("livepicker")) {
                    livePickerComponents.add(new ComponentName(pkg, ai.name));
                } else {
                    hasNonLivePicker = true;
                }
            }

            if (hasNonLivePicker) {
                Intent chooser = Intent.createChooser(
                        new Intent(Intent.ACTION_SET_WALLPAPER),
                        mContext.getString(R.string.related_wallpaper_and_style));
                if (!livePickerComponents.isEmpty()) {
                    chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
                            livePickerComponents.toArray(new ComponentName[0]));
                }
                if (tryStartActivityDirect(chooser)) {
                    return;
                }
            }
        }

        // Final fallback: Display Settings
        safeStartActivityWithFallbacks(new Intent(Settings.ACTION_DISPLAY_SETTINGS));
    }

    private boolean tryStartResolvedActivity(PackageManager pm, Intent intent) {
        if (intent == null) return false;
        if (pm != null && intent.resolveActivity(pm) == null) {
            return false;
        }
        return tryStartActivityDirect(intent);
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
