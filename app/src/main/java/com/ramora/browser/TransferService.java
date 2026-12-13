package com.ramora.browser;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import java.io.*;
import java.util.concurrent.*;

public final class TransferService extends Service {
    private static final ConcurrentHashMap<String, Task> TASKS = new ConcurrentHashMap<>();
    private static final java.util.Set<String> STARTED = ConcurrentHashMap.newKeySet();
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private TransferStore store;
    private final java.util.Set<String> owned = ConcurrentHashMap.newKeySet();
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private int lastStartId;
    private final Runnable stopIfIdle = () -> { if (TASKS.isEmpty() && owned.isEmpty()) { stopForeground(true); stopSelfResult(lastStartId); } };
    private static final int NOTICE = 610;
    static final class Task {
        final InputStream input;
        volatile boolean cancelled;
        Task(InputStream input) { this.input = input; }
        void cancel() { cancelled = true; try { input.close(); } catch (IOException ignored) {} }
    }
    static String start(Context context, InputStream input, String name, String mime, String category, long total) {
        TransferStore store = new TransferStore(context);
        String id = store.create(name, mime, category, total);
        TASKS.put(id, new Task(input));
        try { context.startForegroundService(new Intent(context, TransferService.class).putExtra("id", id)); }
        catch (RuntimeException error) {
            Task task = TASKS.remove(id); if (task != null) task.cancel();
            store.update(id, "failed", 0, "Не удалось запустить загрузку");
        }
        return id;
    }
    static void cancel(String id) { Task task = TASKS.get(id); if (task != null) task.cancel(); }
    @Override public void onCreate() {
        super.onCreate(); AppLanguage.wrap(this); store = new TransferStore(this);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("transfers", AppLanguage.text("Загрузки"), NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        main.removeCallbacks(stopIfIdle); lastStartId = startId;
        startForeground(NOTICE, notification());
        String id = intent == null ? "" : intent.getStringExtra("id");
        Task task = id == null ? null : TASKS.get(id);
        if (task == null) { main.postDelayed(stopIfIdle, 1500); return START_NOT_STICKY; }
        if (STARTED.add(id)) { owned.add(id); worker.execute(() -> copy(id, task)); }
        return START_NOT_STICKY;
    }
    private Notification notification() {
        Intent open = new Intent(this, BrowserActivity.class).setAction("com.ramora.DOWNLOADS");
        PendingIntent action = PendingIntent.getActivity(this, 610, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "transfers").setSmallIcon(R.drawable.ramora_icon)
                .setContentTitle("RAMora · " + AppLanguage.text("Загрузки")).setContentText(AppLanguage.text("Сохранение файлов…"))
                .setContentIntent(action).setOngoing(true).setProgress(0, 0, true).build();
    }
    private void copy(String id, Task task) {
        long[] state = {0, 0};
        File partial = store.file(id, true);
        try {
            TransferStore.Entry entry = store.get(id);
            long bytes = TransferWriter.copy(task.input, partial, store.file(id, false), entry == null ? -1 : entry.total(), () -> task.cancelled, count -> {
                state[0] = count;
                if (System.currentTimeMillis() - state[1] > 1000) { store.update(id, "running", count, ""); state[1] = System.currentTimeMillis(); }
            });
            store.update(id, "complete", bytes, "");
        } catch (Exception error) {
            partial.delete();
            store.update(id, task.cancelled ? "cancelled" : "failed", state[0], task.cancelled ? "" : AppLanguage.text("Сохранение не завершено: ") + error.getClass().getSimpleName());
        } finally {
            TASKS.remove(id); STARTED.remove(id); owned.remove(id);
            TransferStore.Entry result = store.get(id);
            if (result != null) try {
                Intent open = new Intent(this, BrowserActivity.class).setAction(result.category().equals("offline") ? "com.ramora.OFFLINE" : "com.ramora.DOWNLOADS");
                PendingIntent action = PendingIntent.getActivity(this, 610, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                getSystemService(NotificationManager.class).notify(id.hashCode(), new Notification.Builder(this, "transfers").setSmallIcon(R.drawable.ramora_icon)
                        .setContentTitle(result.name()).setContentText(AppLanguage.text(result.status().equals("complete") ? "Сохранено" : result.status().equals("cancelled") ? "Отменено" : "Ошибка загрузки"))
                        .setContentIntent(action).setAutoCancel(true).build());
            } catch (RuntimeException ignored) {}
            main.post(() -> { main.removeCallbacks(stopIfIdle); main.postDelayed(stopIfIdle, 1500); });
        }
    }
    @Override public void onTimeout(int startId, int type) { for (Task task : TASKS.values()) task.cancel(); stopForeground(true); stopSelf(); }
    @Override public void onDestroy() {
        main.removeCallbacks(stopIfIdle);
        for (String id : owned) {
            Task task = TASKS.get(id); if (task != null) task.cancel();
            TransferStore.Entry saved = store.get(id);
            if (saved != null && saved.status().equals("running")) store.update(saved.id(), "interrupted", saved.bytes(), AppLanguage.text("Загрузка прервана"));
            TASKS.remove(id); STARTED.remove(id);
        }
        worker.shutdownNow(); super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
