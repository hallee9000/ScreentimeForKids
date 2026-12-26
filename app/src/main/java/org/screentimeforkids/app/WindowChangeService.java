package org.screentimeforkids.app;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/** Optional fallback for TVs without foreground usage events. */
public class WindowChangeService extends AccessibilityService {
    static boolean connected;
    static String foreground;

    @Override
    protected void onServiceConnected() {
        connected = true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence pkg = event.getPackageName();
        // Our own overlay must not replace the app that is playing underneath it.
        if (pkg != null && !getPackageName().contentEquals(pkg)
                && !ForegroundAppHelper.isSystemOverlay(pkg.toString())) {
            foreground = pkg.toString();
        }
    }

    @Override
    public void onDestroy() {
        connected = false;
        foreground = null;
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {}
}
