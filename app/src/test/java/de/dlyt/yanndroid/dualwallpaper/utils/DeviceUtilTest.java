package de.dlyt.yanndroid.dualwallpaper.utils;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DeviceUtilTest {

    @Test
    public void normalizePortraitDimensions_landscapeInput_swapsToPortrait() {
        // Playing a game / watching horizontal video on a 1080x2400 phone reports 2400x1080.
        assertArrayEquals(new int[]{1080, 2400}, DeviceUtil.normalizePortraitDimensions(2400, 1080));
        assertArrayEquals(new int[]{1440, 3120}, DeviceUtil.normalizePortraitDimensions(3120, 1440));
    }

    @Test
    public void normalizePortraitDimensions_portraitInput_preserved() {
        assertArrayEquals(new int[]{1080, 2340}, DeviceUtil.normalizePortraitDimensions(1080, 2340));
        assertArrayEquals(new int[]{1440, 3088}, DeviceUtil.normalizePortraitDimensions(1440, 3088));
    }

    @Test
    public void normalizePortraitDimensions_squareOrFoldableInner_preserved() {
        assertArrayEquals(new int[]{1812, 2176}, DeviceUtil.normalizePortraitDimensions(2176, 1812));
        assertArrayEquals(new int[]{1800, 1800}, DeviceUtil.normalizePortraitDimensions(1800, 1800));
    }

    @Test
    public void normalizePortraitDimensions_invalidOrZero_returnsFallback() {
        int[] fallback = new int[]{DeviceUtil.FALLBACK_WIDTH, DeviceUtil.FALLBACK_HEIGHT};
        assertArrayEquals(fallback, DeviceUtil.normalizePortraitDimensions(0, 2400));
        assertArrayEquals(fallback, DeviceUtil.normalizePortraitDimensions(1080, 0));
        assertArrayEquals(fallback, DeviceUtil.normalizePortraitDimensions(-100, 2400));
        assertArrayEquals(fallback, DeviceUtil.normalizePortraitDimensions(-1, -1));
    }

    @Test
    public void isFoldableDisplayProfile_detectsFoldablesAndRejectsCandybar() {
        // Standard Galaxy S24 Ultra (single aspect ratio across refresh modes)
        assertFalse(DeviceUtil.isFoldableDisplayProfile(new int[][]{{1440, 3120}, {1080, 2340}}));
        assertFalse(DeviceUtil.isFoldableDisplayProfile(new int[][]{{1080, 2400}}));

        // Galaxy Z Fold dual displays (Cover 904x2316 + Main 1812x2176)
        assertTrue(DeviceUtil.isFoldableDisplayProfile(new int[][]{{904, 2316}, {1812, 2176}}));
        // Unfolded Z Fold inner screen alone (near-square 1812x2176)
        assertTrue(DeviceUtil.isFoldableDisplayProfile(new int[][]{{1812, 2176}}));
        // Galaxy Z Flip dual displays (Outer 720x748 + Main 1080x2640)
        assertTrue(DeviceUtil.isFoldableDisplayProfile(new int[][]{{720, 748}, {1080, 2640}}));
    }

    @Test
    public void isCoverDisplaySurface_classifiesZFoldAndZFlipDisplays() {
        // Z Fold Cover (narrow tall) vs Main (near-square)
        assertTrue(DeviceUtil.isCoverDisplaySurface(904, 2316));
        assertTrue(DeviceUtil.isCoverDisplaySurface(968, 2376));
        assertFalse(DeviceUtil.isCoverDisplaySurface(1812, 2176));
        assertFalse(DeviceUtil.isCoverDisplaySurface(1856, 2160));

        // Z Flip Cover (small square outer)
        assertTrue(DeviceUtil.isCoverDisplaySurface(720, 748));
    }

    @Test
    public void isSignificantAspectChange_detectsFoldUnfoldTransition() {
        // Z Fold cover (904x2316) -> main (1812x2176)
        assertTrue(DeviceUtil.isSignificantAspectChange(904, 2316, 1812, 2176));
        // Same panel resize / nav bar inset tweak -> not a fold transition
        assertFalse(DeviceUtil.isSignificantAspectChange(1080, 2400, 1080, 2340));
    }

    @Test
    public void computeFoldableTargetDimensions_preservesCoverAndMainRatios() {
        int[] savedCover = new int[]{968, 2376};
        int[] savedMain = new int[]{1856, 2160};

        // Uses saved dimensions when available (normalized to portrait)
        assertArrayEquals(new int[]{968, 2376},
                DeviceUtil.computeFoldableTargetDimensions(1856, 2160, true, savedCover, savedMain));
        assertArrayEquals(new int[]{1856, 2160},
                DeviceUtil.computeFoldableTargetDimensions(968, 2376, false, savedCover, savedMain));

        // When opposite screen hasn't been observed yet, falls back to clean Cover/Main aspect ratio
        assertArrayEquals(new int[]{DeviceUtil.FOLD_MAIN_FALLBACK_W, DeviceUtil.FOLD_MAIN_FALLBACK_H},
                DeviceUtil.computeFoldableTargetDimensions(904, 2316, false, null, null));
        assertArrayEquals(new int[]{DeviceUtil.FOLD_COVER_FALLBACK_W, DeviceUtil.FOLD_COVER_FALLBACK_H},
                DeviceUtil.computeFoldableTargetDimensions(1812, 2176, true, null, null));
    }
}
