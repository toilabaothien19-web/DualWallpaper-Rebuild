package de.dlyt.yanndroid.dualwallpaper.utils;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;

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
}
