package org.screentimeforkids.app;

import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import java.util.Random;

final class MathUnlock {
    static void bind(View form, Runnable solved, Runnable cancel) {
        Random random = new Random();
        // Always provide a positive root for remotes without a minus key.
        int first = 1 + random.nextInt(20);
        int second = 1 + random.nextInt(20);
        TextView question = form.findViewById(R.id.tv_question);
        question.setText(form.getResources().getString(R.string.question, first + second, first * second));
        EditText answer = form.findViewById(R.id.et_answer);
        answer.setText("");
        View error = form.findViewById(R.id.tv_error);
        error.setVisibility(View.GONE);
        View submit = form.findViewById(R.id.btn_submit);
        submit.setOnClickListener(v -> {
            String input = answer.getText().toString().trim();
            if (input.equals(String.valueOf(first)) || input.equals(String.valueOf(second))) {
                solved.run();
            } else {
                error.setVisibility(View.VISIBLE);
                answer.selectAll();
                answer.requestFocus();
            }
        });
        answer.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            submit.performClick();
            return true;
        });
        form.findViewById(R.id.btn_cancel).setOnClickListener(v -> cancel.run());
        answer.requestFocus();
    }
}
