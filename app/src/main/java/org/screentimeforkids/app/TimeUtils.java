package org.screentimeforkids.app;

import android.content.Context;

import java.util.Calendar;
import java.util.Locale;

final class TimeUtils {
    static String day(Calendar time) {
        return time.get(Calendar.YEAR) + "-" + time.get(Calendar.DAY_OF_YEAR);
    }

    static String formatMinutes(Context context, int minutes) {
        if (minutes < 60) return context.getString(R.string.duration_minutes, minutes);
        int hours = minutes / 60;
        int remainder = minutes % 60;
        return remainder == 0 ? context.getString(R.string.duration_hours, hours)
                : context.getString(R.string.duration_hours_minutes, hours, remainder);
    }

    static String formatTimeOfDay(int minutes) {
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    static String duration(long millis) {
        long seconds = millis / 1000;
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}
