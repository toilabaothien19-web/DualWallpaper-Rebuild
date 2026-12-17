package de.dlyt.yanndroid.dualwallpaper;

import org.junit.Test;

import de.dlyt.yanndroid.dualwallpaper.Preferences.ManualModeOverride;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PreferencesOverrideTest {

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
    public void manualShortcut_bypassesWaitForScreenOffAndAutomationPaused() {
        // Even with Wait-for-Screen-Off enabled and screen interactive, manual shortcut (forceManual=true)
        // must apply immediately instead of queueing.
        assertFalse(WallpaperUtil.shouldDeferForScreenOff(true, true, true));
        // Automatic trigger (forceManual=false) still respects Wait-for-Screen-Off
        assertTrue(WallpaperUtil.shouldDeferForScreenOff(true, true, false));

        // Even while automation is paused, manual shortcut (forceManual=true) must still execute
        assertFalse(WallpaperUtil.shouldSkipBecausePaused(true, true));
        // Automatic trigger (forceManual=false) stays blocked while paused
        assertTrue(WallpaperUtil.shouldSkipBecausePaused(true, false));
    }
}
