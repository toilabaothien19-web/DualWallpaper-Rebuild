package de.dlyt.yanndroid.dualwallpaper.utils;

import org.junit.Test;

import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WallpaperUtilTest {

    @Test
    public void shouldApplySlot_respectsIndependentHomeAndLockToggles() {
        // Both enabled (default backward-compatible state)
        assertTrue(WallpaperUtil.shouldApplySlot(true, true, true));
        assertTrue(WallpaperUtil.shouldApplySlot(false, true, true));

        // Home enabled, Lock disabled -> never touch FLAG_LOCK
        assertTrue(WallpaperUtil.shouldApplySlot(true, true, false));
        assertFalse(WallpaperUtil.shouldApplySlot(false, true, false));

        // Home disabled, Lock enabled -> never touch FLAG_SYSTEM
        assertFalse(WallpaperUtil.shouldApplySlot(true, false, true));
        assertTrue(WallpaperUtil.shouldApplySlot(false, false, true));

        // Both disabled
        assertFalse(WallpaperUtil.shouldApplySlot(true, false, false));
        assertFalse(WallpaperUtil.shouldApplySlot(false, false, false));
    }

    @Test
    public void shouldDeferForScreenOff_onlyWhenEnabledInteractiveAndNotForced() {
        assertTrue(WallpaperUtil.shouldDeferForScreenOff(true, true, false));

        // Screen already off -> apply immediately
        assertFalse(WallpaperUtil.shouldDeferForScreenOff(true, false, false));
        // Option disabled -> apply immediately
        assertFalse(WallpaperUtil.shouldDeferForScreenOff(false, true, false));
        // Explicit manual / screen-off forced apply -> never re-defer
        assertFalse(WallpaperUtil.shouldDeferForScreenOff(true, true, true));
    }

    @Test
    public void shouldSkipBecausePaused_blocksAutomaticOnly() {
        assertTrue(WallpaperUtil.shouldSkipBecausePaused(true, false));
        assertFalse(WallpaperUtil.shouldSkipBecausePaused(true, true));
        assertFalse(WallpaperUtil.shouldSkipBecausePaused(false, false));
        assertFalse(WallpaperUtil.shouldSkipBecausePaused(false, true));
    }

    @Test
    public void wallpaperType_oppositeTheme_mapsSymmetrically() {
        assertEquals(WallpaperType.HOME_DARK, WallpaperType.HOME_LIGHT.oppositeTheme());
        assertEquals(WallpaperType.HOME_LIGHT, WallpaperType.HOME_DARK.oppositeTheme());
        assertEquals(WallpaperType.LOCK_DARK, WallpaperType.LOCK_LIGHT.oppositeTheme());
        assertEquals(WallpaperType.LOCK_LIGHT, WallpaperType.LOCK_DARK.oppositeTheme());
    }

    @Test
    public void shouldUseLiveServiceForHome_onlyWhenLiveActiveThemeModeAndNotStaticOnly() {
        assertTrue(WallpaperUtil.shouldUseLiveServiceForHome(true, true));
        assertTrue(WallpaperUtil.shouldUseLiveServiceForHome(true, true, false));
        assertFalse(WallpaperUtil.shouldUseLiveServiceForHome(true, true, true));
        assertFalse(WallpaperUtil.shouldUseLiveServiceForHome(true, false));
        assertFalse(WallpaperUtil.shouldUseLiveServiceForHome(false, true));
        assertFalse(WallpaperUtil.shouldUseLiveServiceForHome(false, false));
    }

    @Test
    public void shouldRefreshLiveHome_skipsRedundantRefreshWhenAlreadySynced() {
        // Opening MainActivity while Home already shows Light (0) with matching file stamp -> NO refresh
        assertFalse(WallpaperUtil.shouldRefreshLiveHome(false, false, true, 0, false));
        // Opening MainActivity while Home already shows Dark (1) with matching file stamp -> NO refresh
        assertFalse(WallpaperUtil.shouldRefreshLiveHome(false, false, true, 1, true));

        // Theme flipped Dark (1) -> Light (false) -> MUST refresh
        assertTrue(WallpaperUtil.shouldRefreshLiveHome(false, false, true, 1, false));
        // File timestamp changed (homeAlreadyApplied=false) -> MUST refresh
        assertTrue(WallpaperUtil.shouldRefreshLiveHome(false, false, false, 0, false));
        // Unknown lastApplied (-1) -> MUST refresh
        assertTrue(WallpaperUtil.shouldRefreshLiveHome(false, false, true, -1, false));
        // Explicit force or pendingApply -> MUST refresh
        assertTrue(WallpaperUtil.shouldRefreshLiveHome(true, false, true, 0, false));
        assertTrue(WallpaperUtil.shouldRefreshLiveHome(false, true, true, 0, false));
    }

    @Test
    public void shouldSkipNoOpAutoApply_onlySkipsNonForcedUnchangedSync() {
        // Unchanged automatic sync (e.g. MainActivity.onCreate) -> skip completely (no ScreenOffQueue, no Diagnostics)
        assertTrue(WallpaperUtil.shouldSkipNoOpAutoApply(false, false, false, false, false));

        // If either Home or Lock needs update -> proceed
        assertFalse(WallpaperUtil.shouldSkipNoOpAutoApply(false, false, false, true, false));
        assertFalse(WallpaperUtil.shouldSkipNoOpAutoApply(false, false, false, false, true));

        // Explicit manual / forced / pending apply -> never skipped
        assertFalse(WallpaperUtil.shouldSkipNoOpAutoApply(true, false, false, false, false));
        assertFalse(WallpaperUtil.shouldSkipNoOpAutoApply(false, true, false, false, false));
        assertFalse(WallpaperUtil.shouldSkipNoOpAutoApply(false, false, true, false, false));
    }
}
