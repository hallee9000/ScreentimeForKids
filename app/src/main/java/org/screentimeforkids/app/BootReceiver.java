package org.screentimeforkids.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (new PreferencesManager(context).isAutoStartEnabled()
                && UsageMonitorService.canDraw(context)) {
            try {
                UsageMonitorService.start(context);
            } catch (IllegalStateException | SecurityException e) {
                Log.w("BootReceiver", "Unable to start monitoring in background", e);
            }
        }
    }
}
