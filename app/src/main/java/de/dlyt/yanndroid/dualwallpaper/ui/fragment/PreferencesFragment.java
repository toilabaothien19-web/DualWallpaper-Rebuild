package de.dlyt.yanndroid.dualwallpaper.ui.fragment;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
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

import java.util.Calendar;
import java.util.Date;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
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

    private Context mContext;
    private Preferences mPreferences;
    private WallpaperUtil mWallpaperUtil;
    private ViewPagerAdapter mAdapter;
    private PreferenceRelatedCard mRelativeLinkCard;
    private Preference mLiveWallpaperStatusPreference;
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
                updateLiveWallpaperStatusPreference(enabled, mPreferences.changeWithTheme());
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
                updateLiveWallpaperStatusPreference(mPreferences.isEnabled(), isThemeMode);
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

        updateLiveWallpaperStatusPreference(mPreferences.isEnabled(), mPreferences.changeWithTheme());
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
        updateLiveWallpaperStatusPreference(mPreferences.isEnabled(), mPreferences.changeWithTheme());
        if (mPreferences.isEnabled() && mPreferences.changeWithTheme() && TriggerUtil.isLiveWallpaperActive(mContext)) {
            TriggerUtil.startThemeTrigger(mContext);
        }
        setRelativeLinkCard();
    }

    private void updateLiveWallpaperStatusPreference(boolean enabled, boolean isThemeMode) {
        if (mLiveWallpaperStatusPreference == null) return;
        boolean showPrompt = enabled && isThemeMode && !TriggerUtil.isLiveWallpaperActive(mContext);
        mLiveWallpaperStatusPreference.setVisible(showPrompt);
    }

    private void promptActivateLiveWallpaper() {
        safeStartActivity(ThemeTrigger.createActivateWallpaperIntent(mContext));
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
                    v -> safeStartActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS))
            );

            Intent samsungWallpaperIntent = new Intent("com.samsung.intent.action.WALLPAPER_SETTING");
            if (samsungWallpaperIntent.resolveActivity(mContext.getPackageManager()) != null) {
                mRelativeLinkCard.addButton(
                        mContext.getString(R.string.related_wallpaper_and_style),
                        v -> safeStartActivity(samsungWallpaperIntent)
                );
            }

            Intent appDetailsIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", mContext.getPackageName(), null));
            if (appDetailsIntent.resolveActivity(mContext.getPackageManager()) != null) {
                mRelativeLinkCard.addButton(
                        mContext.getString(R.string.related_app_info),
                        v -> safeStartActivity(appDetailsIntent)
                );
            }

            mRelativeLinkCard.show(this);
        }
    }

    private void safeStartActivity(Intent intent) {
        if (intent == null || mContext == null) return;
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(mContext, R.string.error_settings_unavailable, Toast.LENGTH_SHORT).show();
        }
    }
}
