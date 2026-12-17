package de.dlyt.yanndroid.dualwallpaper;

import org.junit.Test;

import de.dlyt.yanndroid.dualwallpaper.Preferences.ManualModeOverride;
import de.dlyt.yanndroid.dualwallpaper.trigger.ScreenOffQueue;
import de.dlyt.yanndroid.dualwallpaper.trigger.ScreenOffQueue.PostDelayAction;
import de.dlyt.yanndroid.dualwallpaper.ui.activity.ShortcutActionActivity;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PreferencesOverrideTest {

    @Test
    public void toggleModeShortcut_flipsEffectiveLightAndDark() {
        assertTrue(ShortcutActionActivity.computeToggledNightMode(false));
        assertFalse(ShortcutActionActivity.computeToggledNightMode(true));
    }

    @Test
    public void resolveEffectiveNightMode_honorsManualOverrideOppositeOfSystemNightMode() {
        // System is Light (false), user taps "Apply Dark" shortcut -> effective mode MUST be Dark (true)
        assertTrue(Preferences.resolveEffectiveNightMode(ManualModeOverride.DARK, false));
        // System is Dark (true), user taps "Apply Light" shortcut -> effective mode MUST be Light (false)
        assertFalse(Preferences.resolveEffectiveNightMode(ManualModeOverride.LIGHT, true));

        // Override matching system state also returns expected mode
        assertTrue(Preferences.resolveEffectiveNightMode(ManualModeOverride.DARK, true));
        assertFalse(Preferences.resolveEffectiveNightMode(ManualModeOverride.LIGHT, false));

        // NONE (or null) falls back to the active trigger (Device Theme / Time Schedule)
        assertTrue(Preferences.resolveEffectiveNightMode(ManualModeOverride.NONE, true));
        assertFalse(Preferences.resolveEffectiveNightMode(ManualModeOverride.NONE, false));
        assertTrue(Preferences.resolveEffectiveNightMode(null, true));
        assertFalse(Preferences.resolveEffectiveNightMode(null, false));
    }

    @Test
    public void shouldClearManualOverrideOnSystemNight_preservesOnSameNightAndClearsOnRealChange() {
        // Unknown baseline (-1): do not spuriously clear override
        assertFalse(Preferences.shouldClearManualOverrideOnSystemNight(-1, false));
        assertFalse(Preferences.shouldClearManualOverrideOnSystemNight(-1, true));

        // Same OS Night Mode re-observed (redraw, rotation, fold, Material You event) -> KEEP override
        assertFalse(Preferences.shouldClearManualOverrideOnSystemNight(0, false));
        assertFalse(Preferences.shouldClearManualOverrideOnSystemNight(1, true));

        // Genuine OS Night Mode toggle (Light -> Dark or Dark -> Light) -> CLEAR override
        assertTrue(Preferences.shouldClearManualOverrideOnSystemNight(0, true));
        assertTrue(Preferences.shouldClearManualOverrideOnSystemNight(1, false));
    }

    @Test
    public void resolveDisplayedNightMode_holdsLastAppliedWhileWaitingForScreenOff() {
        // OS switched to Dark (effective=true), Wait-for-Screen-Off is ON and pending_apply is true,
        // last applied wallpaper was Light (0) -> Home Engine MUST keep showing Light (false)
        assertFalse(Preferences.resolveDisplayedNightMode(true, true, true, 0, false));

        // OS switched to Light (effective=false), last applied was Dark (1) -> MUST keep showing Dark (true)
        assertTrue(Preferences.resolveDisplayedNightMode(false, true, true, 1, false));

        // Once pending_apply clears (after screen off or manual action) -> switches immediately to effective
        assertTrue(Preferences.resolveDisplayedNightMode(true, true, false, 0, false));
        assertFalse(Preferences.resolveDisplayedNightMode(false, true, false, 1, false));

        // Once user disables wait_for_screen_off -> switches immediately to effective
        assertTrue(Preferences.resolveDisplayedNightMode(true, false, true, 0, false));

        // Preview mode always reflects effective mode immediately
        assertTrue(Preferences.resolveDisplayedNightMode(true, true, true, 0, true));

        // Unknown lastApplied (-1) falls back to effective
        assertTrue(Preferences.resolveDisplayedNightMode(true, true, true, -1, false));
    }

    @Test
    public void screenOffQueuePostDelayDecision_handlesWakeCancelPauseAndApply() {
        // Screen stayed off, enabled, pending -> apply latest mode now
        assertEquals(PostDelayAction.APPLY_LATEST_NOW,
                ScreenOffQueue.decidePostDelayAction(true, false, true, false));

        // Screen woke back up during the 600ms delay -> re-arm and keep pending_apply
        assertEquals(PostDelayAction.REARM_SCREEN_WOKE_UP,
                ScreenOffQueue.decidePostDelayAction(true, false, true, true));

        // Manual action cancelled pending_apply during the 600ms delay -> abort cleanly
        assertEquals(PostDelayAction.ABORT_CANCELLED_OR_PAUSED,
                ScreenOffQueue.decidePostDelayAction(true, false, false, false));

        // User paused automation -> abort cleanly
        assertEquals(PostDelayAction.ABORT_CANCELLED_OR_PAUSED,
                ScreenOffQueue.decidePostDelayAction(false, true, true, false));
    }

    @Test
    public void manualShortcut_bypassesWaitForScreenOffAndAutomationPaused() {
        // Manual action (forceManual=true) always bypasses Wait-for-Screen-Off even when interactive
        assertFalse(WallpaperUtil.shouldDeferForScreenOff(true, true, true));
        // Automatic trigger (forceManual=false) defers when wait_for_screen_off && screen interactive
        assertTrue(WallpaperUtil.shouldDeferForScreenOff(true, true, false));
        // Automatic trigger applies immediately when screen is already off
        assertFalse(WallpaperUtil.shouldDeferForScreenOff(true, false, false));

        // Manual action bypasses automation_paused
        assertFalse(WallpaperUtil.shouldSkipBecausePaused(true, true));
        // Automatic trigger stays blocked while paused
        assertTrue(WallpaperUtil.shouldSkipBecausePaused(true, false));
    }

    @Test
    public void resolveEffectiveNightMode_powerSaveDarkModePrecedence() {
        // Power Save ON + feature enabled + not paused -> forces Dark even when trigger is Light
        assertTrue(Preferences.resolveEffectiveNightMode(
                ManualModeOverride.NONE, false, true, true, false));

        // Power Save OFF -> returns to Light trigger
        assertFalse(Preferences.resolveEffectiveNightMode(
                ManualModeOverride.NONE, false, true, false, false));

        // Feature disabled while Power Save ON -> does not force Dark
        assertFalse(Preferences.resolveEffectiveNightMode(
                ManualModeOverride.NONE, false, false, true, false));

        // Paused automation while Power Save ON -> does not force Dark
        assertFalse(Preferences.resolveEffectiveNightMode(
                ManualModeOverride.NONE, false, true, true, true));

        // Explicit manual LIGHT shortcut override still wins over Power Save Dark Mode
        assertFalse(Preferences.resolveEffectiveNightMode(
                ManualModeOverride.LIGHT, false, true, true, false));
    }

    @Test
    public void sanitizeServiceMode_preservesThemeTimeAndSunModes() {
        assertEquals(Preferences.MODE_THEME, Preferences.sanitizeServiceMode("0"));
        assertEquals(Preferences.MODE_TIME, Preferences.sanitizeServiceMode("1"));
        assertEquals(Preferences.MODE_SUN, Preferences.sanitizeServiceMode("2"));
        assertEquals(Preferences.MODE_THEME, Preferences.sanitizeServiceMode("99"));
        assertEquals(Preferences.MODE_THEME, Preferences.sanitizeServiceMode(null));
    }
}
