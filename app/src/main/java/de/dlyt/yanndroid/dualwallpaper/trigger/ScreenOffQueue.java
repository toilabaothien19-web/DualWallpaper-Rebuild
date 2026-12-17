package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;

/**
 * Battery-friendly, zero-polling coordinator for "Wait for Screen Off".
 * Dynamically registers an ACTION_SCREEN_OFF BroadcastReceiver ONLY while a wallpaper transition
 * is actively deferred, unregisters immediately when screen turns off or is cancelled, waits a
 * safe 600ms settle delay, re-verifies the screen is still off, and applies the queued wallpaper.
 */
public class ScreenOffQueue {

    public static final long SCREEN_OFF_SETTLE_DELAY_MS = 600L;

    private static final Object LOCK = new Object();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static BroadcastReceiver sReceiver;
    private static Runnable sDelayedApplyRunnable;

    private ScreenOffQueue() {
    }

    public static void enqueue(Context context, boolean targetDark, String source) {
        if (context == null) return;
        final Context appContext = context.getApplicationContext();
        Preferences prefs = new Preferences(appContext);
        prefs.setPendingScreenOffApply(targetDark, source);
        prefs.recordApplyEvent(source, Preferences.STATUS_WAITING_SCREEN_OFF, "");

        synchronized (LOCK) {
            cancelDelayedLocked();
            if (sReceiver != null) {
                return;
            }
            sReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent == null || !Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                        return;
                    }
                    onScreenTurnedOff(appContext);
                }
            };
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(sReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    appContext.registerReceiver(sReceiver, filter);
                }
            } catch (RuntimeException e) {
                sReceiver = null;
            }
        }
    }

    public static void cancel(Context context) {
        synchronized (LOCK) {
            cancelDelayedLocked();
            unregisterReceiverLocked(context != null ? context.getApplicationContext() : null);
        }
    }

    private static void onScreenTurnedOff(Context appContext) {
        synchronized (LOCK) {
            unregisterReceiverLocked(appContext);
            cancelDelayedLocked();
            sDelayedApplyRunnable = () -> executeAfterDelay(appContext);
            MAIN_HANDLER.postDelayed(sDelayedApplyRunnable, SCREEN_OFF_SETTLE_DELAY_MS);
        }
    }

    private static void executeAfterDelay(Context appContext) {
        synchronized (LOCK) {
            sDelayedApplyRunnable = null;
        }
        Preferences prefs = new Preferences(appContext);
        if (!prefs.isEnabled() || prefs.isAutomationPaused()) {
            prefs.setPendingApply(false);
            return;
        }

        int pendingDark = prefs.getPendingTargetDark();
        boolean targetDark = pendingDark >= 0 ? (pendingDark == 1) : prefs.isDesiredDarkMode(appContext);
        String source = prefs.getPendingTriggerSource();
        if (source == null || source.isEmpty()) {
            source = "screen_off";
        }

        // If the user woke the screen back up within the 600ms settle window, re-arm instead of stuttering.
        if (DeviceUtil.isDeviceInteractive(appContext)) {
            enqueue(appContext, targetDark, source);
            return;
        }

        prefs.setPendingApply(false);
        new WallpaperUtil(appContext).applyWallpapersAsync(targetDark, true, "screen_off", true, null);
    }

    private static void cancelDelayedLocked() {
        if (sDelayedApplyRunnable != null) {
            MAIN_HANDLER.removeCallbacks(sDelayedApplyRunnable);
            sDelayedApplyRunnable = null;
        }
    }

    private static void unregisterReceiverLocked(Context appContext) {
        if (sReceiver != null && appContext != null) {
            try {
                appContext.unregisterReceiver(sReceiver);
            } catch (IllegalArgumentException ignored) {
            }
        }
        sReceiver = null;
    }
}
