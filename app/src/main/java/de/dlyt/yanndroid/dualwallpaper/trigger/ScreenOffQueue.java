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
 *
 * Guarantees:
 * - Registers at most ONE ACTION_SCREEN_OFF BroadcastReceiver on ApplicationContext (with
 *   Context.RECEIVER_NOT_EXPORTED on API 33+) strictly while pending_apply == true.
 * - Unregisters immediately on cancel(), manual actions, pause, or after screen off.
 * - Waits a cancellable 600ms settle delay after ACTION_SCREEN_OFF; if the screen wakes up
 *   during the delay, keeps pending_apply == true and re-arms for the next screen off.
 * - When the screen stays off, re-reads the latest getEffectiveNightMode() (never a stale
 *   queued value), clears pending_apply, and applies both Home and Lock wallpapers.
 * - Supports recovery via recoverIfPending() after service or process restarts.
 */
public class ScreenOffQueue {

    public static final long SCREEN_OFF_SETTLE_DELAY_MS = 600L;

    public enum PostDelayAction {
        ABORT_CANCELLED_OR_PAUSED,
        REARM_SCREEN_WOKE_UP,
        APPLY_LATEST_NOW
    }

    private static final Object LOCK = new Object();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static BroadcastReceiver sReceiver;
    private static Runnable sDelayedApplyRunnable;

    private ScreenOffQueue() {
    }

    /**
     * Pure JVM-testable state-machine decision evaluated after the 600ms post-screen-off delay.
     */
    public static PostDelayAction decidePostDelayAction(boolean enabled,
                                                        boolean automationPaused,
                                                        boolean pendingApply,
                                                        boolean isDeviceInteractive) {
        if (!enabled || automationPaused || !pendingApply) {
            return PostDelayAction.ABORT_CANCELLED_OR_PAUSED;
        }
        if (isDeviceInteractive) {
            return PostDelayAction.REARM_SCREEN_WOKE_UP;
        }
        return PostDelayAction.APPLY_LATEST_NOW;
    }

    public static void enqueue(Context context, boolean targetDark, String source) {
        if (context == null) return;
        final Context appContext = context.getApplicationContext();
        Preferences prefs = new Preferences(appContext);
        prefs.setPendingScreenOffApply(targetDark, source);
        prefs.recordApplyEvent(source, Preferences.STATUS_WAITING_SCREEN_OFF, "");
        ensureReceiverRegistered(appContext);
    }

    /**
     * Cancels any pending 600ms runnable, unregisters the ACTION_SCREEN_OFF receiver,
     * and clears pending_apply in SharedPreferences so no stale pending switch can fire later.
     */
    public static void cancel(Context context) {
        Context appContext = context != null ? context.getApplicationContext() : null;
        synchronized (LOCK) {
            cancelDelayedLocked();
            unregisterReceiverLocked(appContext);
        }
        if (appContext != null) {
            new Preferences(appContext).setPendingApply(false);
        }
    }

    /**
     * Recovers a pending screen-off transition if the process or DualWallpaperService restarted
     * while pending_apply == true: applies immediately if the screen is already off or the option
     * was disabled, otherwise re-arms the single ACTION_SCREEN_OFF receiver.
     */
    public static void recoverIfPending(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        Preferences prefs = new Preferences(appContext);
        if (!prefs.isPendingApply()) {
            return;
        }
        if (!prefs.isEnabled() || prefs.isAutomationPaused()) {
            cancel(appContext);
            return;
        }
        if (!prefs.isWaitForScreenOff() || !DeviceUtil.isDeviceInteractive(appContext)) {
            boolean latestDark = prefs.getEffectiveNightMode(appContext);
            cancel(appContext);
            new WallpaperUtil(appContext).applyWallpapersAsync(latestDark, true, "screen_off", true, null);
        } else {
            ensureReceiverRegistered(appContext);
        }
    }

    private static void ensureReceiverRegistered(Context appContext) {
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
        PostDelayAction action = decidePostDelayAction(
                prefs.isEnabled(),
                prefs.isAutomationPaused(),
                prefs.isPendingApply(),
                DeviceUtil.isDeviceInteractive(appContext)
        );

        if (action == PostDelayAction.ABORT_CANCELLED_OR_PAUSED) {
            cancel(appContext);
            return;
        }

        boolean latestDark = prefs.getEffectiveNightMode(appContext);
        String source = prefs.getPendingTriggerSource();
        if (source == null || source.isEmpty()) {
            source = "screen_off";
        }

        if (action == PostDelayAction.REARM_SCREEN_WOKE_UP) {
            // User woke the screen back up within the 600ms settle window: keep pending_apply and re-arm.
            enqueue(appContext, latestDark, source);
            return;
        }

        // Screen stayed off -> clear pending_apply & receiver, then apply the LATEST effective mode now.
        cancel(appContext);
        new WallpaperUtil(appContext).applyWallpapersAsync(latestDark, true, "screen_off", true, null);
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
