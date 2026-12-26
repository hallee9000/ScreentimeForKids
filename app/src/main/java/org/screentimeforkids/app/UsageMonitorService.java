package org.screentimeforkids.app;

import android.app.LocaleManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.LocaleList;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.Calendar;

public class UsageMonitorService extends Service {
    private static final String CHANNEL = "monitoring";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ForegroundAppHelper foreground = new ForegroundAppHelper();
    private final Runnable tick = this::refresh;
    private PreferencesManager prefs;
    private ViewingSession session;
    private OverlayManager overlays;
    private PowerManager power;
    private long lastSavedUsage;
    private Context displayContext;
    private String displayLanguages;

    private final SharedPreferences.OnSharedPreferenceChangeListener languageListener =
            (preferences, key) -> onLanguageChanged(getResources().getConfiguration());

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction())
                    && updateDisplayLanguage(getResources().getConfiguration())) {
                showNotification();
            }
            refresh();
        }
    };

    static boolean canDraw(Context context) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context);
    }

    static void start(Context context) {
        Intent intent = new Intent(context, UsageMonitorService.class);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new PreferencesManager(this);
        session = prefs.loadSession();
        power = (PowerManager) getSystemService(POWER_SERVICE);
        updateDisplayLanguage(getResources().getConfiguration());
        if (Build.VERSION.SDK_INT < 33) {
            AppLanguage.preferences(this).registerOnSharedPreferenceChangeListener(languageListener);
        }
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_LOCALE_CHANGED);
        registerReceiver(screenReceiver, filter);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        showNotification();
        refresh();
        return START_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        onLanguageChanged(newConfig);
    }

    private void onLanguageChanged(Configuration newConfig) {
        if (updateDisplayLanguage(newConfig)) {
            showNotification();
            refresh();
        }
    }

    private boolean updateDisplayLanguage(Configuration config) {
        Configuration legacyOverride = AppLanguage.legacyOverride(this);
        if (legacyOverride != null) config = legacyOverride;
        Configuration language = new Configuration();
        String tags;
        if (Build.VERSION.SDK_INT >= 24) {
            LocaleList locales = config.getLocales();
            if (Build.VERSION.SDK_INT >= 33) {
                // A newly started service can receive the system locale before the app override.
                LocaleManager manager = getSystemService(LocaleManager.class);
                LocaleList override = manager.getApplicationLocales();
                locales = override.isEmpty() ? manager.getSystemLocales() : override;
            }
            language.setLocales(locales);
            tags = locales.toLanguageTags();
        } else {
            language.setLocale(config.locale);
            tags = config.locale.toLanguageTag();
        }
        if (tags.equals(displayLanguages)) return false;
        displayLanguages = tags;
        displayContext = createConfigurationContext(language);
        if (overlays != null) overlays.hide();
        overlays = new OverlayManager(displayContext, this::handleAction);
        return true;
    }

    private void showNotification() {
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    displayContext.getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
            builder = new Notification.Builder(this, CHANNEL);
        } else {
            builder = new Notification.Builder(this);
        }
        Notification notification = builder.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(displayContext.getString(R.string.app_name))
                .setContentText(displayContext.getString(R.string.monitoring)).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, notification);
        }
    }

    private void handleAction(ViewingSession.State source) {
        if (session.state() != source) return;
        if (source == ViewingSession.State.LIGHT_PROMPT) {
            session.confirmLight();
        } else if (source == ViewingSession.State.REST && System.currentTimeMillis() >= session.restUntil()) {
            session.finishRest();
        } else {
            session.unlock(SystemClock.elapsedRealtime());
        }
        refresh();
    }

    private void refresh() {
        handler.removeCallbacks(tick);
        if (!canDraw(this)) {
            stopSelf();
            return;
        }
        boolean screenOn = power.isInteractive();
        long now = SystemClock.elapsedRealtime();
        Calendar clock = Calendar.getInstance();
        int minute = clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE);
        int millisOfDay = minute * 60_000 + clock.get(Calendar.SECOND) * 1000 + clock.get(Calendar.MILLISECOND);
        long wall = clock.getTimeInMillis();
        ViewingSession.Rules rules = prefs.rules(clock);
        boolean tracked = screenOn && minute >= rules.start && minute < rules.bedtime
                && foreground.isTracked(this, prefs.getTrackedAppPackages(), wall);
        ViewingSession.State previous = session.state();
        String day = session.day();
        session.update(TimeUtils.day(clock), millisOfDay, now, wall, screenOn, tracked, rules);
        if (session.state() != previous || !day.equals(session.day()) || !screenOn
                || session.todayMs() - lastSavedUsage >= 5000) {
            prefs.saveSession(session);
            lastSavedUsage = session.todayMs();
        }
        if (!screenOn) {
            overlays.hide();
            return;
        }
        overlays.render(session, rules, wall);
        long delay = Math.min(1000, 60_000 - millisOfDay % 60_000);
        handler.postDelayed(tick, Math.max(1, delay - (SystemClock.elapsedRealtime() - now)));
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        unregisterReceiver(screenReceiver);
        if (Build.VERSION.SDK_INT < 33) {
            AppLanguage.preferences(this).unregisterOnSharedPreferenceChangeListener(languageListener);
        }
        prefs.saveSession(session);
        overlays.hide();
        super.onDestroy();
    }
}
