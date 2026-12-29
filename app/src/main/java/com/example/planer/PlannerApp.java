package com.example.planer;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.example.planer.notifications.RefreshWorker;
import com.example.planer.notifications.ReminderScheduler;
import com.example.planer.settings.PlannerSettings;

import java.util.concurrent.TimeUnit;

public class PlannerApp extends Application {
    public static final String CHANNEL_REMINDERS = "task_reminders";
    public static final String CHANNEL_PINNED = "nearest_task";

    @Override
    public void onCreate() {
        super.onCreate();
        PlannerSettings.applySavedTheme(this);
        createChannels();
        ReminderScheduler.refreshAll(this);
        PeriodicWorkRequest refresh = new PeriodicWorkRequest.Builder(RefreshWorker.class, 1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.HOURS)
                .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "planner_periodic_refresh", ExistingPeriodicWorkPolicy.UPDATE, refresh);
    }

    private void createChannels() {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;

        NotificationChannel reminders = new NotificationChannel(
                CHANNEL_REMINDERS,
                getString(R.string.channel_reminders),
                NotificationManager.IMPORTANCE_HIGH);
        reminders.setDescription(getString(R.string.channel_reminders_desc));
        manager.createNotificationChannel(reminders);

        NotificationChannel pinned = new NotificationChannel(
                CHANNEL_PINNED,
                getString(R.string.channel_pinned),
                NotificationManager.IMPORTANCE_HIGH);
        pinned.setDescription(getString(R.string.channel_pinned_desc));
        pinned.setSound(null, null);
        pinned.enableVibration(false);
        manager.createNotificationChannel(pinned);
    }
}
