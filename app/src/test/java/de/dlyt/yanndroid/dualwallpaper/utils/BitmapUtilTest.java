package de.dlyt.yanndroid.dualwallpaper.utils;

import android.media.ExifInterface;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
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

    @Test
    public void imageEffects_identityAndClamping() {
        BitmapUtil.ImageEffects id = BitmapUtil.ImageEffects.identity();
        assertEquals(BitmapUtil.ScaleMode.FILL, id.scaleMode);
        assertEquals(BitmapUtil.FitBackground.BLUR, id.fitBackground);
        assertEquals(0, id.dimmingPercent);
        assertEquals(0, id.blurRadius);
        assertEquals(100, id.contrastPercent);
        assertEquals(0, id.vignettePercent);
        assertFalse(id.grayscale);
        assertFalse(id.hasVisualFilters());

        BitmapUtil.ImageEffects clamped = new BitmapUtil.ImageEffects(
                null, null, 150, 99, 10, -20, true);
        assertEquals(BitmapUtil.ScaleMode.FILL, clamped.scaleMode);
        assertEquals(BitmapUtil.FitBackground.BLUR, clamped.fitBackground);
        assertEquals(BitmapUtil.ImageEffects.MAX_DIMMING, clamped.dimmingPercent);
        assertEquals(BitmapUtil.ImageEffects.MAX_BLUR, clamped.blurRadius);
        assertEquals(BitmapUtil.ImageEffects.MIN_CONTRAST, clamped.contrastPercent);
        assertEquals(BitmapUtil.ImageEffects.MIN_VIGNETTE, clamped.vignettePercent);
        assertTrue(clamped.grayscale);
        assertTrue(clamped.hasVisualFilters());
    }

    @Test
    public void computeFitDestinationBounds_centersLandscapeAndPortraitWithinTarget() {
        // Landscape 2000x1000 (2:1) fit inside 1000x2000 -> 1000x500 centered vertically (top=750, bottom=1250)
        assertArrayEquals(new int[]{0, 750, 1000, 1250},
                BitmapUtil.computeFitDestinationBounds(2000, 1000, 1000, 2000));
        // Tall 500x2000 (1:4) fit inside 1000x2000 -> 500x2000 centered horizontally (left=250, right=750)
        assertArrayEquals(new int[]{250, 0, 750, 2000},
                BitmapUtil.computeFitDestinationBounds(500, 2000, 1000, 2000));
        // Invalid source falls back safely to full target rect
        assertArrayEquals(new int[]{0, 0, 1080, 2400},
                BitmapUtil.computeFitDestinationBounds(0, -5, 1080, 2400));
    }

    @Test
    public void computeDimmingAlphaAndContrastScale_clampedProperly() {
        assertEquals(0, BitmapUtil.computeDimmingAlpha(0));
        assertEquals(0, BitmapUtil.computeDimmingAlpha(-10));
        assertEquals(128, BitmapUtil.computeDimmingAlpha(50));
        assertEquals(204, BitmapUtil.computeDimmingAlpha(80));
        assertEquals(204, BitmapUtil.computeDimmingAlpha(100)); // Clamped to MAX_DIMMING (80%)

        assertEquals(0.5f, BitmapUtil.computeContrastScale(20), 0.001f);
        assertEquals(1.0f, BitmapUtil.computeContrastScale(100), 0.001f);
        assertEquals(1.5f, BitmapUtil.computeContrastScale(200), 0.001f);
    }

    @Test
    public void buildColorMatrixValues_contrastAndGrayscale() {
        float[] identity = BitmapUtil.buildColorMatrixValues(100, false);
        assertEquals(20, identity.length);
        assertEquals(1.0f, identity[0], 0.0001f);
        assertEquals(1.0f, identity[6], 0.0001f);
        assertEquals(1.0f, identity[12], 0.0001f);
        assertEquals(0.0f, identity[4], 0.0001f);

        float[] gray = BitmapUtil.buildColorMatrixValues(100, true);
        assertEquals(0.299f, gray[0], 0.0001f);
        assertEquals(0.587f, gray[1], 0.0001f);
        assertEquals(0.114f, gray[2], 0.0001f);
        assertEquals(0.299f, gray[5], 0.0001f);
        assertEquals(0.587f, gray[6], 0.0001f);
        assertEquals(0.114f, gray[7], 0.0001f);
        assertEquals(1.0f, gray[18], 0.0001f);

        float[] highContrast = BitmapUtil.buildColorMatrixValues(150, false);
        assertEquals(1.5f, highContrast[0], 0.0001f);
        assertEquals(-64.0f, highContrast[4], 0.01f);
    }

    @Test
    public void stackBlurPixels_smoothsBoundaryAndHandlesEdgeCases() {
        int w = 20;
        int h = 20;
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                pixels[y * w + x] = (x < w / 2) ? 0xFF000000 : 0xFFFFFFFF;
            }
        }

        BitmapUtil.stackBlurPixels(pixels, w, h, 4);

        // Edge pixel near boundary should be smoothed to an intermediate gray value
        int midPixel = pixels[10 * w + 10];
        int alpha = (midPixel >>> 24) & 0xFF;
        int red = (midPixel >>> 16) & 0xFF;
        assertEquals(0xFF, alpha);
        assertTrue("Expected blurred boundary pixel > 20, got " + red, red > 20);
        assertTrue("Expected blurred boundary pixel < 235, got " + red, red < 235);

        // Defensive edge-case calls must not throw
        BitmapUtil.stackBlurPixels(null, 10, 10, 5);
        BitmapUtil.stackBlurPixels(new int[]{0xFF000000}, 1, 1, 5);
        BitmapUtil.stackBlurPixels(pixels, w, h, 0);
    }

    @Test
    public void effectPresets_matchAndDetectManualDeviation() {
        assertEquals(BitmapUtil.EffectPreset.ORIGINAL,
                BitmapUtil.EffectPreset.match(BitmapUtil.ImageEffects.identity()));

        BitmapUtil.ImageEffects gentle = BitmapUtil.EffectPreset.GENTLE_DIM.toImageEffects();
        assertEquals(30, gentle.dimmingPercent);
        assertEquals(0, gentle.blurRadius);
        assertEquals(BitmapUtil.EffectPreset.GENTLE_DIM, BitmapUtil.EffectPreset.match(gentle));

        BitmapUtil.ImageEffects deep = BitmapUtil.EffectPreset.DEEP_NIGHT.toImageEffects();
        assertEquals(55, deep.dimmingPercent);
        assertEquals(112, deep.contrastPercent);
        assertEquals(20, deep.vignettePercent);
        assertEquals(BitmapUtil.EffectPreset.DEEP_NIGHT, BitmapUtil.EffectPreset.match(deep));

        BitmapUtil.ImageEffects lockBlur = BitmapUtil.EffectPreset.LOCK_BLUR.toImageEffects();
        assertEquals(15, lockBlur.dimmingPercent);
        assertEquals(12, lockBlur.blurRadius);
        assertEquals(BitmapUtil.EffectPreset.LOCK_BLUR, BitmapUtil.EffectPreset.match(lockBlur));

        // Custom slider values deviate from all presets -> match() returns null
        BitmapUtil.ImageEffects custom = new BitmapUtil.ImageEffects(
                BitmapUtil.ScaleMode.FILL, BitmapUtil.FitBackground.BLUR, 42, 0, 100, 0, false);
        assertNull(BitmapUtil.EffectPreset.match(custom));
    }
}
