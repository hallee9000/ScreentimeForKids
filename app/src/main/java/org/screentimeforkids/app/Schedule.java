package org.screentimeforkids.app;

import java.util.Calendar;

enum Schedule {
    UNIFIED(""), SCHOOL_DAY("school_"), WEEKEND("weekend_");

    enum Setting {
        START("start", 7 * 60),
        BEDTIME("bedtime", 21 * 60),
        DAILY("daily", 120),
        CONTINUOUS("continuous", 60),
        REST("rest", 15);

        final String key;
        final int defaultMinutes;

        Setting(String key, int defaultMinutes) {
            this.key = key;
            this.defaultMinutes = defaultMinutes;
        }
    }

    private final String prefix;

    Schedule(String prefix) {
        this.prefix = prefix;
    }

    String key(Setting setting) {
        return prefix + setting.key;
    }

    static Schedule forDate(boolean split, Calendar date) {
        if (!split) return UNIFIED;
        int day = date.get(Calendar.DAY_OF_WEEK);
        return day == Calendar.SATURDAY || day == Calendar.SUNDAY ? WEEKEND : SCHOOL_DAY;
    }
}
