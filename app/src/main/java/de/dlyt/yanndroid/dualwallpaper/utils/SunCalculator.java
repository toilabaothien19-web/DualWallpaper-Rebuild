package de.dlyt.yanndroid.dualwallpaper.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/**
 * Pure-Java astronomical Sunrise & Sunset calculator using the NOAA solar position equations
 * (standard solar zenith 90.833°). Operates 100% offline with zero location permissions and
 * zero network calls, converting UTC solar times through the device's active TimeZone offset
 * so Daylight Saving Time (DST) transitions stay accurate year-round.
 */
public final class SunCalculator {

    public static final double SOLAR_ZENITH_DEG = 90.833;
    public static final int DEFAULT_SUNRISE_MIN = 360; // 06:00
    public static final int DEFAULT_SUNSET_MIN = 1080; // 18:00
    public static final int MIN_OFFSET_MIN = -60;
    public static final int MAX_OFFSET_MIN = 60;

    public enum Status {
        NORMAL,
        POLAR_DAY,
        POLAR_NIGHT,
        INVALID_LOCATION
    }

    public static final class SunTimes {
        public final int sunriseMinutes;
        public final int sunsetMinutes;
        public final Status status;

        public SunTimes(int sunriseMinutes, int sunsetMinutes, @NonNull Status status) {
            this.sunriseMinutes = normalizeMinuteOfDay(sunriseMinutes);
            this.sunsetMinutes = normalizeMinuteOfDay(sunsetMinutes);
            this.status = status;
        }

        public boolean isPolarFallback() {
            return status == Status.POLAR_DAY || status == Status.POLAR_NIGHT;
        }
    }

    public static final class CityPreset {
        public final String name;
        public final double latitude;
        public final double longitude;

        public CityPreset(@NonNull String name, double latitude, double longitude) {
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    public static final List<CityPreset> CITY_PRESETS = Collections.unmodifiableList(Arrays.asList(
            new CityPreset("Hà Nội", 21.0285, 105.8542),
            new CityPreset("Đà Nẵng", 16.0544, 108.2022),
            new CityPreset("TP. Hồ Chí Minh", 10.8231, 106.6297),
            new CityPreset("Cần Thơ", 10.0452, 105.7469),
            new CityPreset("Hải Phòng", 20.8449, 106.6881),
            new CityPreset("Huế", 16.4637, 107.5909),
            new CityPreset("Nha Trang", 12.2388, 109.1967),
            new CityPreset("Đà Lạt", 11.9404, 108.4583),
            new CityPreset("Singapore", 1.3521, 103.8198),
            new CityPreset("Bangkok", 13.7563, 100.5018),
            new CityPreset("Tokyo", 35.6762, 139.6503),
            new CityPreset("Seoul", 37.5665, 126.9780),
            new CityPreset("London", 51.5074, -0.1278),
            new CityPreset("New York", 40.7128, -74.0060)
    ));

    private SunCalculator() {
    }

    public static boolean isValidLatitude(double lat) {
        return !Double.isNaN(lat) && !Double.isInfinite(lat) && lat >= -90.0 && lat <= 90.0;
    }

    public static boolean isValidLongitude(double lon) {
        return !Double.isNaN(lon) && !Double.isInfinite(lon) && lon >= -180.0 && lon <= 180.0;
    }

    public static boolean isValidCoordinates(double lat, double lon) {
        return isValidLatitude(lat) && isValidLongitude(lon);
    }

    public static int clampOffsetMinutes(int offsetMin) {
        return Math.max(MIN_OFFSET_MIN, Math.min(MAX_OFFSET_MIN, offsetMin));
    }

    public static int normalizeMinuteOfDay(int minutes) {
        int mod = minutes % 1440;
        return mod < 0 ? mod + 1440 : mod;
    }

    /**
     * Calculates Sunrise and Sunset for the local calendar date of {@code epochMillis} in {@code timeZone}.
     */
    @NonNull
    public static SunTimes calculate(long epochMillis,
                                     double latitudeDeg,
                                     double longitudeDeg,
                                     int sunriseOffsetMin,
                                     int sunsetOffsetMin,
                                     @Nullable TimeZone timeZone) {
        TimeZone tz = timeZone != null ? timeZone : TimeZone.getDefault();
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(epochMillis);
        return calculateForLocalDate(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
                latitudeDeg,
                longitudeDeg,
                sunriseOffsetMin,
                sunsetOffsetMin,
                tz
        );
    }

    /**
     * Pure JVM-testable NOAA Sunrise & Sunset computation for a specific local Gregorian date
     * (year, month 1..12, day 1..31). Safely handles polar day/night without NaN or exceptions.
     */
    @NonNull
    public static SunTimes calculateForLocalDate(int year,
                                                 int month1Based,
                                                 int dayOfMonth,
                                                 double latitudeDeg,
                                                 double longitudeDeg,
                                                 int sunriseOffsetMin,
                                                 int sunsetOffsetMin,
                                                 @Nullable TimeZone timeZone) {
        int clampedRiseOffset = clampOffsetMinutes(sunriseOffsetMin);
        int clampedSetOffset = clampOffsetMinutes(sunsetOffsetMin);

        if (!isValidCoordinates(latitudeDeg, longitudeDeg)) {
            return new SunTimes(
                    DEFAULT_SUNRISE_MIN + clampedRiseOffset,
                    DEFAULT_SUNSET_MIN + clampedSetOffset,
                    Status.INVALID_LOCATION);
        }

        TimeZone tz = timeZone != null ? timeZone : TimeZone.getDefault();

        // Reference UTC midnight and UTC noon for the requested calendar date.
        Calendar utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utcCal.clear();
        utcCal.set(year, month1Based - 1, dayOfMonth, 0, 0, 0);
        utcCal.set(Calendar.MILLISECOND, 0);
        long utcMidnightMs = utcCal.getTimeInMillis();

        // Julian Day at 12:00 UTC of that date, then Julian Centuries since J2000.0
        double jdNoon = (utcMidnightMs / 86_400_000.0) + 2440587.5 + 0.5;
        double t = (jdNoon - 2451545.0) / 36525.0;

        double geomMeanLongDeg = normalizeDegrees(280.46646 + t * (36000.76983 + 0.0003032 * t));
        double geomMeanAnomDeg = 357.52911 + t * (35999.05029 - 0.0001537 * t);
        double eccentEarthOrbit = 0.016708634 - t * (0.000042037 + 0.0000001267 * t);

        double mRad = Math.toRadians(geomMeanAnomDeg);
        double sunEqOfCenterDeg = Math.sin(mRad) * (1.914602 - t * (0.004817 + 0.000014 * t))
                + Math.sin(2.0 * mRad) * (0.019993 - 0.000101 * t)
                + Math.sin(3.0 * mRad) * 0.000289;

        double sunTrueLongDeg = geomMeanLongDeg + sunEqOfCenterDeg;
        double omegaRad = Math.toRadians(125.04 - 1934.136 * t);
        double sunAppLongDeg = sunTrueLongDeg - 0.00569 - 0.00478 * Math.sin(omegaRad);

        double meanObliqDeg = 23.0 + (26.0 + ((21.448 - t * (46.815 + t * (0.00059 - t * 0.001813)))) / 60.0) / 60.0;
        double obliqCorrDeg = meanObliqDeg + 0.00256 * Math.cos(omegaRad);

        double obliqRad = Math.toRadians(obliqCorrDeg);
        double sinDecl = Math.sin(obliqRad) * Math.sin(Math.toRadians(sunAppLongDeg));
        sinDecl = Math.max(-1.0, Math.min(1.0, sinDecl));
        double declRad = Math.asin(sinDecl);

        double y = Math.tan(obliqRad / 2.0);
        y *= y;
        double l0Rad = Math.toRadians(geomMeanLongDeg);
        double eqOfTimeMin = 4.0 * Math.toDegrees(
                y * Math.sin(2.0 * l0Rad)
                        - 2.0 * eccentEarthOrbit * Math.sin(mRad)
                        + 4.0 * eccentEarthOrbit * y * Math.sin(mRad) * Math.cos(2.0 * l0Rad)
                        - 0.5 * y * y * Math.sin(4.0 * l0Rad)
                        - 1.25 * eccentEarthOrbit * eccentEarthOrbit * Math.sin(2.0 * mRad)
        );

        // Guard exact poles where cos(lat) == 0
        if (Math.abs(latitudeDeg) >= 89.999) {
            boolean sunAbovePole = (latitudeDeg > 0 && declRad > 0) || (latitudeDeg < 0 && declRad < 0);
            return new SunTimes(
                    DEFAULT_SUNRISE_MIN + clampedRiseOffset,
                    DEFAULT_SUNSET_MIN + clampedSetOffset,
                    sunAbovePole ? Status.POLAR_DAY : Status.POLAR_NIGHT);
        }

        double latRad = Math.toRadians(latitudeDeg);
        double cosHourAngle = (Math.cos(Math.toRadians(SOLAR_ZENITH_DEG)) / (Math.cos(latRad) * Math.cos(declRad)))
                - Math.tan(latRad) * Math.tan(declRad);

        if (Double.isNaN(cosHourAngle) || Double.isInfinite(cosHourAngle)) {
            return new SunTimes(
                    DEFAULT_SUNRISE_MIN + clampedRiseOffset,
                    DEFAULT_SUNSET_MIN + clampedSetOffset,
                    Status.INVALID_LOCATION);
        }
        if (cosHourAngle > 1.0) {
            // Sun never rises (polar night)
            return new SunTimes(
                    DEFAULT_SUNRISE_MIN + clampedRiseOffset,
                    DEFAULT_SUNSET_MIN + clampedSetOffset,
                    Status.POLAR_NIGHT);
        }
        if (cosHourAngle < -1.0) {
            // Sun never sets (polar day / midnight sun)
            return new SunTimes(
                    DEFAULT_SUNRISE_MIN + clampedRiseOffset,
                    DEFAULT_SUNSET_MIN + clampedSetOffset,
                    Status.POLAR_DAY);
        }

        double hourAngleDeg = Math.toDegrees(Math.acos(cosHourAngle));
        double solarNoonUtcMin = 720.0 - 4.0 * longitudeDeg - eqOfTimeMin;
        double sunriseUtcMin = solarNoonUtcMin - 4.0 * hourAngleDeg;
        double sunsetUtcMin = solarNoonUtcMin + 4.0 * hourAngleDeg;

        long sunriseUtcMs = utcMidnightMs + Math.round(sunriseUtcMin * 60_000.0);
        long sunsetUtcMs = utcMidnightMs + Math.round(sunsetUtcMin * 60_000.0);

        int sunriseTzOffsetMin = tz.getOffset(sunriseUtcMs) / 60_000;
        int sunsetTzOffsetMin = tz.getOffset(sunsetUtcMs) / 60_000;

        int localSunriseMin = normalizeMinuteOfDay((int) Math.round(sunriseUtcMin) + sunriseTzOffsetMin + clampedRiseOffset);
        int localSunsetMin = normalizeMinuteOfDay((int) Math.round(sunsetUtcMin) + sunsetTzOffsetMin + clampedSetOffset);

        return new SunTimes(localSunriseMin, localSunsetMin, Status.NORMAL);
    }

    /**
     * Computes the next future epoch timestamp for Sunrise (isSunset == false) or Sunset (isSunset == true),
     * checking today's astronomical time first and advancing to tomorrow's recalculated time if already passed.
     */
    public static long computeNextSunEventMillis(long nowMillis,
                                                 boolean isSunset,
                                                 double latitudeDeg,
                                                 double longitudeDeg,
                                                 int sunriseOffsetMin,
                                                 int sunsetOffsetMin,
                                                 @Nullable TimeZone timeZone) {
        TimeZone tz = timeZone != null ? timeZone : TimeZone.getDefault();
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(nowMillis);

        for (int dayOffset = 0; dayOffset <= 2; dayOffset++) {
            Calendar targetDay = (Calendar) cal.clone();
            if (dayOffset > 0) {
                targetDay.add(Calendar.DATE, dayOffset);
            }
            SunTimes times = calculateForLocalDate(
                    targetDay.get(Calendar.YEAR),
                    targetDay.get(Calendar.MONTH) + 1,
                    targetDay.get(Calendar.DAY_OF_MONTH),
                    latitudeDeg,
                    longitudeDeg,
                    sunriseOffsetMin,
                    sunsetOffsetMin,
                    tz
            );
            int minuteOfDay = isSunset ? times.sunsetMinutes : times.sunriseMinutes;
            targetDay.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
            targetDay.set(Calendar.MINUTE, minuteOfDay % 60);
            targetDay.set(Calendar.SECOND, 0);
            targetDay.set(Calendar.MILLISECOND, 0);
            if (targetDay.getTimeInMillis() > nowMillis) {
                return targetDay.getTimeInMillis();
            }
        }
        // Unreachable fallback: 12 hours ahead
        return nowMillis + 12L * 3600L * 1000L;
    }

    private static double normalizeDegrees(double deg) {
        double mod = deg % 360.0;
        return mod < 0 ? mod + 360.0 : mod;
    }
}
