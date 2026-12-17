package de.dlyt.yanndroid.dualwallpaper.ui.fragment;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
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
import android.text.InputType;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContract;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.DropDownPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;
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
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperService;
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperTileService;
import de.dlyt.yanndroid.dualwallpaper.trigger.ScreenOffQueue;
import de.dlyt.yanndroid.dualwallpaper.trigger.ThemeTrigger;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;
import de.dlyt.yanndroid.dualwallpaper.ui.activity.MainActivity;
import de.dlyt.yanndroid.dualwallpaper.ui.adapter.ViewPagerAdapter;
import de.dlyt.yanndroid.dualwallpaper.utils.BackupManager;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.SunCalculator;
import de.dlyt.yanndroid.dualwallpaper.utils.TriggerUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import dev.oneuiproject.oneui.dialog.StartEndTimePickerDialog;
import dev.oneuiproject.oneui.preference.LayoutPreference;
import dev.oneuiproject.oneui.preference.SwitchBarPreference;
import dev.oneuiproject.oneui.preference.internal.PreferenceRelatedCard;
import dev.oneuiproject.oneui.utils.PreferenceUtils;

public class PreferencesFragment extends PreferenceFragmentCompat {

    private static final String SAMSUNG_WALLPAPER_SETTING_ACTION = "com.samsung.intent.action.WALLPAPER_SETTING";
    private static final String STATE_BACKUP_INCLUDE_WALLPAPERS = "state_backup_include_wallpapers";

    private Context mContext;
    private Preferences mPreferences;
    private WallpaperUtil mWallpaperUtil;
    private ViewPagerAdapter mAdapter;
    private PreferenceRelatedCard mRelativeLinkCard;
    private SwitchBarPreference mSwitchBarPreference;
    private DropDownPreference mModePreference;
    private Preference mSchedulePreference;
    private Preference mSunLocationPreference;
    private Preference mSunOffsetsPreference;
    private Preference mLiveWallpaperStatusPreference;
    private Preference mExactAlarmStatusPreference;
    private SwitchPreferenceCompat mApplyHomePref;
    private SwitchPreferenceCompat mApplyLockPref;
    private SwitchPreferenceCompat mWaitScreenOffPref;
    private SwitchPreferenceCompat mPowerSaveDarkPref;
    private SwitchPreferenceCompat mStaticOnlyPref;
    private SwitchPreferenceCompat mFoldableSeparatePref;
    private Preference mOneUiDimmingTipPref;
    private Preference mDiagnosticsPreference;
    private int mLastOrientation = Configuration.ORIENTATION_UNDEFINED;
    private boolean mPendingBackupIncludeWallpapers = true;

    private final ActivityResultLauncher<String> mExportBackupLauncher =
            registerForActivityResult(new CreateZipBackupContract(), uri -> {
                if (uri == null || mContext == null) return;
                Toast.makeText(mContext, R.string.backup_export_in_progress, Toast.LENGTH_SHORT).show();
                BackupManager.exportBackupAsync(mContext, uri, mPendingBackupIncludeWallpapers,
                        new BackupManager.ExportCallback() {
                            @Override
                            public void onSuccess(int exportedWallpapers) {
                                if (!isAdded() || mContext == null) return;
                                Toast.makeText(mContext,
                                        mContext.getString(R.string.backup_export_success, exportedWallpapers),
                                        Toast.LENGTH_LONG).show();
                            }

                            @Override
                            public void onError(Exception e) {
                                if (!isAdded() || mContext == null) return;
                                Toast.makeText(mContext, R.string.backup_export_error, Toast.LENGTH_LONG).show();
                            }
                        });
            });

    private final ActivityResultLauncher<String[]> mImportBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || mContext == null) return;
                BackupManager.inspectBackupAsync(mContext, uri, new BackupManager.InspectCallback() {
                    @Override
                    public void onSuccess(BackupManager.BackupSummary summary) {
                        if (!isAdded() || mContext == null) return;
                        showRestoreConfirmDialog(uri, summary);
                    }

                    @Override
                    public void onError(Exception e) {
                        if (!isAdded() || mContext == null) return;
                        Toast.makeText(mContext, R.string.backup_import_invalid, Toast.LENGTH_LONG).show();
                    }
                });
            });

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
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_BACKUP_INCLUDE_WALLPAPERS, mPendingBackupIncludeWallpapers);
    }

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (bundle != null) {
            mPendingBackupIncludeWallpapers = bundle.getBoolean(STATE_BACKUP_INCLUDE_WALLPAPERS, true);
        }
        mLastOrientation = getResources().getConfiguration().orientation;

        mSwitchBarPreference = findPreference(Preferences.KEY_SERVICE_ENABLED);
        LayoutPreference previewPreference = findPreference("preview");
        mLiveWallpaperStatusPreference = findPreference("live_wallpaper_status");
        mModePreference = findPreference(Preferences.KEY_SERVICE_MODE);
        mSchedulePreference = findPreference("schedule");
        mSunLocationPreference = findPreference("sun_location");
        mSunOffsetsPreference = findPreference("sun_offsets");
        mExactAlarmStatusPreference = findPreference("exact_alarm_status");
        mApplyHomePref = findPreference(Preferences.KEY_APPLY_HOME_ENABLED);
        mApplyLockPref = findPreference(Preferences.KEY_APPLY_LOCK_ENABLED);
        mWaitScreenOffPref = findPreference(Preferences.KEY_WAIT_FOR_SCREEN_OFF);
        mPowerSaveDarkPref = findPreference(Preferences.KEY_POWER_SAVE_DARK_MODE);
        mStaticOnlyPref = findPreference(Preferences.KEY_STATIC_ONLY_MODE);
        mFoldableSeparatePref = findPreference(Preferences.KEY_FOLDABLE_SEPARATE_DISPLAYS);
        mOneUiDimmingTipPref = findPreference("oneui_double_dimming_tip");
        Preference createDarkFromLightPref = findPreference("create_dark_from_light");
        mDiagnosticsPreference = findPreference("diagnostics");
        Preference modesRoutinesPref = findPreference("modes_routines_guide");
        Preference howItWorksPref = findPreference("how_it_works_guide");
        Preference backupExportPref = findPreference("backup_export");
        Preference backupImportPref = findPreference("backup_import");

        if (mSwitchBarPreference != null) {
            mSwitchBarPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enabled = Boolean.TRUE.equals(newValue);
                mPreferences.setEnabled(enabled);
                if (enabled) {
                    if (mPreferences.changeWithTheme()) {
                        TriggerUtil.startThemeTrigger(mContext);
                        if (!mPreferences.isStaticOnlyMode() && !TriggerUtil.isLiveWallpaperActive(mContext)) {
                            promptActivateLiveWallpaper();
                        }
                    } else {
                        TriggerUtil.startTimeTrigger(mContext);
                    }
                    // Manual re-enable applies immediately and cancels any stale pending screen-off queue.
                    TriggerUtil.applyNow(mContext, "manual");
                } else {
                    TriggerUtil.stopAll(mContext);
                    mPreferences.recordApplyEvent("manual", Preferences.STATUS_PAUSED, "");
                }
                DualWallpaperTileService.requestUpdate(mContext);
                updateStatusPreferences(enabled, mPreferences.changeWithTheme());
                updateDiagnosticsSummary();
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

        if (mModePreference != null) {
            mModePreference.seslSetSummaryColor(getColoredSummaryColor());
            mModePreference.setOnPreferenceChangeListener((preference, newValue) -> {
                String mode = Preferences.sanitizeServiceMode(newValue != null ? newValue.toString() : Preferences.MODE_THEME);
                mPreferences.setServiceMode(mode);
                boolean isThemeMode = Preferences.MODE_THEME.equals(mode);
                boolean isSunMode = Preferences.MODE_SUN.equals(mode);
                updateScheduleVisibility(mode);
                if (mPreferences.isEnabled()) {
                    if (isThemeMode) {
                        TriggerUtil.startThemeTrigger(mContext);
                        if (!mPreferences.isStaticOnlyMode() && !TriggerUtil.isLiveWallpaperActive(mContext)) {
                            promptActivateLiveWallpaper();
                        }
                    } else {
                        TriggerUtil.startTimeTrigger(mContext);
                    }
                }
                updateStatusPreferences(mPreferences.isEnabled(), isThemeMode);
                if (isSunMode && !mPreferences.hasSunLocation()) {
                    showSunLocationDialog();
                }
                return true;
            });
        }

        if (mSchedulePreference != null) {
            mSchedulePreference.seslSetSummaryColor(getColoredSummaryColor());
            mSchedulePreference.setSummary(getScheduleSummary(mContext, mPreferences.getScheduleStart(), mPreferences.getScheduleEnd()));
            mSchedulePreference.setOnPreferenceClickListener(preference -> {
                new StartEndTimePickerDialog(mContext,
                        mPreferences.getScheduleStart(),
                        mPreferences.getScheduleEnd(),
                        DateFormat.is24HourFormat(mContext),
                        (startTime, endTime) -> {
                            mSchedulePreference.setSummary(getScheduleSummary(mContext, startTime, endTime));
                            mPreferences.setScheduleTime(startTime, endTime);
                            if (mPreferences.isEnabled() && mPreferences.isTimeMode()) {
                                TriggerUtil.startTimeTrigger(mContext);
                            }
                        }).show();
                return true;
            });
        }

        if (mSunLocationPreference != null) {
            mSunLocationPreference.seslSetSummaryColor(getColoredSummaryColor());
            mSunLocationPreference.setOnPreferenceClickListener(preference -> {
                showSunLocationDialog();
                return true;
            });
        }

        if (mSunOffsetsPreference != null) {
            mSunOffsetsPreference.seslSetSummaryColor(getColoredSummaryColor());
            mSunOffsetsPreference.setOnPreferenceClickListener(preference -> {
                showSunOffsetsDialog();
                return true;
            });
        }

        if (mApplyHomePref != null) {
            mApplyHomePref.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enabled = Boolean.TRUE.equals(newValue);
                mPreferences.setApplyHomeEnabled(enabled);
                mPreferences.clearAppliedState(true);
                if (mAdapter != null) {
                    mAdapter.notifyDataSetChanged();
                }
                if (enabled && mPreferences.isEnabled() && !mPreferences.isAutomationPaused()) {
                    TriggerUtil.applyNow(mContext, "manual");
                }
                return true;
            });
        }

        if (mApplyLockPref != null) {
            mApplyLockPref.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enabled = Boolean.TRUE.equals(newValue);
                mPreferences.setApplyLockEnabled(enabled);
                mPreferences.clearAppliedState(false);
                if (mAdapter != null) {
                    mAdapter.notifyDataSetChanged();
                }
                if (enabled && mPreferences.isEnabled() && !mPreferences.isAutomationPaused()) {
                    TriggerUtil.applyNow(mContext, "manual");
                }
                return true;
            });
        }

        if (mWaitScreenOffPref != null) {
            mWaitScreenOffPref.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean wait = Boolean.TRUE.equals(newValue);
                boolean wasPending = mPreferences.isPendingApply();
                mPreferences.setWaitForScreenOff(wait);
                if (!wait) {
                    ScreenOffQueue.cancel(mContext);
                    if (wasPending && mPreferences.isEnabled()) {
                        TriggerUtil.applyNow(mContext, "manual");
                        updateDiagnosticsSummary();
                    }
                }
                return true;
            });
        }

        if (mPowerSaveDarkPref != null) {
            mPowerSaveDarkPref.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enabled = Boolean.TRUE.equals(newValue);
                mPreferences.setPowerSaveDarkMode(enabled);
                if (mPreferences.isEnabled() && !mPreferences.isAutomationPaused()
                        && DeviceUtil.isPowerSaveMode(mContext)) {
                    TriggerUtil.applyNow(mContext, "power_save");
                    updateDiagnosticsSummary();
                }
                return true;
            });
        }

        if (mStaticOnlyPref != null) {
            mStaticOnlyPref.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enableStatic = Boolean.TRUE.equals(newValue);
                if (enableStatic) {
                    showEnableStaticOnlyConfirmDialog();
                    return false;
                }
                mPreferences.setStaticOnlyMode(false);
                updateStatusPreferences(mPreferences.isEnabled(), mPreferences.changeWithTheme());
                updatePowerSaveSummary();
                if (mPreferences.changeWithTheme() && !TriggerUtil.isLiveWallpaperActive(mContext)) {
                    showReactivateLiveWallpaperDialog();
                }
                return true;
            });
        }

        if (mFoldableSeparatePref != null) {
            boolean isFoldable = DeviceUtil.isFoldableDevice(mContext);
            mFoldableSeparatePref.setVisible(isFoldable);
            mFoldableSeparatePref.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean separate = Boolean.TRUE.equals(newValue);
                mPreferences.setFoldableSeparateDisplays(separate);
                DualWallpaperService.requestRefresh(mContext);
                return true;
            });
        }

        if (mOneUiDimmingTipPref != null) {
            mOneUiDimmingTipPref.setVisible(DeviceUtil.isSamsungDevice());
        }

        if (createDarkFromLightPref != null) {
            createDarkFromLightPref.setOnPreferenceClickListener(preference -> {
                showCreateDarkFromLightDialog();
                return true;
            });
        }

        if (mDiagnosticsPreference != null) {
            mDiagnosticsPreference.setOnPreferenceClickListener(preference -> {
                showDiagnosticsDialog();
                return true;
            });
        }

        if (modesRoutinesPref != null) {
            modesRoutinesPref.setOnPreferenceClickListener(preference -> {
                showModesRoutinesGuideDialog();
                return true;
            });
        }

        if (howItWorksPref != null) {
            howItWorksPref.setOnPreferenceClickListener(preference -> {
                showHowItWorksGuideDialog();
                return true;
            });
        }

        if (backupExportPref != null) {
            backupExportPref.setOnPreferenceClickListener(preference -> {
                showExportBackupOptionsDialog();
                return true;
            });
        }

        if (backupImportPref != null) {
            backupImportPref.setOnPreferenceClickListener(preference -> {
                try {
                    mImportBackupLauncher.launch(new String[]{
                            "application/zip",
                            "application/x-zip-compressed",
                            "application/octet-stream"
                    });
                } catch (ActivityNotFoundException | SecurityException e) {
                    Toast.makeText(mContext, R.string.backup_picker_unavailable, Toast.LENGTH_SHORT).show();
                }
                return true;
            });
        }

        updateScheduleVisibility(mPreferences.getServiceMode());
        updateSunPreferencesSummary();
        updatePowerSaveSummary();
        updateStatusPreferences(mPreferences.isEnabled(), mPreferences.changeWithTheme());
        updateDiagnosticsSummary();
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
        syncUiFromPreferences();
        if (mPreferences.isEnabled()) {
            if (mPreferences.isPendingApply()) {
                ScreenOffQueue.recoverIfPending(mContext);
            } else if (mPreferences.changeWithTheme()
                    && !mPreferences.isStaticOnlyMode()
                    && TriggerUtil.isLiveWallpaperActive(mContext)) {
                TriggerUtil.startThemeTrigger(mContext);
            } else if (!mPreferences.changeWithTheme()) {
                TimeTrigger.scheduleAlarms(mContext);
            }
        }
        setRelativeLinkCard();
    }

    private void syncUiFromPreferences() {
        String mode = mPreferences.getServiceMode();
        if (mSwitchBarPreference != null) {
            mSwitchBarPreference.setChecked(mPreferences.isEnabled());
        }
        if (mModePreference != null) {
            mModePreference.setValue(mode);
        }
        updateScheduleVisibility(mode);
        if (mSchedulePreference != null) {
            mSchedulePreference.setSummary(getScheduleSummary(
                    mContext, mPreferences.getScheduleStart(), mPreferences.getScheduleEnd()));
        }
        updateSunPreferencesSummary();
        if (mApplyHomePref != null) {
            mApplyHomePref.setChecked(mPreferences.isApplyHomeEnabled());
        }
        if (mApplyLockPref != null) {
            mApplyLockPref.setChecked(mPreferences.isApplyLockEnabled());
        }
        if (mWaitScreenOffPref != null) {
            mWaitScreenOffPref.setChecked(mPreferences.isWaitForScreenOff());
        }
        if (mPowerSaveDarkPref != null) {
            mPowerSaveDarkPref.setChecked(mPreferences.isPowerSaveDarkMode());
        }
        if (mStaticOnlyPref != null) {
            mStaticOnlyPref.setChecked(mPreferences.isStaticOnlyMode());
        }
        if (mFoldableSeparatePref != null && mFoldableSeparatePref.isVisible()) {
            mFoldableSeparatePref.setChecked(mPreferences.isFoldableSeparateDisplays());
        }
        updatePowerSaveSummary();
        updateStatusPreferences(mPreferences.isEnabled(), mPreferences.changeWithTheme());
        updateDiagnosticsSummary();
    }

    private void updateScheduleVisibility(String mode) {
        boolean isTime = Preferences.MODE_TIME.equals(mode);
        boolean isSun = Preferences.MODE_SUN.equals(mode);
        if (mSchedulePreference != null) {
            mSchedulePreference.setVisible(isTime);
        }
        if (mSunLocationPreference != null) {
            mSunLocationPreference.setVisible(isSun);
        }
        if (mSunOffsetsPreference != null) {
            mSunOffsetsPreference.setVisible(isSun);
        }
    }

    private void updatePowerSaveSummary() {
        if (mPowerSaveDarkPref == null) return;
        mPowerSaveDarkPref.setSummary(mPreferences.isStaticOnlyMode()
                ? R.string.preference_power_save_dark_summary_static_note
                : R.string.preference_power_save_dark_summary);
    }

    private void updateSunPreferencesSummary() {
        if (mContext == null) return;
        if (mSunLocationPreference != null) {
            SunCalculator.SunTimes sun = mPreferences.getTodaySunTimes();
            String riseStr = formatMinutesOfDay(mContext, sun.sunriseMinutes);
            String setStr = formatMinutesOfDay(mContext, sun.sunsetMinutes);
            if (!mPreferences.hasSunLocation()) {
                mSunLocationPreference.setSummary(mContext.getString(
                        R.string.sun_location_not_set_with_times, riseStr, setStr));
            } else {
                String label = mPreferences.getSunLocationLabel();
                if (label.isEmpty()) {
                    label = String.format(Locale.US, "%.2f, %.2f", mPreferences.getSunLat(), mPreferences.getSunLon());
                }
                if (sun.isPolarFallback()) {
                    mSunLocationPreference.setSummary(mContext.getString(
                            R.string.sun_location_polar_fallback, label, riseStr, setStr));
                } else {
                    mSunLocationPreference.setSummary(mContext.getString(
                            R.string.sun_location_summary_format, label, riseStr, setStr));
                }
            }
        }
        if (mSunOffsetsPreference != null) {
            String riseOff = formatSignedMinutes(mPreferences.getSunriseOffsetMin());
            String setOff = formatSignedMinutes(mPreferences.getSunsetOffsetMin());
            mSunOffsetsPreference.setSummary(mContext.getString(
                    R.string.sun_offsets_summary_format, riseOff, setOff));
        }
    }

    private String formatSignedMinutes(int minutes) {
        if (minutes > 0) {
            return "+" + minutes;
        }
        return String.valueOf(minutes);
    }

    private static String formatMinutesOfDay(Context context, int minutesOfDay) {
        int safe = SunCalculator.normalizeMinuteOfDay(minutesOfDay);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, safe / 60);
        cal.set(Calendar.MINUTE, safe % 60);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return DateFormat.getTimeFormat(context).format(new Date(cal.getTimeInMillis()));
    }

    private void showSunLocationDialog() {
        if (mContext == null) return;
        List<SunCalculator.CityPreset> cities = SunCalculator.CITY_PRESETS;
        CharSequence[] items = new CharSequence[cities.size() + 1];
        for (int i = 0; i < cities.size(); i++) {
            items[i] = cities.get(i).name;
        }
        items[cities.size()] = mContext.getString(R.string.sun_location_manual_option);

        new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_sun_location_title)
                .setItems(items, (dialog, which) -> {
                    if (which >= 0 && which < cities.size()) {
                        SunCalculator.CityPreset city = cities.get(which);
                        applySunLocation(city.latitude, city.longitude, city.name);
                    } else if (which == cities.size()) {
                        showManualSunCoordinatesDialog();
                    }
                })
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void showManualSunCoordinatesDialog() {
        if (mContext == null) return;
        int padH = dpToPx(24);
        int padV = dpToPx(12);
        LinearLayout container = new LinearLayout(mContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, padV);

        TextView latLabel = new TextView(mContext);
        latLabel.setText(R.string.sun_manual_lat_label);
        container.addView(latLabel);

        EditText latInput = new EditText(mContext);
        latInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        latInput.setHint(R.string.sun_manual_lat_hint);
        if (mPreferences.hasSunLocation()) {
            latInput.setText(String.format(Locale.US, "%.4f", mPreferences.getSunLat()));
        }
        container.addView(latInput);

        TextView lonLabel = new TextView(mContext);
        lonLabel.setText(R.string.sun_manual_lon_label);
        lonLabel.setPadding(0, dpToPx(10), 0, 0);
        container.addView(lonLabel);

        EditText lonInput = new EditText(mContext);
        lonInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        lonInput.setHint(R.string.sun_manual_lon_hint);
        if (mPreferences.hasSunLocation()) {
            lonInput.setText(String.format(Locale.US, "%.4f", mPreferences.getSunLon()));
        }
        container.addView(lonInput);

        AlertDialog dialog = new AlertDialog.Builder(mContext)
                .setTitle(R.string.sun_location_manual_title)
                .setView(container)
                .setPositiveButton(R.string.crop_done, null)
                .setNegativeButton(R.string.common_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            if (ok != null) {
                ok.setOnClickListener(v -> {
                    String latText = latInput.getText() != null ? latInput.getText().toString().trim().replace(',', '.') : "";
                    String lonText = lonInput.getText() != null ? lonInput.getText().toString().trim().replace(',', '.') : "";
                    try {
                        double lat = Double.parseDouble(latText);
                        double lon = Double.parseDouble(lonText);
                        if (!SunCalculator.isValidCoordinates(lat, lon)) {
                            Toast.makeText(mContext, R.string.sun_manual_invalid, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String label = String.format(Locale.US, "%.2f°, %.2f°", lat, lon);
                        applySunLocation(lat, lon, label);
                        dialog.dismiss();
                    } catch (NumberFormatException e) {
                        Toast.makeText(mContext, R.string.sun_manual_invalid, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
        dialog.show();
    }

    private void applySunLocation(double lat, double lon, String label) {
        mPreferences.setSunLocation(lat, lon, label);
        updateSunPreferencesSummary();
        if (mPreferences.isEnabled() && mPreferences.isSunMode()) {
            TriggerUtil.startTimeTrigger(mContext);
        }
    }

    private void showSunOffsetsDialog() {
        if (mContext == null) return;
        final int[] riseOffset = new int[]{mPreferences.getSunriseOffsetMin()};
        final int[] setOffset = new int[]{mPreferences.getSunsetOffsetMin()};

        int padH = dpToPx(24);
        int padV = dpToPx(12);
        LinearLayout container = new LinearLayout(mContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, padV);

        TextView riseLabel = new TextView(mContext);
        riseLabel.setText(mContext.getString(R.string.sun_offset_sunrise_label, formatSignedMinutes(riseOffset[0])));
        container.addView(riseLabel);

        SeekBar riseSeek = new SeekBar(mContext);
        riseSeek.setMax(SunCalculator.MAX_OFFSET_MIN - SunCalculator.MIN_OFFSET_MIN);
        riseSeek.setProgress(riseOffset[0] - SunCalculator.MIN_OFFSET_MIN);
        riseSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                riseOffset[0] = SunCalculator.MIN_OFFSET_MIN + progress;
                riseLabel.setText(mContext.getString(R.string.sun_offset_sunrise_label, formatSignedMinutes(riseOffset[0])));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        container.addView(riseSeek);

        TextView setLabel = new TextView(mContext);
        setLabel.setPadding(0, dpToPx(14), 0, 0);
        setLabel.setText(mContext.getString(R.string.sun_offset_sunset_label, formatSignedMinutes(setOffset[0])));
        container.addView(setLabel);

        SeekBar setSeek = new SeekBar(mContext);
        setSeek.setMax(SunCalculator.MAX_OFFSET_MIN - SunCalculator.MIN_OFFSET_MIN);
        setSeek.setProgress(setOffset[0] - SunCalculator.MIN_OFFSET_MIN);
        setSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                setOffset[0] = SunCalculator.MIN_OFFSET_MIN + progress;
                setLabel.setText(mContext.getString(R.string.sun_offset_sunset_label, formatSignedMinutes(setOffset[0])));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        container.addView(setSeek);

        new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_sun_offsets_title)
                .setView(container)
                .setPositiveButton(R.string.crop_done, (dialog, which) -> {
                    mPreferences.setSunOffsets(riseOffset[0], setOffset[0]);
                    updateSunPreferencesSummary();
                    if (mPreferences.isEnabled() && mPreferences.isSunMode()) {
                        TriggerUtil.startTimeTrigger(mContext);
                    }
                })
                .setNeutralButton(R.string.crop_reset, (dialog, which) -> {
                    mPreferences.setSunOffsets(0, 0);
                    updateSunPreferencesSummary();
                    if (mPreferences.isEnabled() && mPreferences.isSunMode()) {
                        TriggerUtil.startTimeTrigger(mContext);
                    }
                })
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void showEnableStaticOnlyConfirmDialog() {
        if (mContext == null) return;
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.static_only_confirm_title)
                .setMessage(R.string.static_only_confirm_message)
                .setPositiveButton(R.string.static_only_confirm_enable, (dialog, which) -> {
                    mPreferences.setStaticOnlyMode(true);
                    if (mStaticOnlyPref != null) {
                        mStaticOnlyPref.setChecked(true);
                    }
                    mPreferences.clearAllAppliedState();
                    TriggerUtil.applyNow(mContext, "manual");
                    updateStatusPreferences(mPreferences.isEnabled(), mPreferences.changeWithTheme());
                    updatePowerSaveSummary();
                    Toast.makeText(mContext, R.string.static_only_enabled_toast, Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void showReactivateLiveWallpaperDialog() {
        if (mContext == null) return;
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.static_only_disabled_title)
                .setMessage(R.string.static_only_disabled_message)
                .setPositiveButton(R.string.related_set_live_wallpaper, (dialog, which) -> promptActivateLiveWallpaper())
                .setNegativeButton(R.string.diagnostics_close, null)
                .show();
    }

    private void showCreateDarkFromLightDialog() {
        if (mContext == null || mWallpaperUtil == null) return;
        int padH = dpToPx(24);
        int padV = dpToPx(12);
        ScrollView scroll = new ScrollView(mContext);
        LinearLayout container = new LinearLayout(mContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, padV);
        scroll.addView(container);

        TextView scopeTitle = new TextView(mContext);
        scopeTitle.setText(R.string.create_dark_scope_title);
        scopeTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        container.addView(scopeTitle);

        RadioGroup scopeGroup = new RadioGroup(mContext);
        RadioButton rbBoth = new RadioButton(mContext);
        rbBoth.setId(View.generateViewId());
        rbBoth.setText(R.string.create_dark_scope_both);
        scopeGroup.addView(rbBoth);

        RadioButton rbHome = new RadioButton(mContext);
        rbHome.setId(View.generateViewId());
        rbHome.setText(R.string.home_screen);
        scopeGroup.addView(rbHome);

        RadioButton rbLock = new RadioButton(mContext);
        rbLock.setId(View.generateViewId());
        rbLock.setText(R.string.lock_screen);
        scopeGroup.addView(rbLock);

        scopeGroup.check(rbBoth.getId());
        container.addView(scopeGroup);

        TextView presetTitle = new TextView(mContext);
        presetTitle.setPadding(0, dpToPx(14), 0, 0);
        presetTitle.setText(R.string.create_dark_preset_title);
        presetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        container.addView(presetTitle);

        RadioGroup presetGroup = new RadioGroup(mContext);
        RadioButton rbGentle = new RadioButton(mContext);
        rbGentle.setId(View.generateViewId());
        rbGentle.setText(R.string.create_dark_preset_gentle);
        presetGroup.addView(rbGentle);

        RadioButton rbDeep = new RadioButton(mContext);
        rbDeep.setId(View.generateViewId());
        rbDeep.setText(R.string.create_dark_preset_deep);
        presetGroup.addView(rbDeep);

        RadioButton rbBlurDim = new RadioButton(mContext);
        rbBlurDim.setId(View.generateViewId());
        rbBlurDim.setText(R.string.create_dark_preset_blur_dim);
        presetGroup.addView(rbBlurDim);

        presetGroup.check(rbGentle.getId());
        container.addView(presetGroup);

        new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_create_dark_from_light_title)
                .setView(scroll)
                .setPositiveButton(R.string.create_dark_action_generate, (dialog, which) -> {
                    int scopeId = scopeGroup.getCheckedRadioButtonId();
                    boolean includeHome = (scopeId == rbBoth.getId() || scopeId == rbHome.getId());
                    boolean includeLock = (scopeId == rbBoth.getId() || scopeId == rbLock.getId());

                    int presetId = presetGroup.getCheckedRadioButtonId();
                    BitmapUtil.EffectPreset preset;
                    if (presetId == rbDeep.getId()) {
                        preset = BitmapUtil.EffectPreset.DEEP_NIGHT;
                    } else if (presetId == rbBlurDim.getId()) {
                        preset = BitmapUtil.EffectPreset.LOCK_BLUR;
                    } else {
                        preset = BitmapUtil.EffectPreset.GENTLE_DIM;
                    }

                    Toast.makeText(mContext, R.string.create_dark_in_progress, Toast.LENGTH_SHORT).show();
                    mWallpaperUtil.generateDarkFromLightAsync(includeHome, includeLock, preset.toImageEffects(),
                            new WallpaperUtil.GenerateDarkCallback() {
                                @Override
                                public void onSuccess(int generatedCount) {
                                    if (!isAdded() || mContext == null) return;
                                    if (mAdapter != null) {
                                        mAdapter.notifyItemChanged(1);
                                    }
                                    updateDiagnosticsSummary();
                                    Toast.makeText(mContext,
                                            mContext.getString(R.string.create_dark_success, generatedCount),
                                            Toast.LENGTH_LONG).show();
                                }

                                @Override
                                public void onNoLightSource() {
                                    if (!isAdded() || mContext == null) return;
                                    Toast.makeText(mContext, R.string.create_dark_no_light_source, Toast.LENGTH_LONG).show();
                                }

                                @Override
                                public void onError(Exception e) {
                                    if (!isAdded() || mContext == null) return;
                                    Toast.makeText(mContext, R.string.error_saving_wallpaper, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void showModesRoutinesGuideDialog() {
        if (mContext == null) return;
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_modes_routines_title)
                .setMessage(R.string.modes_routines_guide_message)
                .setPositiveButton(R.string.diagnostics_close, null)
                .show();
    }

    private void showHowItWorksGuideDialog() {
        if (mContext == null) return;
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_how_it_works_title)
                .setMessage(R.string.how_it_works_dialog_message)
                .setPositiveButton(R.string.diagnostics_close, null)
                .show();
    }

    private void showExportBackupOptionsDialog() {
        if (mContext == null) return;
        final boolean[] includeImages = new boolean[]{true};
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_backup_export_title)
                .setMultiChoiceItems(
                        new CharSequence[]{mContext.getString(R.string.backup_include_wallpapers)},
                        includeImages,
                        (dialog, which, isChecked) -> includeImages[0] = isChecked)
                .setPositiveButton(R.string.backup_action_export, (dialog, which) -> {
                    mPendingBackupIncludeWallpapers = includeImages[0];
                    String fileName = BackupManager.buildDefaultBackupFileName(System.currentTimeMillis());
                    try {
                        mExportBackupLauncher.launch(fileName);
                    } catch (ActivityNotFoundException | SecurityException e) {
                        Toast.makeText(mContext, R.string.backup_picker_unavailable, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void showRestoreConfirmDialog(@NonNull Uri uri, @NonNull BackupManager.BackupSummary summary) {
        if (mContext == null) return;
        String dateText = summary.payload.exportedAtMs > 0L
                ? formatTimestamp(summary.payload.exportedAtMs)
                : mContext.getString(R.string.diagnostics_last_none);
        String versionText = summary.payload.appVersion.isEmpty() ? "-" : summary.payload.appVersion;
        String imagesText = summary.detectedWallpaperCount > 0
                ? mContext.getString(R.string.backup_images_included, summary.detectedWallpaperCount)
                : mContext.getString(R.string.backup_images_not_included);

        String message = mContext.getString(R.string.backup_restore_confirm_message, dateText, versionText, imagesText);
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.backup_restore_confirm_title)
                .setMessage(message)
                .setPositiveButton(R.string.backup_action_restore, (dialog, which) -> {
                    Toast.makeText(mContext, R.string.backup_import_in_progress, Toast.LENGTH_SHORT).show();
                    BackupManager.importBackupAsync(mContext, uri, new BackupManager.RestoreCallback() {
                        @Override
                        public void onSuccess(int restoredWallpapers) {
                            if (!isAdded() || mContext == null) return;
                            syncUiFromPreferences();
                            if (mAdapter != null) {
                                mAdapter.notifyDataSetChanged();
                            }
                            Toast.makeText(mContext,
                                    mContext.getString(R.string.backup_import_success, restoredWallpapers),
                                    Toast.LENGTH_LONG).show();
                        }

                        @Override
                        public void onError(Exception e) {
                            if (!isAdded() || mContext == null) return;
                            Toast.makeText(mContext, R.string.backup_import_invalid, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void updateStatusPreferences(boolean enabled, boolean isThemeMode) {
        if (mLiveWallpaperStatusPreference != null) {
            boolean showLivePrompt = enabled
                    && isThemeMode
                    && !mPreferences.isStaticOnlyMode()
                    && !TriggerUtil.isLiveWallpaperActive(mContext);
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

    private void updateDiagnosticsSummary() {
        if (mDiagnosticsPreference == null || mContext == null) return;
        long lastTime = mPreferences.getLastApplyTimeMs();
        if (lastTime <= 0L) {
            mDiagnosticsPreference.setSummary(R.string.preference_diagnostics_summary);
            return;
        }
        String statusText = formatDiagnosticsStatus(mPreferences.getLastApplyStatus(), mPreferences.getLastApplyDetail());
        String formattedTime = formatTimestamp(lastTime);
        mDiagnosticsPreference.setSummary(
                mContext.getString(R.string.diagnostics_summary_format, statusText, formattedTime));
    }

    private void showDiagnosticsDialog() {
        if (mContext == null) return;
        boolean ignoringBattery = DeviceUtil.isIgnoringBatteryOptimizations(mContext);
        String batteryLine = mContext.getString(
                ignoringBattery ? R.string.diagnostics_battery_unrestricted : R.string.diagnostics_battery_optimized);

        String alarmLine;
        boolean needsExactAlarm = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            boolean granted = TimeTrigger.canScheduleExactAlarms(mContext);
            needsExactAlarm = !granted;
            alarmLine = mContext.getString(
                    granted ? R.string.diagnostics_alarm_granted : R.string.diagnostics_alarm_denied);
        } else {
            alarmLine = mContext.getString(R.string.diagnostics_alarm_auto);
        }

        long lastTime = mPreferences.getLastApplyTimeMs();
        String lastApplyLine;
        if (lastTime <= 0L) {
            lastApplyLine = mContext.getString(R.string.diagnostics_last_none);
        } else {
            String timeStr = formatTimestamp(lastTime);
            String sourceStr = formatDiagnosticsSource(mPreferences.getLastApplySource());
            String statusStr = formatDiagnosticsStatus(mPreferences.getLastApplyStatus(), mPreferences.getLastApplyDetail());
            lastApplyLine = mContext.getString(R.string.diagnostics_last_value, timeStr, sourceStr, statusStr);
        }

        String message = mContext.getString(R.string.diagnostics_dialog_message, batteryLine, alarmLine, lastApplyLine);

        AlertDialog.Builder builder = new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_diagnostics_title)
                .setMessage(message)
                .setPositiveButton(R.string.diagnostics_apply_now, (dialog, which) -> {
                    TriggerUtil.applyNow(mContext, "manual");
                    Toast.makeText(mContext, R.string.diagnostics_apply_triggered, Toast.LENGTH_SHORT).show();
                    if (getView() != null) {
                        getView().postDelayed(this::updateDiagnosticsSummary, 600L);
                    }
                })
                .setNegativeButton(R.string.diagnostics_close, null);

        if (!ignoringBattery) {
            builder.setNeutralButton(R.string.diagnostics_open_battery, (dialog, which) -> openBatterySettings());
        } else if (needsExactAlarm) {
            builder.setNeutralButton(R.string.diagnostics_open_alarm, (dialog, which) -> openExactAlarmSettings());
        } else {
            builder.setNeutralButton(R.string.related_app_info, (dialog, which) ->
                    safeStartActivityWithFallbacks(new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", mContext.getPackageName(), null))));
        }

        builder.show();
    }

    private String formatTimestamp(long timeMs) {
        Date date = new Date(timeMs);
        String datePart = DateFormat.getMediumDateFormat(mContext).format(date);
        String timePart = DateFormat.getTimeFormat(mContext).format(date);
        return timePart + " · " + datePart;
    }

    private String formatDiagnosticsSource(String source) {
        if (source == null) return mContext.getString(R.string.diagnostics_source_unknown);
        switch (source) {
            case "theme":
                return mContext.getString(R.string.diagnostics_source_theme);
            case "time":
                return mContext.getString(R.string.diagnostics_source_time);
            case "sun":
                return mContext.getString(R.string.diagnostics_source_sun);
            case "power_save":
                return mContext.getString(R.string.diagnostics_source_power_save);
            case "boot":
                return mContext.getString(R.string.diagnostics_source_boot);
            case "screen_off":
                return mContext.getString(R.string.diagnostics_source_screen_off);
            case "tile":
                return mContext.getString(R.string.diagnostics_source_tile);
            case "routine":
                return mContext.getString(R.string.diagnostics_source_routine);
            case "manual":
            case "wallpaper_edit":
                return mContext.getString(R.string.diagnostics_source_manual);
            default:
                return mContext.getString(R.string.diagnostics_source_unknown);
        }
    }

    private String formatDiagnosticsStatus(String status, String detail) {
        if (Preferences.STATUS_SUCCESS.equals(status)) {
            return mContext.getString(R.string.diagnostics_status_success);
        } else if (Preferences.STATUS_WAITING_SCREEN_OFF.equals(status)) {
            return mContext.getString(R.string.diagnostics_status_waiting_screen_off);
        } else if (Preferences.STATUS_PAUSED.equals(status)) {
            return mContext.getString(R.string.diagnostics_status_paused);
        } else if (Preferences.STATUS_SKIPPED.equals(status)) {
            return mContext.getString(R.string.diagnostics_status_skipped);
        } else if (Preferences.STATUS_ERROR.equals(status)) {
            if (detail != null && !detail.isEmpty()) {
                return mContext.getString(R.string.diagnostics_status_error_detail, detail);
            }
            return mContext.getString(R.string.diagnostics_status_error);
        }
        return mContext.getString(R.string.diagnostics_last_none);
    }

    private void openBatterySettings() {
        safeStartActivityWithFallbacks(
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", mContext.getPackageName(), null))
        );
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

    private boolean canOpenSamsungWallpaperAndStyle() {
        if (mContext == null) return false;
        PackageManager pm = mContext.getPackageManager();
        if (pm == null) return false;
        ResolveInfo resolved = pm.resolveActivity(new Intent(SAMSUNG_WALLPAPER_SETTING_ACTION), 0);
        if (resolved == null || resolved.activityInfo == null) {
            return false;
        }
        ActivityInfo ai = resolved.activityInfo;
        return ai.enabled && ai.exported && ai.permission == null;
    }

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
            if (!mPreferences.isStaticOnlyMode()) {
                mRelativeLinkCard.addButton(
                        mContext.getString(R.string.related_set_live_wallpaper),
                        v -> {
                            if (mPreferences.isStaticOnlyMode()) {
                                Toast.makeText(mContext, R.string.static_only_live_disabled_toast, Toast.LENGTH_LONG).show();
                            } else {
                                promptActivateLiveWallpaper();
                            }
                        }
                );
            }
            mRelativeLinkCard.addButton(
                    mContext.getString(R.string.related_display_settings),
                    v -> safeStartActivityWithFallbacks(new Intent(Settings.ACTION_DISPLAY_SETTINGS))
            );
            if (canOpenSamsungWallpaperAndStyle()) {
                mRelativeLinkCard.addButton(
                        mContext.getString(R.string.related_wallpaper_and_style),
                        v -> safeStartActivityWithFallbacks(new Intent(SAMSUNG_WALLPAPER_SETTING_ACTION))
                );
            }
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

    /**
     * Pure-Java SAF CreateDocument contract targeting application/zip cleanly on AndroidX Activity 1.2.4.
     */
    private static class CreateZipBackupContract extends ActivityResultContract<String, Uri> {
        @NonNull
        @Override
        public Intent createIntent(@NonNull Context context, @NonNull String input) {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/zip");
            intent.putExtra(Intent.EXTRA_TITLE, input);
            return intent;
        }

        @Nullable
        @Override
        public Uri parseResult(int resultCode, @Nullable Intent intent) {
            if (resultCode != Activity.RESULT_OK || intent == null) {
                return null;
            }
            return intent.getData();
        }
    }
}
