package com.ramora.browser;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.widget.*;
import java.util.concurrent.*;

public final class OfflineViewerActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private ImageView image;
    private TextView counter;
    private int page, count;
    private boolean busy, closed;
    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(AppLanguage.wrap(context)); }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TransferStore store = new TransferStore(this);
        String id = getIntent().getStringExtra("id");
        TransferStore.Entry entry = store.get(id);
        if (entry == null || !entry.status().equals("complete") || !entry.category().equals("offline")) { finish(); return; }
        android.content.SharedPreferences preferences = getSharedPreferences("browser", MODE_PRIVATE);
        int index = preferences.getInt("theme", 0);
        BrowserAppearance.Theme theme = BrowserAppearance.THEMES[Math.max(0, Math.min(index, BrowserAppearance.THEMES.length - 1))];
        if (preferences.contains("customColor")) theme = BrowserAppearance.customTheme(preferences.getInt("customColor", theme.accent()));
        getWindow().setStatusBarColor(theme.base()); getWindow().setNavigationBarColor(theme.base());
        LinearLayout screen = new LinearLayout(this); screen.setOrientation(LinearLayout.VERTICAL); screen.setBackgroundColor(theme.base());
        LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back = new Button(this); back.setText("‹"); back.setContentDescription(AppLanguage.text("Назад")); back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(54), dp(52)));
        TextView title = new TextView(this); title.setText(entry.name()); title.setTextSize(17); title.setTextColor(theme.accent()); title.setMaxLines(2);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1)); screen.addView(bar);
        ScrollView scroll = new ScrollView(this);
        image = new ImageView(this); image.setAdjustViewBounds(true); image.setScaleType(ImageView.ScaleType.FIT_CENTER); image.setBackgroundColor(Color.WHITE);
        scroll.addView(image, new ScrollView.LayoutParams(-1, -2)); screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout controls = new LinearLayout(this); controls.setGravity(Gravity.CENTER);
        Button previous = new Button(this); previous.setText("‹"); previous.setContentDescription(AppLanguage.text("Предыдущая страница")); previous.setOnClickListener(v -> showPage(page - 1));
        Button next = new Button(this); next.setText("›"); next.setContentDescription(AppLanguage.text("Следующая страница")); next.setOnClickListener(v -> showPage(page + 1));
        counter = new TextView(this); counter.setTextColor(theme.accent()); counter.setGravity(Gravity.CENTER);
        controls.addView(previous); controls.addView(counter, new LinearLayout.LayoutParams(0, -2, 1)); controls.addView(next);
        screen.addView(controls); setContentView(screen);
        worker.execute(() -> {
            try {
                descriptor = ParcelFileDescriptor.open(store.file(id, false), ParcelFileDescriptor.MODE_READ_ONLY);
                renderer = new PdfRenderer(descriptor); int pages = renderer.getPageCount();
                runOnUiThread(() -> { if (!closed) { count = pages; showPage(0); } });
            } catch (Exception error) { runOnUiThread(() -> { Toast.makeText(this, AppLanguage.text("Не удалось открыть PDF"), Toast.LENGTH_LONG).show(); finish(); }); }
        });
    }
    private void showPage(int index) {
        if (closed || busy || index < 0 || index >= count) return;
        busy = true; int width = Math.min(1600, getResources().getDisplayMetrics().widthPixels);
        worker.execute(() -> {
            try (PdfRenderer.Page current = renderer.openPage(index)) {
                double scale = Math.min((double) width / current.getWidth(), Math.sqrt(2000000.0 / ((double) current.getWidth() * current.getHeight())));
                Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int) (current.getWidth() * scale)), Math.max(1, (int) (current.getHeight() * scale)), Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE); current.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                runOnUiThread(() -> { busy = false; if (!closed) { page = index; image.setImageBitmap(bitmap); counter.setText((page + 1) + " / " + count); } else bitmap.recycle(); });
            } catch (Exception error) { runOnUiThread(() -> { busy = false; if (!closed) Toast.makeText(this, AppLanguage.text("Не удалось открыть PDF"), Toast.LENGTH_LONG).show(); }); }
        });
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onDestroy() {
        closed = true;
        worker.execute(() -> { try { if (renderer != null) renderer.close(); if (descriptor != null) descriptor.close(); } catch (Exception ignored) {} });
        worker.shutdown(); super.onDestroy();
    }
}
