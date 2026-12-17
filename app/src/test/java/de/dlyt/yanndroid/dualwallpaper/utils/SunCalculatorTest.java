package de.dlyt.yanndroid.dualwallpaper.utils;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SunCalculatorTest {

    @Test
    public void hanoiEquinoxAndSolstice_producesAccurateLocalTimes() {
        TimeZone vnTz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");

        // Hanoi on March 20 (equinox): sunrise ~06:00, sunset ~18:07
        SunCalculator.SunTimes march = SunCalculator.calculateForLocalDate(
                2026, 3, 20, 21.0285, 105.8542, 0, 0, vnTz);
        assertEquals(SunCalculator.Status.NORMAL, march.status);
        assertFalse(march.isPolarFallback());
        assertTrue("Expected Hanoi March sunrise 05:45..06:20, got " + march.sunriseMinutes,
                march.sunriseMinutes >= 345 && march.sunriseMinutes <= 380);
        assertTrue("Expected Hanoi March sunset 17:50..18:25, got " + march.sunsetMinutes,
                march.sunsetMinutes >= 1070 && march.sunsetMinutes <= 1105);

        // Hanoi on June 21 (summer solstice): earlier sunrise (~05:16), later sunset (~18:41)
        SunCalculator.SunTimes june = SunCalculator.calculateForLocalDate(
                2026, 6, 21, 21.0285, 105.8542, 0, 0, vnTz);
        assertEquals(SunCalculator.Status.NORMAL, june.status);
        assertTrue(june.sunriseMinutes < march.sunriseMinutes);
        assertTrue(june.sunsetMinutes > march.sunsetMinutes);
    }

    @Test
    public void newYorkSummerDstAndWinterStd_handlesTimezoneOffsetAndDstCorrectly() {
        TimeZone nyTz = TimeZone.getTimeZone("America/New_York");

        // June 21 (EDT, UTC-4): sunrise ~05:25 (325), sunset ~20:31 (1231)
        SunCalculator.SunTimes summer = SunCalculator.calculateForLocalDate(
                2026, 6, 21, 40.7128, -74.0060, 0, 0, nyTz);
        assertEquals(SunCalculator.Status.NORMAL, summer.status);
        assertTrue("Expected NYC summer sunrise 05:10..05:45, got " + summer.sunriseMinutes,
                summer.sunriseMinutes >= 310 && summer.sunriseMinutes <= 345);
        assertTrue("Expected NYC summer sunset 20:15..20:45, got " + summer.sunsetMinutes,
                summer.sunsetMinutes >= 1215 && summer.sunsetMinutes <= 1245);

        // Dec 21 (EST, UTC-5): sunrise ~07:17 (437), sunset ~16:32 (992)
        SunCalculator.SunTimes winter = SunCalculator.calculateForLocalDate(
                2026, 12, 21, 40.7128, -74.0060, 0, 0, nyTz);
        assertEquals(SunCalculator.Status.NORMAL, winter.status);
        assertTrue("Expected NYC winter sunrise 07:00..07:35, got " + winter.sunriseMinutes,
                winter.sunriseMinutes >= 420 && winter.sunriseMinutes <= 455);
        assertTrue("Expected NYC winter sunset 16:15..16:50, got " + winter.sunsetMinutes,
                winter.sunsetMinutes >= 975 && winter.sunsetMinutes <= 1010);
    }

    @Test
    public void offsets_areAppliedAndClampedToRange() {
        TimeZone vnTz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
        SunCalculator.SunTimes base = SunCalculator.calculateForLocalDate(
                2026, 3, 20, 21.0285, 105.8542, 0, 0, vnTz);
        SunCalculator.SunTimes shifted = SunCalculator.calculateForLocalDate(
                2026, 3, 20, 21.0285, 105.8542, -20, 35, vnTz);
        assertEquals(base.sunriseMinutes - 20, shifted.sunriseMinutes);
        assertEquals(base.sunsetMinutes + 35, shifted.sunsetMinutes);

        // Out-of-range offsets clamp to [-60, +60]
        SunCalculator.SunTimes clamped = SunCalculator.calculateForLocalDate(
                2026, 3, 20, 21.0285, 105.8542, -180, 240, vnTz);
        assertEquals(base.sunriseMinutes - 60, clamped.sunriseMinutes);
        assertEquals(base.sunsetMinutes + 60, clamped.sunsetMinutes);
    }

    @Test
    public void polarDayPolarNightAndInvalidCoordinates_neverProduceNaNOrCrash() {
        TimeZone utc = TimeZone.getTimeZone("UTC");

        // Tromso / Svalbard (78.22°N, 15.63°E) in June -> polar day (midnight sun)
        SunCalculator.SunTimes polarDay = SunCalculator.calculateForLocalDate(
                2026, 6, 21, 78.22, 15.63, 0, 0, utc);
        assertEquals(SunCalculator.Status.POLAR_DAY, polarDay.status);
        assertTrue(polarDay.isPolarFallback());
        assertEquals(SunCalculator.DEFAULT_SUNRISE_MIN, polarDay.sunriseMinutes);
        assertEquals(SunCalculator.DEFAULT_SUNSET_MIN, polarDay.sunsetMinutes);

        // Svalbard in December -> polar night
        SunCalculator.SunTimes polarNight = SunCalculator.calculateForLocalDate(
                2026, 12, 21, 78.22, 15.63, 0, 0, utc);
        assertEquals(SunCalculator.Status.POLAR_NIGHT, polarNight.status);
        assertTrue(polarNight.isPolarFallback());
        assertEquals(SunCalculator.DEFAULT_SUNRISE_MIN, polarNight.sunriseMinutes);
        assertEquals(SunCalculator.DEFAULT_SUNSET_MIN, polarNight.sunsetMinutes);

        // Exact North Pole (90.0°N) must not divide by zero
        SunCalculator.SunTimes northPole = SunCalculator.calculateForLocalDate(
                2026, 6, 21, 90.0, 0.0, 0, 0, utc);
        assertEquals(SunCalculator.Status.POLAR_DAY, northPole.status);

        // Invalid coordinates / NaN safely fall back to neutral 06:00 / 18:00
        SunCalculator.SunTimes invalid = SunCalculator.calculateForLocalDate(
                2026, 6, 21, Double.NaN, 105.0, 0, 0, utc);
        assertEquals(SunCalculator.Status.INVALID_LOCATION, invalid.status);
        assertEquals(SunCalculator.DEFAULT_SUNRISE_MIN, invalid.sunriseMinutes);
        assertEquals(SunCalculator.DEFAULT_SUNSET_MIN, invalid.sunsetMinutes);

        assertFalse(SunCalculator.isValidCoordinates(95.0, 10.0));
        assertFalse(SunCalculator.isValidCoordinates(10.0, -181.0));
        assertTrue(SunCalculator.isValidCoordinates(10.8231, 106.6297));
    }

    @Test
    public void computeNextSunEventMillis_alwaysReturnsFutureTimestamp() {
        TimeZone vnTz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
        Calendar noon = Calendar.getInstance(vnTz);
        noon.set(2026, Calendar.MARCH, 20, 12, 0, 0);
        noon.set(Calendar.MILLISECOND, 0);
        long nowMs = noon.getTimeInMillis();

        long nextSunset = SunCalculator.computeNextSunEventMillis(
                nowMs, true, 21.0285, 105.8542, 0, 0, vnTz);
        long nextSunrise = SunCalculator.computeNextSunEventMillis(
                nowMs, false, 21.0285, 105.8542, 0, 0, vnTz);

        assertTrue(nextSunset > nowMs);
        assertTrue(nextSunrise > nowMs);
        // At local noon, sunset is today (< 12h away) and sunrise is tomorrow (> 12h away)
        assertTrue(nextSunset < nextSunrise);
        assertTrue(nextSunrise - nowMs < 24L * 3600L * 1000L);
    }

    @Test
    public void cityPresets_containsAll14ValidCities() {
        assertEquals(14, SunCalculator.CITY_PRESETS.size());
        for (SunCalculator.CityPreset preset : SunCalculator.CITY_PRESETS) {
            assertTrue(preset.name != null && !preset.name.isEmpty());
            assertTrue("Invalid coordinates for " + preset.name,
                    SunCalculator.isValidCoordinates(preset.latitude, preset.longitude));
        }
    }
}
