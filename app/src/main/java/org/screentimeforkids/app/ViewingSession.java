package org.screentimeforkids.app;

import java.util.concurrent.TimeUnit;

/** One local calendar day. Only elapsed time in the previous WATCHING state is billed. */
final class ViewingSession {
    enum State { BEFORE_START, LIGHT_PROMPT, WATCHING, PAUSED, REST, DAILY_LIMIT, BEDTIME }

    static final class Rules {
        final int start, bedtime;
        final long dailyMs, continuousMs, restMs;

        Rules(int start, int bedtime, int daily, int continuous, int rest) {
            if (!validWindow(start, bedtime) || daily < 0 || continuous <= 0 || rest <= 0) {
                throw new IllegalArgumentException("Invalid viewing limits");
            }
            this.start = start;
            this.bedtime = bedtime;
            dailyMs = TimeUnit.MINUTES.toMillis(daily);
            continuousMs = TimeUnit.MINUTES.toMillis(continuous);
            restMs = TimeUnit.MINUTES.toMillis(rest);
        }

        static boolean validWindow(int start, int bedtime) {
            return start >= 0 && start < bedtime && bedtime < 1440;
        }
    }

    private String day;
    private String lightConfirmedDay;
    private long todayMs;
    private long continuousMs;
    // A wall-clock deadline also works after the TV reboots.
    private long restUntil;
    private long lastSample;
    private long countUntil;
    private State state = State.PAUSED;
    private State override;
    private long overrideUntil;

    ViewingSession(String day, long todayMs, long continuousMs, long restUntil, String lightConfirmedDay) {
        this.lightConfirmedDay = lightConfirmedDay;
        this.day = day;
        this.todayMs = todayMs;
        this.continuousMs = continuousMs;
        this.restUntil = restUntil;
    }

    State update(String date, int millisOfDay, long elapsed, long wall,
                 boolean screenOn, boolean tracked, Rules rules) {
        int minute = millisOfDay / 60_000;
        if (!date.equals(day)) {
            day = date;
            todayMs = continuousMs = restUntil = 0;
            override = null;
        } else if (state == State.WATCHING) {
            // A delayed tick must not bill time beyond the previous limit or bedtime.
            long delta = Math.max(0, Math.min(elapsed, countUntil) - lastSample);
            todayMs += delta;
            continuousMs += delta;
        }
        lastSample = elapsed;

        if (minute < rules.start || minute >= rules.bedtime) {
            continuousMs = restUntil = 0;
            state = minute < rules.start ? State.BEFORE_START : State.BEDTIME;
        } else if (todayMs >= rules.dailyMs) {
            state = State.DAILY_LIMIT;
        } else if (restUntil != 0 || continuousMs >= rules.continuousMs) {
            if (restUntil == 0) restUntil = wall + rules.restMs;
            state = State.REST;
        } else if (screenOn && !date.equals(lightConfirmedDay)) {
            state = State.LIGHT_PROMPT;
        } else {
            state = screenOn && tracked ? State.WATCHING : State.PAUSED;
        }

        if (override != state || elapsed >= overrideUntil) {
            override = null;
        } else {
            state = State.PAUSED;
        }
        if (state == State.WATCHING) {
            long remaining = Math.min(rules.dailyMs - todayMs, rules.continuousMs - continuousMs);
            countUntil = elapsed + Math.min(remaining, rules.bedtime * 60_000L - millisOfDay);
        }
        return state;
    }

    void confirmLight() {
        if (state == State.LIGHT_PROMPT) lightConfirmedDay = day;
    }

    String lightConfirmedDay() { return lightConfirmedDay; }

    void unlock(long elapsed) {
        if (state == State.REST) {
            finishRest();
        } else if (state == State.DAILY_LIMIT || state == State.BEFORE_START || state == State.BEDTIME) {
            override = state;
            // Early access ends when the current schedule leaves BEFORE_START, not on a timer.
            overrideUntil = state == State.BEFORE_START
                    ? Long.MAX_VALUE : elapsed + TimeUnit.MINUTES.toMillis(5);
        }
    }

    void finishRest() {
        continuousMs = restUntil = 0;
    }

    String day() { return day; }
    State state() { return state; }
    long todayMs() { return todayMs; }
    long continuousMs() { return continuousMs; }
    long restUntil() { return restUntil; }
    boolean earlyAccess() { return override == State.BEFORE_START; }
    boolean temporarilyUnlocked() { return override != null; }
}
