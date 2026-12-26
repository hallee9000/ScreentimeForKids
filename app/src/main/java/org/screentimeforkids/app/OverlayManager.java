package org.screentimeforkids.app;

import android.content.Context;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import org.screentimeforkids.app.ViewingSession.State;

/** The timer and the blocking screen share one window and never overlap. */
final class OverlayManager {
    interface Action { void onAction(State source); }

    private final Context context;
    private final WindowManager windows;
    private final Action action;
    private View root;
    private State shown;

    OverlayManager(Context context, Action action) {
        this.context = context;
        this.windows = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.action = action;
    }

    void render(ViewingSession session, ViewingSession.Rules rules, long wall) {
        State state = session.state();
        boolean timer = state == State.WATCHING || state == State.PAUSED;
        if (shown != state) {
            hide();
            if (!attach(timer)) return;
            shown = state;
            if (!timer) {
                pauseMedia();
                root.findViewById(R.id.btn_action).requestFocus();
            }
        }
        if (timer) {
            TextView text = root.findViewById(R.id.tv_timer);
            if (session.earlyAccess()) {
                updateText(text, context.getString(R.string.early_access, TimeUtils.formatTimeOfDay(rules.start)));
            } else if (session.temporarilyUnlocked()) {
                updateText(text, context.getString(R.string.temporary_access));
            } else if (state == State.PAUSED) {
                updateText(text, context.getString(R.string.paused,
                        TimeUtils.duration(Math.max(0, rules.dailyMs - session.todayMs()))));
            } else {
                updateText(text, TimeUtils.duration(session.continuousMs()));
            }
            return;
        }

        TextView title = root.findViewById(R.id.title);
        TextView detail = root.findViewById(R.id.detail);
        Button button = root.findViewById(R.id.btn_action);
        boolean needsMath = true;
        int actionLabel = R.string.unlock_with_math;
        switch (state) {
            case LIGHT_PROMPT:
                updateText(title, context.getString(R.string.light_title));
                updateText(detail, context.getString(R.string.light_hint));
                actionLabel = R.string.light_confirm;
                needsMath = false;
                break;
            case BEFORE_START:
            case BEDTIME:
                updateText(title, context.getString(state == State.BEDTIME ? R.string.bedtime_title : R.string.before_start));
                updateText(detail, context.getString(R.string.window,
                        TimeUtils.formatTimeOfDay(rules.start), TimeUtils.formatTimeOfDay(rules.bedtime)));
                break;
            case DAILY_LIMIT:
                updateText(title, context.getString(R.string.daily_limit_reached));
                updateText(detail, context.getString(R.string.daily_usage,
                        TimeUtils.formatMinutes(context, (int) (session.todayMs() / 60_000))));
                break;
            case REST:
                long remaining = session.restUntil() - wall;
                if (remaining > 0) {
                    updateText(title, context.getString(R.string.rest_title));
                    updateText(detail, TimeUtils.duration(remaining + 999));
                    actionLabel = R.string.skip_rest;
                } else {
                    updateText(title, context.getString(R.string.rest_done));
                    updateText(detail, context.getString(R.string.remaining,
                            TimeUtils.duration(rules.dailyMs - session.todayMs())));
                    actionLabel = R.string.resume;
                    needsMath = false;
                }
                break;
            default:
                throw new IllegalStateException();
        }
        updateText(button, state == State.BEFORE_START
                ? context.getString(R.string.unlock_until_start, TimeUtils.formatTimeOfDay(rules.start))
                : context.getString(actionLabel));
        if (needsMath) {
            button.setOnClickListener(v -> showUnlock(state));
        } else {
            if (root.findViewById(R.id.math_form).getVisibility() == View.VISIBLE) closeUnlock();
            button.setOnClickListener(v -> action.onAction(state));
        }
    }

    // Avoid announcing the same reminder to accessibility services on every timer tick.
    private void updateText(TextView view, String text) {
        if (!text.contentEquals(view.getText())) view.setText(text);
    }

    private void showUnlock(State source) {
        View form = root.findViewById(R.id.math_form);
        root.findViewById(R.id.message).setVisibility(View.GONE);
        form.setVisibility(View.VISIBLE);
        MathUnlock.bind(form, () -> action.onAction(source), this::closeUnlock);
    }

    private void closeUnlock() {
        root.findViewById(R.id.math_form).setVisibility(View.GONE);
        root.findViewById(R.id.message).setVisibility(View.VISIBLE);
        root.findViewById(R.id.btn_action).requestFocus();
    }

    private boolean attach(boolean timer) {
        int size = timer ? WindowManager.LayoutParams.WRAP_CONTENT : WindowManager.LayoutParams.MATCH_PARENT;
        int flags = timer ? WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                : WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(size, size, type, flags,
                PixelFormat.TRANSLUCENT);
        params.gravity = timer ? Gravity.TOP | Gravity.END : Gravity.CENTER;
        View view = LayoutInflater.from(context).inflate(timer ? R.layout.overlay_timer : R.layout.overlay_limit, null);
        try {
            windows.addView(view, params);
            root = view;
            return true;
        } catch (WindowManager.BadTokenException | SecurityException e) {
            Log.w("OverlayManager", "Overlay unavailable", e);
            return false;
        }
    }

    void hide() {
        if (root != null) windows.removeView(root);
        shown = null;
        root = null;
    }

    private void pauseMedia() {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return;
        try {
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE));
        } catch (RuntimeException e) {
            Log.w("OverlayManager", "Unable to pause media", e);
        }
    }
}
