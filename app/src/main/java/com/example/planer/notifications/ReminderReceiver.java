package com.example.planer.notifications;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        boolean refreshOnly = ReminderScheduler.ACTION_REFRESH_PINNED.equals(intent.getAction());
        long taskId = refreshOnly ? -1 : intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1);
        if (!refreshOnly && taskId <= 0) return;
        final PendingResult pendingResult = goAsync();
        final Context appContext = context.getApplicationContext();
        new Thread(() -> {
            try {
                if (!refreshOnly) ReminderScheduler.showReminderNow(appContext, taskId);
                ReminderScheduler.refreshAllNow(appContext);
            } catch (Exception ignored) {
            } finally {
                pendingResult.finish();
            }
        }, "planner-reminder").start();
    }
}
