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
 * Quick Settings Tile directly synced with the main On/Off switch bar in MainActivity,
 * allowing one-tap toggle of DualWallpaper automation from One UI / Android Quick Settings.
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
        boolean nextEnabled = !prefs.isEnabled();
        prefs.setEnabled(nextEnabled);
        if (nextEnabled) {
            TriggerUtil.ensureTriggersSynced(this);
            TriggerUtil.applyNow(this, "tile");
        } else {
            TriggerUtil.stopAll(this);
            prefs.recordApplyEvent("tile", Preferences.STATUS_PAUSED, "");
        }
        updateTileState();
    }

    private void updateTileState() {
        Tile tile = getQsTile();
        if (tile == null) return;

        Preferences prefs = new Preferences(this);
        tile.setLabel(getString(R.string.qs_tile_label));

        if (prefs.isEnabled()) {
            tile.setState(Tile.STATE_ACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle(getString(R.string.qs_tile_active));
            }
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle(getString(R.string.qs_tile_disabled));
            }
        }
        tile.updateTile();
    }
}
