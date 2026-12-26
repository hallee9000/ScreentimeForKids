package org.screentimeforkids.app;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;

import java.util.List;
import java.util.Set;

final class ForegroundAppHelper {
    private long lastQuery;
    private String foreground;
    private boolean wasTracked;
    private boolean hasForegroundEvents;

    static boolean isSystemOverlay(String pkg) {
        return "android".equals(pkg) || "com.android.systemui".equals(pkg);
    }

    static boolean canDetectApps(Context context) {
        return WindowChangeService.connected || hasUsageAccess(context);
    }

    private static boolean hasUsageAccess(Context context) {
        AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
        return ops != null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    boolean isTracked(Context context, Set<String> apps, long now) {
        if (apps.isEmpty()) {
            lastQuery = 0;
            wasTracked = false;
            return true;
        }
        String current = WindowChangeService.foreground;
        if (current == null && hasUsageAccess(context)) {
            current = queryForeground(context, now);
        }
        // Some TVs hand playback to their system player without leaving the selected app.
        if (current != null && !apps.contains(current)
                && (current.contains("systemplayer") || current.contains("sonysystemservice")
                || current.contains("hisense") && current.contains("player")
                || current.contains("tcl") && current.contains("player"))) {
            return wasTracked;
        }
        wasTracked = current != null && apps.contains(current);
        return wasTracked;
    }

    private String queryForeground(Context context, long now) {
        // The system service exists on API 21, but the named constant was added in API 22.
        @android.annotation.SuppressLint("InlinedApi")
        UsageStatsManager manager = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        if (manager == null) return null;
        boolean initial = lastQuery == 0 || now < lastQuery || now - lastQuery > 60_000;
        long start = initial ? now - 2 * 60 * 60_000L : lastQuery - 2000;
        UsageEvents events = manager.queryEvents(start, now);
        if (initial) {
            foreground = null;
            hasForegroundEvents = false;
        }
        if (events != null) {
            UsageEvents.Event event = new UsageEvents.Event();
            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                if (event.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND
                        && !isSystemOverlay(event.getPackageName())) {
                    hasForegroundEvents = true;
                    foreground = event.getPackageName();
                }
            }
        }
        // Some TVs expose only aggregate usage statistics.
        if (!hasForegroundEvents || events == null) {
            long latest = now - 6 * 60 * 60_000L;
            List<UsageStats> stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, latest, now);
            if (stats != null) {
                for (UsageStats stat : stats) {
                    if (stat.getLastTimeUsed() > latest && !isSystemOverlay(stat.getPackageName())) {
                        foreground = stat.getPackageName();
                        latest = stat.getLastTimeUsed();
                    }
                }
            }
        }
        lastQuery = now;
        return foreground;
    }
}
