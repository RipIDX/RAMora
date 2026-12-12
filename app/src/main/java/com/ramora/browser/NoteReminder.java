package com.ramora.browser;

import android.app.*;
import android.content.*;
import android.os.Build;

public final class NoteReminder extends BroadcastReceiver {
    static void schedule(Context context, String title, long time) {
        int id = (int) (time ^ title.hashCode());
        Intent intent = new Intent(context, NoteReminder.class).putExtra("title", title).putExtra("id", id);
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        context.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending);
    }
    @Override public void onReceive(Context context, Intent intent) {
        context = AppLanguage.wrap(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("notes", AppLanguage.text("Напоминания заметок"), NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(context, BrowserActivity.class).setAction("com.ramora.NOTES");
        PendingIntent action = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            manager.notify(intent.getIntExtra("id", 1), new Notification.Builder(context, "notes")
                    .setSmallIcon(R.drawable.ramora_icon).setContentTitle(intent.getStringExtra("title"))
                    .setContentText(AppLanguage.text("Напоминание о заметке")).setContentIntent(action).setAutoCancel(true).build());
        } catch (SecurityException ignored) {}
    }
}
