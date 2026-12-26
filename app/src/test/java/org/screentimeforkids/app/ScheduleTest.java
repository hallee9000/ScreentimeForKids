package org.screentimeforkids.app;

import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;

import static org.junit.Assert.*;
import static org.screentimeforkids.app.Schedule.*;

public class ScheduleTest {
    @Test public void unifiedModeIsIndependentOfDayOfWeek() {
        Calendar day = new GregorianCalendar(2024, Calendar.JANUARY, 1);
        for (int i = 0; i < 7; i++) {
            assertEquals(UNIFIED, Schedule.forDate(false, day));
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    @Test public void splitModeUsesTheSameDayForAllFiveLimits() {
        Calendar monday = new GregorianCalendar(2024, Calendar.JANUARY, 1);
        for (int i = 0; i < 7; i++) {
            for (int hour : new int[]{0, 7, 21, 23}) {
                monday.set(Calendar.HOUR_OF_DAY, hour);
                assertEquals(i < 5 ? SCHOOL_DAY : WEEKEND, Schedule.forDate(true, monday));
            }
            monday.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    @Test public void localMidnightSwitchesTheScheduleInBothDirections() {
        Calendar local = new GregorianCalendar(TimeZone.getTimeZone("GMT+08:00"));
        local.set(2024, Calendar.JANUARY, 5, 23, 59, 59);
        assertEquals(SCHOOL_DAY, Schedule.forDate(true, local));
        local.add(Calendar.SECOND, 1);
        assertEquals(WEEKEND, Schedule.forDate(true, local));
        local.set(2024, Calendar.JANUARY, 7, 23, 59, 59);
        assertEquals(WEEKEND, Schedule.forDate(true, local));
        local.add(Calendar.SECOND, 1);
        assertEquals(SCHOOL_DAY, Schedule.forDate(true, local));
    }

    @Test public void profilesDoNotShareKeysAndUnifiedKeepsOldPreferences() {
        assertEquals("start", UNIFIED.key(Setting.START));
        assertEquals("bedtime", UNIFIED.key(Setting.BEDTIME));
        assertEquals("daily", UNIFIED.key(Setting.DAILY));
        assertEquals("continuous", UNIFIED.key(Setting.CONTINUOUS));
        assertEquals("rest", UNIFIED.key(Setting.REST));
        Set<String> keys = new HashSet<>();
        for (Schedule schedule : Schedule.values()) {
            for (Setting setting : Setting.values()) {
                assertTrue(keys.add(schedule.key(setting)));
            }
        }
    }
}
