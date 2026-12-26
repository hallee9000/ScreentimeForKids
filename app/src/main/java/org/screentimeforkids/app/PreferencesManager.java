package org.screentimeforkids.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.screentimeforkids.app.Schedule.Setting;

import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class PreferencesManager {
    private final SharedPreferences prefs;

    PreferencesManager(Context context) {
        prefs = context.getSharedPreferences("ScreenTime", Context.MODE_PRIVATE);
    }

    boolean isSplit() {
        return prefs.getBoolean("split_schedule", false);
    }

    void setSplit(boolean split) {
        SharedPreferences.Editor editor = prefs.edit();
        // Seed both profiles once. Keep the original keys and values for unified mode.
        if (split && !prefs.contains(Schedule.SCHOOL_DAY.key(Setting.START))) {
            for (Setting setting : Setting.values()) {
                int minutes = get(Schedule.UNIFIED, setting);
                editor.putInt(Schedule.SCHOOL_DAY.key(setting), minutes);
                editor.putInt(Schedule.WEEKEND.key(setting), minutes);
            }
        }
        editor.putBoolean("split_schedule", split).apply();
    }

    Schedule activeSchedule(Calendar clock) {
        return Schedule.forDate(isSplit(), clock);
    }

    int get(Schedule schedule, Setting setting) {
        return prefs.getInt(schedule.key(setting), setting.defaultMinutes);
    }

    void set(Schedule schedule, Setting setting, int minutes) {
        prefs.edit().putInt(schedule.key(setting), minutes).apply();
    }

    ViewingSession.Rules rules(Calendar clock) {
        Schedule active = activeSchedule(clock);
        return new ViewingSession.Rules(get(active, Setting.START), get(active, Setting.BEDTIME),
                get(active, Setting.DAILY), get(active, Setting.CONTINUOUS), get(active, Setting.REST));
    }

    boolean isAutoStartEnabled() { return prefs.getBoolean("auto_start", false); }
    void setAutoStartEnabled(boolean enabled) { prefs.edit().putBoolean("auto_start", enabled).apply(); }

    Set<String> getTrackedAppPackages() {
        return prefs.getStringSet("apps", Collections.emptySet());
    }

    void setTrackedAppPackages(Set<String> packages) {
        prefs.edit().putStringSet("apps", new HashSet<>(packages)).apply();
    }

    ViewingSession loadSession() {
        return new ViewingSession(prefs.getString("date", ""), prefs.getLong("today_ms", 0),
                prefs.getLong("continuous_ms", 0), prefs.getLong("rest_until", 0),
                prefs.getString("light_confirmed_day", ""));
    }

    void saveSession(ViewingSession session) {
        prefs.edit().putString("date", session.day())
                .putLong("today_ms", session.todayMs())
                .putLong("continuous_ms", session.continuousMs())
                .putLong("rest_until", session.restUntil())
                .putString("light_confirmed_day", session.lightConfirmedDay()).apply();
    }
}
