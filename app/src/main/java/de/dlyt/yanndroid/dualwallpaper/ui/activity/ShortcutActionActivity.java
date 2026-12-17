package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperTileService;
import de.dlyt.yanndroid.dualwallpaper.utils.TriggerUtil;

/**
 * Translucent, zero-UI trampoline Activity invoked by static Android App Shortcuts
 * (launcher long-press and Samsung Modes & Routines -> "Open an app or do an app action").
 * Executes the requested wallpaper action asynchronously, updates Diagnostics & Quick Settings Tile,
 * shows a brief Toast confirmation, and finishes immediately without leaving a recents card.
 */
public class ShortcutActionActivity extends Activity {

    public static final String ACTION_APPLY_LIGHT = "de.dlyt.yanndroid.dualwallpaper.action.APPLY_LIGHT";
    public static final String ACTION_APPLY_DARK = "de.dlyt.yanndroid.dualwallpaper.action.APPLY_DARK";
    public static final String ACTION_TOGGLE_AUTOMATION = "de.dlyt.yanndroid.dualwallpaper.action.TOGGLE_AUTOMATION";
    public static final String ACTION_REAPPLY_CURRENT = "de.dlyt.yanndroid.dualwallpaper.action.REAPPLY_CURRENT";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleAction(getIntent());
        finish();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            //noinspection deprecation
            overridePendingTransition(0, 0);
        }
    }

    private void handleAction(@Nullable Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        Context appContext = getApplicationContext();

        switch (action) {
            case ACTION_APPLY_LIGHT:
                TriggerUtil.applyForcedProfile(appContext, false, "routine");
                Toast.makeText(appContext, R.string.shortcut_toast_applied_light, Toast.LENGTH_SHORT).show();
                break;

            case ACTION_APPLY_DARK:
                TriggerUtil.applyForcedProfile(appContext, true, "routine");
                Toast.makeText(appContext, R.string.shortcut_toast_applied_dark, Toast.LENGTH_SHORT).show();
                break;

            case ACTION_TOGGLE_AUTOMATION: {
                Preferences prefs = new Preferences(appContext);
                boolean nextEnabled = !prefs.isEnabled();
                prefs.setEnabled(nextEnabled);
                if (nextEnabled) {
                    TriggerUtil.ensureTriggersSynced(appContext);
                    TriggerUtil.applyNow(appContext, "routine");
                    Toast.makeText(appContext, R.string.shortcut_toast_automation_on, Toast.LENGTH_SHORT).show();
                } else {
                    TriggerUtil.stopAll(appContext);
                    prefs.recordApplyEvent("routine", Preferences.STATUS_PAUSED, "");
                    Toast.makeText(appContext, R.string.shortcut_toast_automation_off, Toast.LENGTH_SHORT).show();
                }
                DualWallpaperTileService.requestUpdate(appContext);
                break;
            }

            case ACTION_REAPPLY_CURRENT:
                TriggerUtil.applyNow(appContext, "routine");
                DualWallpaperTileService.requestUpdate(appContext);
                Toast.makeText(appContext, R.string.shortcut_toast_reapplied, Toast.LENGTH_SHORT).show();
                break;

            default:
                break;
        }
    }
}
