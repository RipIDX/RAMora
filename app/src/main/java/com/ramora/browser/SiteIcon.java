package com.ramora.browser;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import android.util.LruCache;

final class SiteIcon extends ImageView {
    private static final ExecutorService WORK = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(80);
    SiteIcon(Context context, String site) {
        super(context);
        setScaleType(ScaleType.FIT_CENTER);
        int padding = Math.round(6 * getResources().getDisplayMetrics().density);
        setPadding(padding, padding, padding, padding);
        setImageResource(R.drawable.ramora_icon);
        setContentDescription("Значок сайта");
        Bitmap cached = CACHE.get(site);
        if (cached != null) { setImageBitmap(cached); return; }
        WORK.execute(() -> {
            Bitmap icon = null;
            try {
                URL url = new URL(site);
                icon = fetch(url.getProtocol() + "://" + url.getAuthority() + "/favicon.ico");
                if (icon == null) icon = fetch("https://www.google.com/s2/favicons?sz=64&domain_url=" + URLEncoder.encode(site, "UTF-8"));
            } catch (Exception ignored) {}
            if (icon != null) {
                CACHE.put(site, icon);
                Bitmap result = icon;
                post(() -> setImageBitmap(result));
            }
        });
    }
    private static Bitmap fetch(String address) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(3500); connection.setReadTimeout(3500);
            try (java.io.InputStream stream = connection.getInputStream(); java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                byte[] block = new byte[4096]; int count;
                while ((count = stream.read(block)) >= 0) {
                    if (bytes.size() + count > 512 * 1024) return null;
                    bytes.write(block, 0, count);
                }
                byte[] data = bytes.toByteArray();
                BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
                bounds.inJustDecodeBounds = false; bounds.inSampleSize = Math.max(1, Math.max(bounds.outWidth, bounds.outHeight) / 96);
                return BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            }
        } catch (Exception ignored) { return null; }
        finally { if (connection != null) connection.disconnect(); }
    }
}
