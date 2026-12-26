package org.screentimeforkids.app;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import java.util.Locale;

enum AppLanguage {
    SYSTEM("", R.string.follow_system),
    ENGLISH("en-US", R.string.language_english),
    CHINESE("zh-CN", R.string.language_chinese);

    private static final String KEY = "language";
    private final String tag;
    final int label;

    AppLanguage(String tag, int label) {
        this.tag = tag;
        this.label = label;
    }

    // Android 12 and earlier have no system store for per-app locales.
    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("AppLanguage", Context.MODE_PRIVATE);
    }

    static AppLanguage selected(Context context) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList locales = context.getSystemService(LocaleManager.class).getApplicationLocales();
            if (locales.isEmpty()) return SYSTEM;
            String language = locales.get(0).getLanguage();
            if ("zh".equals(language)) return CHINESE;
            if ("en".equals(language)) return ENGLISH;
            return SYSTEM;
        }
        String tag = preferences(context).getString(KEY, "");
        for (AppLanguage choice : values()) {
            if (choice.tag.equals(tag)) return choice;
        }
        return SYSTEM;
    }

    static Context wrap(Context base) {
        Configuration override = legacyOverride(base);
        return override == null ? base : base.createConfigurationContext(override);
    }

    static Configuration legacyOverride(Context context) {
        if (Build.VERSION.SDK_INT >= 33) return null;
        AppLanguage choice = selected(context);
        if (choice == SYSTEM) return null;
        Configuration override = new Configuration();
        override.setLocale(Locale.forLanguageTag(choice.tag));
        return override;
    }

    void apply(Activity activity) {
        if (this == selected(activity)) return;
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager.class)
                    .setApplicationLocales(LocaleList.forLanguageTags(tag));
        } else {
            preferences(activity).edit().putString(KEY, tag).apply();
            activity.recreate();
        }
    }
}
