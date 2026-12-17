package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.annotation.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperTileService;
import de.dlyt.yanndroid.dualwallpaper.utils.TriggerUtil;

/**
 * Translucent, zero-UI trampoline Activity invoked by static Android App Shortcuts
 * (launcher long-press and Samsung Modes & Routines -> "Open an app or do an app action").
 *
 * Waits for the background wallpaper apply + DualWallpaperService refresh to finish (with a
 * safety timeout) before showing the confirmation Toast and calling finish(), preventing
 * Samsung One UI battery optimization from freezing the process mid-execution.
 */
public class ShortcutActionActivity extends Activity {

    public static final String ACTION_TOGGLE_MODE = "de.dlyt.yanndroid.dualwallpaper.action.TOGGLE_MODE";
    public static final String ACTION_APPLY_LIGHT = "de.dlyt.yanndroid.dualwallpaper.action.APPLY_LIGHT";
    public static final String ACTION_APPLY_DARK = "de.dlyt.yanndroid.dualwallpaper.action.APPLY_DARK";
    public static final String ACTION_TOGGLE_AUTOMATION = "de.dlyt.yanndroid.dualwallpaper.action.TOGGLE_AUTOMATION";
    public static final String ACTION_REAPPLY_CURRENT = "de.dlyt.yanndroid.dualwallpaper.action.REAPPLY_CURRENT";

    private static final long FINISH_TIMEOUT_MS = 3500L;

    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean mCompleted = new AtomicBoolean(false);
    private Runnable mTimeoutRunnable;

    /**
     * Pure JVM-testable helper returning the flipped target night mode for ACTION_TOGGLE_MODE.
     */
    public static boolean computeToggledNightMode(boolean currentEffectiveDark) {
        return !currentEffectiveDark;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleAction(getIntent());
    }

    @Override
    protected void onDestroy() {
        if (mTimeoutRunnable != null) {
            mMainHandler.removeCallbacks(mTimeoutRunnable);
            mTimeoutRunnable = null;
        }
        super.onDestroy();
    }

    private void handleAction(@Nullable Intent intent) {
        if (intent == null || intent.getAction() == null) {
            finishQuietly();
            return;
        }
        final String action = intent.getAction();
        final Context appContext = getApplicationContext();

        switch (action) {
            case ACTION_TOGGLE_MODE: {
                Preferences prefs = new Preferences(appContext);
                boolean nextDark = computeToggledNightMode(prefs.getEffectiveNightMode(appContext));
                int toastRes = nextDark ? R.string.shortcut_toast_switched_dark : R.string.shortcut_toast_switched_light;
                armSafetyTimeout(appContext, toastRes);
                TriggerUtil.applyForcedProfile(appContext, nextDark, "routine",
                        () -> completeWithToast(appContext, toastRes));
                break;
            }

            case ACTION_APPLY_LIGHT:
                armSafetyTimeout(appContext, R.string.shortcut_toast_applied_light);
                TriggerUtil.applyForcedProfile(appContext, false, "routine",
                        () -> completeWithToast(appContext, R.string.shortcut_toast_applied_light));
                break;

            case ACTION_APPLY_DARK:
                armSafetyTimeout(appContext, R.string.shortcut_toast_applied_dark);
                TriggerUtil.applyForcedProfile(appContext, true, "routine",
                        () -> completeWithToast(appContext, R.string.shortcut_toast_applied_dark));
                break;

            case ACTION_TOGGLE_AUTOMATION: {
                Preferences prefs = new Preferences(appContext);
                boolean nextEnabled = !prefs.isEnabled();
                prefs.setEnabled(nextEnabled);
                DualWallpaperTileService.requestUpdate(appContext);
                if (nextEnabled) {
                    TriggerUtil.ensureTriggersSynced(appContext);
                    armSafetyTimeout(appContext, R.string.shortcut_toast_automation_on);
                    TriggerUtil.applyNow(appContext, "routine",
                            () -> completeWithToast(appContext, R.string.shortcut_toast_automation_on));
                } else {
                    TriggerUtil.stopAll(appContext);
                    prefs.recordApplyEvent("routine", Preferences.STATUS_PAUSED, "");
                    completeWithToast(appContext, R.string.shortcut_toast_automation_off);
                }
                break;
            }

            case ACTION_REAPPLY_CURRENT:
                armSafetyTimeout(appContext, R.string.shortcut_toast_reapplied);
                TriggerUtil.applyNow(appContext, "routine", () -> {
                    DualWallpaperTileService.requestUpdate(appContext);
                    completeWithToast(appContext, R.string.shortcut_toast_reapplied);
                });
                break;

            default:
                finishQuietly();
                break;
        }
    }

    private void armSafetyTimeout(Context appContext, int toastRes) {
        mTimeoutRunnable = () -> completeWithToast(appContext, toastRes);
        mMainHandler.postDelayed(mTimeoutRunnable, FINISH_TIMEOUT_MS);
    }

    private void completeWithToast(Context appContext, int toastRes) {
        if (!mCompleted.compareAndSet(false, true)) {
            return;
        }
        mMainHandler.post(() -> {
            if (mTimeoutRunnable != null) {
                mMainHandler.removeCallbacks(mTimeoutRunnable);
                mTimeoutRunnable = null;
            }
            Toast.makeText(appContext, toastRes, Toast.LENGTH_SHORT).show();
            finishQuietly();
        });
    }

    private void finishQuietly() {
        if (!isFinishing() && !isDestroyed()) {
            finish();
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                //noinspection deprecation
                overridePendingTransition(0, 0);
            }
        }
    }
}
