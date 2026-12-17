package de.dlyt.yanndroid.dualwallpaper.utils;

import android.media.ExifInterface;

import org.junit.Test;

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
}
