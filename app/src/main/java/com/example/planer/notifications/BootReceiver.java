package com.example.planer.notifications;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pendingResult = goAsync();
        final Context appContext = context.getApplicationContext();
        new Thread(() -> {
            try {
                ReminderScheduler.refreshAllNow(appContext);
            } catch (Exception ignored) {
            } finally {
                pendingResult.finish();
            }
        }, "planner-boot-refresh").start();
    }
}
