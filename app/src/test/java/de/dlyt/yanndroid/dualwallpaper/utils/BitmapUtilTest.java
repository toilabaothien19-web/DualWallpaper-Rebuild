package de.dlyt.yanndroid.dualwallpaper.utils;

import android.media.ExifInterface;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BitmapUtilTest {

    @Test
    public void calculateInSampleSize_largeCameraImage() {
        // 12000 x 9000 -> target 1080 x 2400: half = 6000x4500 -> /1 >= target => 2; /2 = 3000x2250 (<2400) => 2
        assertEquals(2, BitmapUtil.calculateInSampleSize(12000, 9000, 1080, 2400));
        // 12000 x 16000 -> target 1080 x 2400: half = 6000x8000 -> /1 >=, /2 = 3000x4000 >= => 4; /4 = 1500x2000 (<2400) => 4
        assertEquals(4, BitmapUtil.calculateInSampleSize(12000, 16000, 1080, 2400));
        // 4000 x 8000 -> preview 400 x 800: half = 2000x4000 -> /1 >=, /2 >=, /4 = 500x1000 >= => 8; /8 = 250x500 (<400) => 8
        assertEquals(8, BitmapUtil.calculateInSampleSize(4000, 8000, 400, 800));
    }

    @Test
    public void calculateInSampleSize_smallerOrInvalidInputs_returnsOne() {
        assertEquals(1, BitmapUtil.calculateInSampleSize(500, 800, 1080, 2400));
        assertEquals(1, BitmapUtil.calculateInSampleSize(0, 0, 1080, 2400));
        assertEquals(1, BitmapUtil.calculateInSampleSize(1080, 2400, 0, -10));
    }

    @Test
    public void isExifSwappingDimensions_checksAllOrientations() {
        assertFalse(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_NORMAL));
        assertFalse(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_FLIP_HORIZONTAL));
        assertFalse(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_ROTATE_180));
        assertFalse(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_FLIP_VERTICAL));

        assertTrue(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_ROTATE_90));
        assertTrue(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_ROTATE_270));
        assertTrue(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_TRANSPOSE));
        assertTrue(BitmapUtil.isExifSwappingDimensions(ExifInterface.ORIENTATION_TRANSVERSE));
    }

    @Test
    public void isSupportedRasterMimeType_acceptsRasterAndRejectsNonRaster() {
        assertTrue(BitmapUtil.isSupportedRasterMimeType("image/jpeg"));
        assertTrue(BitmapUtil.isSupportedRasterMimeType("image/png"));
        assertTrue(BitmapUtil.isSupportedRasterMimeType("image/webp"));
        assertTrue(BitmapUtil.isSupportedRasterMimeType("image/heic"));
        assertTrue(BitmapUtil.isSupportedRasterMimeType("image/heif"));
        assertTrue(BitmapUtil.isSupportedRasterMimeType("image/avif"));
        assertTrue(BitmapUtil.isSupportedRasterMimeType("IMAGE/JPEG; charset=utf-8"));
        assertTrue(BitmapUtil.isSupportedRasterMimeType(null));
        assertTrue(BitmapUtil.isSupportedRasterMimeType(""));

        assertFalse(BitmapUtil.isSupportedRasterMimeType("image/svg+xml"));
        assertFalse(BitmapUtil.isSupportedRasterMimeType("image/svg"));
        assertFalse(BitmapUtil.isSupportedRasterMimeType("application/pdf"));
        assertFalse(BitmapUtil.isSupportedRasterMimeType("video/mp4"));
        assertFalse(BitmapUtil.isSupportedRasterMimeType("text/plain"));
    }

    @Test
    public void computeDownsampledDimensions_preservesAspectAndNeverUpscales() {
        // 4000x3000 fitting within 2000x2000 -> 2000x1500
        assertArrayEquals(new int[]{2000, 1500}, BitmapUtil.computeDownsampledDimensions(4000, 3000, 2000, 2000));
        // 800x600 fitting within 1080x2400 -> unchanged (no upscale)
        assertArrayEquals(new int[]{800, 600}, BitmapUtil.computeDownsampledDimensions(800, 600, 1080, 2400));
        // Tall image 2000x6000 fitting within 1080x2400 -> scale 0.4 -> 800x2400
        assertArrayEquals(new int[]{800, 2400}, BitmapUtil.computeDownsampledDimensions(2000, 6000, 1080, 2400));
    }

    @Test
    public void computeCenterCropBounds_landscapePhotoIntoPortraitScreen() {
        // 4000x2000 (2:1) cropped for 1000x2000 (1:2) -> center slice width = 1000, left = 1500
        assertArrayEquals(new int[]{1500, 0, 2500, 2000}, BitmapUtil.computeCenterCropBounds(4000, 2000, 1000, 2000));
    }

    @Test
    public void computeCenterCropBounds_tallPhotoIntoSquarerScreen() {
        // 1000x3000 cropped for 1000x2000 -> center slice height = 2000, top = 500
        assertArrayEquals(new int[]{0, 500, 1000, 2500}, BitmapUtil.computeCenterCropBounds(1000, 3000, 1000, 2000));
    }

    @Test
    public void computeNormalizedCropBounds_clampsOutOfRangeValues() {
        assertArrayEquals(new int[]{250, 500, 750, 1500},
                BitmapUtil.computeNormalizedCropBounds(1000, 2000, 0.25f, 0.25f, 0.75f, 0.75f));
        assertArrayEquals(new int[]{0, 0, 1000, 2000},
                BitmapUtil.computeNormalizedCropBounds(1000, 2000, -0.5f, -0.2f, 1.8f, 2.0f));
    }
}
