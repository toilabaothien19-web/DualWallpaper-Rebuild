package de.dlyt.yanndroid.dualwallpaper.ui.fragment;

import android.app.Activity;
import android.content.ActivityNotFoundException;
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
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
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
    private Preference mLiveWallpaperStatusPreference;
    private Preference mExactAlarmStatusPreference;
    private SwitchPreferenceCompat mApplyHomePref;
    private SwitchPreferenceCompat mApplyLockPref;
    private SwitchPreferenceCompat mWaitScreenOffPref;
    private SwitchPreferenceCompat mFoldableSeparatePref;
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
        mExactAlarmStatusPreference = findPreference("exact_alarm_status");
        mApplyHomePref = findPreference(Preferences.KEY_APPLY_HOME_ENABLED);
        mApplyLockPref = findPreference(Preferences.KEY_APPLY_LOCK_ENABLED);
        mWaitScreenOffPref = findPreference(Preferences.KEY_WAIT_FOR_SCREEN_OFF);
        mFoldableSeparatePref = findPreference(Preferences.KEY_FOLDABLE_SEPARATE_DISPLAYS);
        mDiagnosticsPreference = findPreference("diagnostics");
        Preference modesRoutinesPref = findPreference("modes_routines_guide");
        Preference backupExportPref = findPreference("backup_export");
        Preference backupImportPref = findPreference("backup_import");

        if (mSwitchBarPreference != null) {
            mSwitchBarPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enabled = Boolean.TRUE.equals(newValue);
                mPreferences.setEnabled(enabled);
                if (enabled) {
                    if (mPreferences.changeWithTheme()) {
                        TriggerUtil.startThemeTrigger(mContext);
                        if (!TriggerUtil.isLiveWallpaperActive(mContext)) {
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
                boolean isThemeMode = Preferences.MODE_THEME.equals(newValue);
                if (mSchedulePreference != null) {
                    mSchedulePreference.setVisible(!isThemeMode);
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

        if (mSchedulePreference != null) {
            mSchedulePreference.setVisible(!mPreferences.changeWithTheme());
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
                            if (mPreferences.isEnabled() && !mPreferences.changeWithTheme()) {
                                TriggerUtil.startTimeTrigger(mContext);
                            }
                        }).show();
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
            } else if (mPreferences.changeWithTheme() && TriggerUtil.isLiveWallpaperActive(mContext)) {
                TriggerUtil.startThemeTrigger(mContext);
            } else if (!mPreferences.changeWithTheme()) {
                TimeTrigger.scheduleAlarms(mContext);
            }
        }
        setRelativeLinkCard();
    }

    private void syncUiFromPreferences() {
        if (mSwitchBarPreference != null) {
            mSwitchBarPreference.setChecked(mPreferences.isEnabled());
        }
        if (mModePreference != null) {
            mModePreference.setValue(mPreferences.getServiceMode());
        }
        if (mSchedulePreference != null) {
            mSchedulePreference.setVisible(!mPreferences.changeWithTheme());
            mSchedulePreference.setSummary(getScheduleSummary(
                    mContext, mPreferences.getScheduleStart(), mPreferences.getScheduleEnd()));
        }
        if (mApplyHomePref != null) {
            mApplyHomePref.setChecked(mPreferences.isApplyHomeEnabled());
        }
        if (mApplyLockPref != null) {
            mApplyLockPref.setChecked(mPreferences.isApplyLockEnabled());
        }
        if (mWaitScreenOffPref != null) {
            mWaitScreenOffPref.setChecked(mPreferences.isWaitForScreenOff());
        }
        if (mFoldableSeparatePref != null && mFoldableSeparatePref.isVisible()) {
            mFoldableSeparatePref.setChecked(mPreferences.isFoldableSeparateDisplays());
        }
        updateStatusPreferences(mPreferences.isEnabled(), mPreferences.changeWithTheme());
        updateDiagnosticsSummary();
    }

    private void showModesRoutinesGuideDialog() {
        if (mContext == null) return;
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.preference_modes_routines_title)
                .setMessage(R.string.modes_routines_guide_message)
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
            mRelativeLinkCard.addButton(
                    mContext.getString(R.string.related_set_live_wallpaper),
                    v -> promptActivateLiveWallpaper()
            );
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
