package com.example.planer.settings;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

public final class PlannerSettings {
    private static final String PREFS = "planner_settings";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_NOTIFICATIONS_ENABLED = "notifications_enabled";
    private static final String KEY_REMINDER_LEAD_MINUTES = "reminder_lead_minutes";
    private static final String KEY_PINNED_ENABLED = "pinned_enabled";

    public static final int[] REMINDER_LEAD_OPTIONS = {0, 5, 10, 15, 30, 60, 120, 1440};

    private PlannerSettings() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int getThemeMode(Context context) {
        int mode = prefs(context).getInt(KEY_THEME_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        if (mode != AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                && mode != AppCompatDelegate.MODE_NIGHT_NO
                && mode != AppCompatDelegate.MODE_NIGHT_YES) {
            return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
        return mode;
    }

    public static void setThemeMode(Context context, int mode) {
        prefs(context).edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    public static void applySavedTheme(Context context) {
        AppCompatDelegate.setDefaultNightMode(getThemeMode(context));
    }

    public static boolean notificationsEnabled(Context context) {
        return prefs(context).getBoolean(KEY_NOTIFICATIONS_ENABLED, true);
    }

    public static void setNotificationsEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply();
    }

    public static int getReminderLeadMinutes(Context context) {
        return Math.max(0, prefs(context).getInt(KEY_REMINDER_LEAD_MINUTES, 0));
    }

    public static void setReminderLeadMinutes(Context context, int minutes) {
        prefs(context).edit().putInt(KEY_REMINDER_LEAD_MINUTES, Math.max(0, minutes)).apply();
    }

    public static boolean pinnedEnabled(Context context) {
        return prefs(context).getBoolean(KEY_PINNED_ENABLED, true);
    }

    public static void setPinnedEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_PINNED_ENABLED, enabled).apply();
    }

    public static String leadLabel(int minutes) {
        if (minutes <= 0) return "В момент срока";
        if (minutes == 1440) return "За 1 день";
        if (minutes % 60 == 0) {
            int hours = minutes / 60;
            if (hours == 1) return "За 1 час";
            if (hours >= 2 && hours <= 4) return "За " + hours + " часа";
            return "За " + hours + " часов";
        }
        if (minutes == 1) return "За 1 минуту";
        if (minutes >= 2 && minutes <= 4) return "За " + minutes + " минуты";
        return "За " + minutes + " минут";
    }

    public static String themeLabel(int mode) {
        if (mode == AppCompatDelegate.MODE_NIGHT_NO) return "Светлая";
        if (mode == AppCompatDelegate.MODE_NIGHT_YES) return "Тёмная";
        return "Как в системе";
    }
}
