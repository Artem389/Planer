package com.example.planer.notifications;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.planer.PlannerApp;
import com.example.planer.R;
import com.example.planer.data.AppDatabase;
import com.example.planer.data.PlannerDao;
import com.example.planer.data.Task;
import com.example.planer.settings.PlannerSettings;
import com.example.planer.ui.tasks.TaskEditActivity;
import com.example.planer.util.RichText;
import com.example.planer.util.TaskLogic;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ReminderScheduler {
    public static final String EXTRA_TASK_ID = "reminder_task_id";
    public static final String ACTION_TASK_REMINDER = "com.example.planer.ACTION_TASK_REMINDER";
    public static final String ACTION_REFRESH_PINNED = "com.example.planer.ACTION_REFRESH_PINNED";
    private static final int PINNED_ID = 9000;
    private static final int REFRESH_ALARM_REQUEST_CODE = 910001;
    private static final int REMINDER_ID_BASE = 20000;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private ReminderScheduler() {
    }

    public static void refreshAll(Context context) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                refreshAllNow(app);
            } catch (Exception ignored) {
            }
        });
    }

    public static synchronized void refreshAllNow(Context context) {
        PlannerDao dao = AppDatabase.get(context).plannerDao();
        List<Task> tasks = dao.getTasksSync();
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);

        for (Task task : tasks) cancelAlarm(context, alarmManager, task.id);
        cancelRefreshAlarm(context, alarmManager);
        if (!PlannerSettings.notificationsEnabled(context)) {
            NotificationManagerCompat.from(context).cancelAll();
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        int leadMinutes = PlannerSettings.getReminderLeadMinutes(context);
        for (Task task : tasks) {
            if (!task.isActive()) continue;
            LocalDateTime time = TaskLogic.reminderTimeOf(task);
            if (time == null) continue;
            time = time.minusMinutes(leadMinutes);
            if (time.isAfter(now)) scheduleAlarm(context, alarmManager, task.id, time);
        }
        updatePinned(context, tasks);
        schedulePinnedRefresh(context, alarmManager, tasks, now);
    }

    private static void scheduleAlarm(Context context, AlarmManager alarmManager, long taskId, LocalDateTime time) {
        scheduleAlarm(context, alarmManager, alarmIntent(context, taskId), time);
    }

    private static void scheduleAlarm(Context context, AlarmManager alarmManager,
                                      PendingIntent pendingIntent, LocalDateTime time) {
        if (alarmManager == null) return;
        long millis = time.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent);
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent);
            }
        } catch (SecurityException e) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent);
            } catch (Exception ignored) {
            }
        }
    }

    private static void cancelAlarm(Context context, AlarmManager alarmManager, long taskId) {
        if (alarmManager == null) return;
        try {
            alarmManager.cancel(alarmIntent(context, taskId));
        } catch (Exception ignored) {
        }
    }

    private static void cancelRefreshAlarm(Context context, AlarmManager alarmManager) {
        if (alarmManager == null) return;
        try {
            alarmManager.cancel(refreshIntent(context));
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent alarmIntent(Context context, long taskId) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_TASK_REMINDER);
        intent.putExtra(EXTRA_TASK_ID, taskId);
        return PendingIntent.getBroadcast(context, alarmRequestCode(taskId), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent refreshIntent(Context context) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_REFRESH_PINNED);
        return PendingIntent.getBroadcast(context, REFRESH_ALARM_REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedulePinnedRefresh(Context context, AlarmManager alarmManager,
                                              List<Task> tasks, LocalDateTime now) {
        if (!PlannerSettings.pinnedEnabled(context) || !canNotify(context)) return;
        LocalDateTime at = TaskLogic.nextOverdueMoment(tasks, now);
        if (at == null) return;
        scheduleAlarm(context, alarmManager, refreshIntent(context), at);
    }

    public static void showReminderNow(Context context, long taskId) {
        if (!PlannerSettings.notificationsEnabled(context)) return;
        if (!canNotify(context)) return;
        PlannerDao dao = AppDatabase.get(context).plannerDao();
        Task task = dao.getTaskSync(taskId);
        if (task == null || !task.isActive()) return;
        List<Task> tasks = dao.getTasksSync();
        Task root = TaskLogic.rootOf(task, tasks);
        if (root == null) root = task;
        TaskLogic.Due ownDue = TaskLogic.ownDue(task);
        if (ownDue == null) return;

        String text = (task.parentId == null ? "" : "Подпункт: " + RichText.toPlain(task.title) + " · ")
                + TaskLogic.dueLabel(ownDue);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, PlannerApp.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_stat_planner)
                .setColor(ContextCompat.getColor(context, R.color.primary))
                .setContentTitle(RichText.toPlain(root.title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(taskContentIntent(context, root.id, task.id))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
        NotificationManagerCompat.from(context).notify(
                REMINDER_ID_BASE + (int) (taskId % 100000), builder.build());
    }

    private static void updatePinned(Context context, List<Task> tasks) {
        if (!PlannerSettings.notificationsEnabled(context) || !PlannerSettings.pinnedEnabled(context)) {
            NotificationManagerCompat.from(context).cancel(PINNED_ID);
            return;
        }
        if (!canNotify(context)) {
            NotificationManagerCompat.from(context).cancel(PINNED_ID);
            return;
        }
        TaskLogic.Overview overview = TaskLogic.overview(tasks);
        Task root = overview.displayedRoot();
        if (root == null) {
            NotificationManagerCompat.from(context).cancel(PINNED_ID);
            return;
        }
        String meta = TaskLogic.overviewSummary(overview);
        if (meta.isEmpty()) {
            NotificationManagerCompat.from(context).cancel(PINNED_ID);
            return;
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, PlannerApp.CHANNEL_PINNED)
                .setSmallIcon(R.drawable.ic_stat_planner)
                .setColor(ContextCompat.getColor(context, R.color.primary))
                .setContentTitle(RichText.toPlain(root.title))
                .setContentText(meta)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(meta))
                .setContentIntent(taskContentIntent(context, root.id, root.id))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
        Notification notification = builder.build();
        notification.flags |= Notification.FLAG_NO_CLEAR;
        NotificationManagerCompat.from(context).notify(PINNED_ID, notification);
    }

    private static PendingIntent taskContentIntent(Context context, long rootId, long requestSeed) {
        Intent intent = new Intent(context, TaskEditActivity.class);
        intent.putExtra(TaskEditActivity.EXTRA_TASK_ID, rootId);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, contentRequestCode(requestSeed), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int alarmRequestCode(long taskId) {
        return 100000 + (int) (taskId % 100000);
    }

    private static int contentRequestCode(long taskId) {
        return 500000 + (int) (taskId % 100000);
    }

    public static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }
}
