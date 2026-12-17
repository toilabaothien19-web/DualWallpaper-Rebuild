package de.dlyt.yanndroid.dualwallpaper.trigger;

import org.junit.Test;

import java.util.Calendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TimeTriggerTest {

    @Test
    public void isTimeInDarkRange_midnightWrappingSchedule() {
        // 19:00 (1140) to 07:00 (420)
        int start = 19 * 60;
        int end = 7 * 60;

        // Regression test for BUG-014: exact start minute MUST be dark
        assertTrue(TimeTrigger.isTimeInDarkRange(start, start, end));
        assertTrue(TimeTrigger.isTimeInDarkRange(23 * 60 + 59, start, end));
        assertTrue(TimeTrigger.isTimeInDarkRange(0, start, end));
        assertTrue(TimeTrigger.isTimeInDarkRange(6 * 60 + 59, start, end));

        // Exact end minute MUST be light (half-open interval [start, end))
        assertFalse(TimeTrigger.isTimeInDarkRange(end, start, end));
        assertFalse(TimeTrigger.isTimeInDarkRange(12 * 60, start, end));
        assertFalse(TimeTrigger.isTimeInDarkRange(18 * 60 + 59, start, end));
    }

    @Test
    public void isTimeInDarkRange_sameDaySchedule() {
        // 08:00 (480) to 18:00 (1080)
        int start = 8 * 60;
        int end = 18 * 60;

        assertFalse(TimeTrigger.isTimeInDarkRange(7 * 60 + 59, start, end));
        assertTrue(TimeTrigger.isTimeInDarkRange(start, start, end));
        assertTrue(TimeTrigger.isTimeInDarkRange(12 * 60, start, end));
        assertTrue(TimeTrigger.isTimeInDarkRange(17 * 60 + 59, start, end));
        assertFalse(TimeTrigger.isTimeInDarkRange(end, start, end));
        assertFalse(TimeTrigger.isTimeInDarkRange(22 * 60, start, end));
    }

    @Test
    public void isTimeInDarkRange_equalStartAndEnd_returnsFalse() {
        assertFalse(TimeTrigger.isTimeInDarkRange(600, 600, 600));
        assertFalse(TimeTrigger.isTimeInDarkRange(0, 600, 600));
    }

    @Test
    public void getNextTimeMillis_futureSameDay_returnsToday() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.JUNE, 15, 10, 30, 0);
        now.set(Calendar.MILLISECOND, 0);

        long next = TimeTrigger.getNextTimeMillis(now.getTimeInMillis(), 19 * 60);

        Calendar expected = Calendar.getInstance();
        expected.set(2026, Calendar.JUNE, 15, 19, 0, 0);
        expected.set(Calendar.MILLISECOND, 0);

        assertEquals(expected.getTimeInMillis(), next);
    }

    @Test
    public void getNextTimeMillis_alreadyPassedOrExactNow_returnsTomorrow() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.JUNE, 15, 19, 0, 0);
        now.set(Calendar.MILLISECOND, 0);

        long nextExact = TimeTrigger.getNextTimeMillis(now.getTimeInMillis(), 19 * 60);
        long nextPast = TimeTrigger.getNextTimeMillis(now.getTimeInMillis(), 7 * 60);

        Calendar expectedExact = Calendar.getInstance();
        expectedExact.set(2026, Calendar.JUNE, 16, 19, 0, 0);
        expectedExact.set(Calendar.MILLISECOND, 0);

        Calendar expectedPast = Calendar.getInstance();
        expectedPast.set(2026, Calendar.JUNE, 16, 7, 0, 0);
        expectedPast.set(Calendar.MILLISECOND, 0);

        assertEquals(expectedExact.getTimeInMillis(), nextExact);
        assertEquals(expectedPast.getTimeInMillis(), nextPast);
    }
}
