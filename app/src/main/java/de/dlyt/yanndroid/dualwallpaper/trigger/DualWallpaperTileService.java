package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.utils.TriggerUtil;

/**
 * Quick Settings Tile allowing instant Pause / Resume of DualWallpaper automation
 * directly from the One UI / Android Quick Settings panel.
 */
public class DualWallpaperTileService extends TileService {

    public static void requestUpdate(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        try {
            TileService.requestListeningState(appContext,
                    new ComponentName(appContext, DualWallpaperTileService.class));
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileState();
    }

    @Override
    public void onClick() {
        super.onClick();
        Preferences prefs = new Preferences(this);
        if (!prefs.isEnabled()) {
            prefs.setEnabled(true);
            prefs.setAutomationPaused(false);
            TriggerUtil.ensureTriggersSynced(this);
        } else {
            boolean nextPaused = !prefs.isAutomationPaused();
            prefs.setAutomationPaused(nextPaused);
            if (nextPaused) {
                ScreenOffQueue.cancel(this);
                prefs.recordApplyEvent("tile", Preferences.STATUS_PAUSED, "");
            } else {
                TriggerUtil.applyNow(this, "tile");
            }
        }
        updateTileState();
    }

    private void updateTileState() {
        Tile tile = getQsTile();
        if (tile == null) return;

        Preferences prefs = new Preferences(this);
        tile.setLabel(getString(R.string.qs_tile_label));

        if (!prefs.isEnabled()) {
            tile.setState(Tile.STATE_INACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle(getString(R.string.qs_tile_disabled));
            }
        } else if (prefs.isAutomationPaused()) {
            tile.setState(Tile.STATE_INACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle(getString(R.string.qs_tile_paused));
            }
        } else {
            tile.setState(Tile.STATE_ACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle(getString(R.string.qs_tile_active));
            }
        }
        tile.updateTile();
    }
}
