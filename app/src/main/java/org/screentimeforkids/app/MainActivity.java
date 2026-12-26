package org.screentimeforkids.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.screentimeforkids.app.Schedule.Setting;

import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int OVERLAY_PERMISSION = 1;
    private static final int NOTIFICATION_PERMISSION = 2;
    private static long settingsUnlockedUntil;
    private PreferencesManager prefs;
    private RadioGroup scheduleMode;
    private final Runnable updateUsage = new Runnable() {
        @Override
        public void run() {
            showUsage();
            findViewById(R.id.panel_main_content).postDelayed(this, 5000);
        }
    };

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = new PreferencesManager(this);
        findViewById(R.id.row_language).setOnClickListener(v -> pickLanguage());
        scheduleMode = findViewById(R.id.schedule_mode);
        scheduleMode.setOnCheckedChangeListener((group, checkedId) -> {
            boolean split = checkedId == R.id.mode_split;
            if (split != prefs.isSplit()) {
                prefs.setSplit(split);
                showSettings();
            }
        });
        findViewById(R.id.row_auto_start).setOnClickListener(v -> {
            prefs.setAutoStartEnabled(!prefs.isAutoStartEnabled());
            showSettings();
        });
        findViewById(R.id.row_tracked_apps).setOnClickListener(v ->
                startActivity(new Intent(this, TrackedAppsActivity.class)));
        findViewById(R.id.btn_start_monitoring).setOnClickListener(v -> requestStart());
    }

    @Override
    protected void onResume() {
        super.onResume();
        showSettings();
        findViewById(R.id.panel_main_content).postDelayed(updateUsage, 5000);
        if (SystemClock.elapsedRealtime() >= settingsUnlockedUntil) {
            findViewById(R.id.panel_main_content).setVisibility(View.INVISIBLE);
            findViewById(R.id.panel_unlock_overlay).setVisibility(View.VISIBLE);
            MathUnlock.bind(findViewById(R.id.math_form), () -> {
                settingsUnlockedUntil = SystemClock.elapsedRealtime() + 300_000;
                openSettings();
            }, this::finish);
        } else {
            openSettings();
        }
    }

    private void openSettings() {
        findViewById(R.id.panel_unlock_overlay).setVisibility(View.GONE);
        findViewById(R.id.panel_main_content).setVisibility(View.VISIBLE);
        findViewById(scheduleMode.getCheckedRadioButtonId()).requestFocus();
    }

    @Override
    protected void onPause() {
        findViewById(R.id.panel_main_content).removeCallbacks(updateUsage);
        super.onPause();
    }

    private void pickLanguage() {
        AppLanguage[] choices = AppLanguage.values();
        String[] labels = new String[choices.length];
        for (AppLanguage choice : choices) {
            labels[choice.ordinal()] = getString(choice.label);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.language)
                .setSingleChoiceItems(labels, AppLanguage.selected(this).ordinal(), (dialog, index) -> {
                    dialog.dismiss();
                    // Android may keep the activity when both choices resolve to the same locale.
                    text(R.id.language_value, labels[index]);
                    choices[index].apply(this);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showSettings() {
        text(R.id.language_value, getString(AppLanguage.selected(this).label));
        boolean split = prefs.isSplit();
        scheduleMode.check(split ? R.id.mode_split : R.id.mode_unified);
        findViewById(R.id.row_language).setNextFocusDownId(scheduleMode.getCheckedRadioButtonId());
        bindColumn(findViewById(R.id.primary_column), split ? Schedule.SCHOOL_DAY : Schedule.UNIFIED);
        View weekend = findViewById(R.id.weekend_column);
        weekend.setVisibility(split ? View.VISIBLE : View.GONE);
        if (split) {
            bindColumn(weekend, Schedule.WEEKEND);
        }

        Switch autoStart = findViewById(R.id.switch_auto_start);
        autoStart.setChecked(prefs.isAutoStartEnabled());
        int count = prefs.getTrackedAppPackages().size();
        text(R.id.tv_tracked_apps_value, count == 0 ? getString(R.string.all_apps)
                : getResources().getQuantityString(R.plurals.selected_apps, count, count));
        showUsage();
    }

    private void bindColumn(View column, Schedule schedule) {
        boolean unified = schedule == Schedule.UNIFIED;
        TextView heading = column.findViewById(R.id.schedule_heading);
        heading.setVisibility(unified ? View.GONE : View.VISIBLE);
        if (!unified) {
            heading.setText(schedule == Schedule.SCHOOL_DAY
                    ? R.string.school_days_heading : R.string.weekend_heading);
        }

        row(column.findViewById(R.id.row_start_time), R.string.start_time,
                TimeUtils.formatTimeOfDay(prefs.get(schedule, Setting.START)), () -> pickClock(schedule, true));
        row(column.findViewById(R.id.row_bedtime), R.string.bedtime,
                TimeUtils.formatTimeOfDay(prefs.get(schedule, Setting.BEDTIME)), () -> pickClock(schedule, false));
        durationRow(column.findViewById(R.id.row_daily_limit), schedule, Setting.DAILY,
                R.string.daily_limit_title, R.string.daily_limit, 0, 1440, 10);
        durationRow(column.findViewById(R.id.row_continuous_limit), schedule, Setting.CONTINUOUS,
                R.string.continuous_limit_title, R.string.continuous_limit, 1, 120, 1);
        durationRow(column.findViewById(R.id.row_rest_duration), schedule, Setting.REST,
                R.string.rest_duration_title, R.string.rest, 1, 90, 1);
    }

    private String settingTitle(Schedule schedule, int title) {
        if (schedule == Schedule.UNIFIED) return getString(title);
        int days = schedule == Schedule.SCHOOL_DAY ? R.string.school_day : R.string.weekend;
        return getString(R.string.schedule_setting, getString(days), getString(title));
    }

    private void durationRow(View row, Schedule schedule, Setting setting, int title, int compactTitle,
                             int min, int max, int step) {
        int minutes = prefs.get(schedule, setting);
        row(row, schedule == Schedule.UNIFIED ? title : compactTitle, TimeUtils.formatMinutes(this, minutes),
                () -> pickDuration(settingTitle(schedule, title), minutes, min, max, step,
                        value -> prefs.set(schedule, setting, value)));
    }

    private void row(View row, int label, String value, Runnable edit) {
        ((TextView) row.findViewById(R.id.label_setting)).setText(label);
        ((TextView) row.findViewById(R.id.value_setting)).setText(value);
        row.setOnClickListener(v -> edit.run());
    }

    private void text(int id, String value) {
        ((TextView) findViewById(id)).setText(value);
    }

    private void showUsage() {
        // The summary always follows today's schedule, even when both columns are visible.
        Calendar now = Calendar.getInstance();
        Schedule today = prefs.activeSchedule(now);
        int label = today == Schedule.UNIFIED ? R.string.unified_schedule
                : today == Schedule.SCHOOL_DAY ? R.string.school_day : R.string.weekend;
        text(R.id.tv_active_schedule, getString(R.string.active_schedule, getString(label),
                TimeUtils.formatTimeOfDay(prefs.get(today, Setting.START)),
                TimeUtils.formatTimeOfDay(prefs.get(today, Setting.BEDTIME))));
        int limit = prefs.get(today, Setting.DAILY);
        text(R.id.tv_stat_daily_limit, TimeUtils.formatMinutes(this, limit));
        text(R.id.tv_stat_continuous_limit, TimeUtils.formatMinutes(this, prefs.get(today, Setting.CONTINUOUS)));
        text(R.id.tv_stat_rest_duration, TimeUtils.formatMinutes(this, prefs.get(today, Setting.REST)));
        ViewingSession session = prefs.loadSession();
        int used = TimeUtils.day(now).equals(session.day())
                ? (int) (session.todayMs() / 60_000) : 0;
        text(R.id.tv_big_today_usage, TimeUtils.formatMinutes(this, used));
        text(R.id.tv_stat_remaining, TimeUtils.formatMinutes(this, Math.max(0, limit - used)));
        ProgressBar progress = findViewById(R.id.progress_today_usage);
        progress.setProgress(limit == 0 ? 100 : Math.min(100, used * 100 / limit));
    }

    private NumberPicker picker(int min, int max, int current, NumberPicker.Formatter format) {
        NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(min);
        picker.setMaxValue(max);
        picker.setFormatter(format);
        picker.setValue(current);
        picker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        picker.setFocusable(true);
        picker.setFocusableInTouchMode(true);
        return picker;
    }

    private void pickClock(Schedule schedule, boolean start) {
        Setting setting = start ? Setting.START : Setting.BEDTIME;
        int value = prefs.get(schedule, setting);
        NumberPicker.Formatter digits = i -> String.format(Locale.ROOT, "%02d", i);
        NumberPicker hour = picker(0, 23, value / 60, digits);
        NumberPicker minute = picker(0, 59, value % 60, digits);
        LinearLayout container = new LinearLayout(this);
        container.setGravity(Gravity.CENTER);
        container.addView(hour);
        TextView separator = new TextView(this);
        separator.setText(" : ");
        container.addView(separator);
        container.addView(minute);
        new AlertDialog.Builder(this)
                .setTitle(settingTitle(schedule, start ? R.string.start_time : R.string.bedtime))
                .setView(container)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.submit, (dialog, which) -> {
                    int selected = hour.getValue() * 60 + minute.getValue();
                    if (!ViewingSession.Rules.validWindow(start ? selected : prefs.get(schedule, Setting.START),
                            start ? prefs.get(schedule, Setting.BEDTIME) : selected)) {
                        Toast.makeText(this, R.string.invalid_window, Toast.LENGTH_LONG).show();
                        return;
                    }
                    prefs.set(schedule, setting, selected);
                    showSettings();
                }).show();
    }

    interface SaveMinutes { void save(int value); }

    private void pickDuration(String title, int value, int min, int max, int step, SaveMinutes save) {
        NumberPicker number = picker(min / step, max / step, value / step,
                i -> TimeUtils.formatMinutes(this, i * step));
        new AlertDialog.Builder(this).setTitle(title).setView(number)
                .setPositiveButton(R.string.submit, (dialog, which) -> {
                    save.save(number.getValue() * step);
                    showSettings();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void requestStart() {
        if (!UsageMonitorService.canDraw(this)) {
            new AlertDialog.Builder(this).setTitle(R.string.overlay_permission)
                    .setMessage(R.string.overlay_explanation)
                    .setPositiveButton(R.string.open_settings, (dialog, which) -> {
                        try {
                            startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())), OVERLAY_PERMISSION);
                        } catch (ActivityNotFoundException e) {
                            Toast.makeText(this, R.string.overlay_manual, Toast.LENGTH_LONG).show();
                        }
                    }).setNegativeButton(R.string.cancel, null).show();
            return;
        }
        requestNotificationPermission();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
        } else {
            startMonitoring();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == OVERLAY_PERMISSION && UsageMonitorService.canDraw(this)) requestStart();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == NOTIFICATION_PERMISSION) startMonitoring();
    }

    private void startMonitoring() {
        if (!prefs.getTrackedAppPackages().isEmpty() && !ForegroundAppHelper.canDetectApps(this)) {
            Toast.makeText(this, R.string.usage_permission, Toast.LENGTH_LONG).show();
            return;
        }
        UsageMonitorService.start(this);
        Toast.makeText(this, R.string.monitoring, Toast.LENGTH_SHORT).show();
        finish();
    }
}
