package com.ramora.browser;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewOutlineProvider;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import android.util.LruCache;

final class SiteIcon extends ImageView {
    private static final ExecutorService WORK = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(4 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    SiteIcon(Context context, String site) {
        super(context);
        setScaleType(ScaleType.FIT_CENTER);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) { outline.setOval(0, 0, view.getWidth(), view.getHeight()); }
        });
        setClipToOutline(true);
        setImageResource(R.drawable.ramora_icon);
        setContentDescription(AppLanguage.text("Значок сайта"));
        Bitmap cached = CACHE.get(site);
        if (cached != null) { setImageBitmap(cached); return; }
        WORK.execute(() -> {
            Bitmap icon = null;
            try {
                URL url = new URL(site);
                String origin = url.getProtocol() + "://" + url.getAuthority();
                icon = fetch(origin + "/apple-touch-icon.png");
                if (icon == null || Math.min(icon.getWidth(), icon.getHeight()) < 128) {
                    Bitmap highResolution = fetch("https://www.google.com/s2/favicons?sz=256&domain_url=" + URLEncoder.encode(site, "UTF-8"));
                    if (highResolution != null && (icon == null || Math.min(highResolution.getWidth(), highResolution.getHeight()) > Math.min(icon.getWidth(), icon.getHeight()))) icon = highResolution;
                }
                if (icon == null) icon = fetch(origin + "/favicon.ico");
                if (icon != null) icon = trimTransparentBorder(icon);
            } catch (Exception ignored) {}
            if (icon != null) {
                CACHE.put(site, icon);
                Bitmap result = icon;
                post(() -> setImageBitmap(result));
            }
        });
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        // The full square logo fits inside the circle: side <= diameter / sqrt(2).
        int inset = (int) Math.ceil(Math.min(width, height) * (1 - Math.sqrt(.5)) / 2);
        setPadding(inset, inset, inset, inset);
        invalidateOutline();
    }

    private static Bitmap trimTransparentBorder(Bitmap image) {
        int left = image.getWidth(), top = image.getHeight(), right = -1, bottom = -1;
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            if ((image.getPixel(x, y) >>> 24) > 24) {
                left = Math.min(left, x); right = Math.max(right, x);
                top = Math.min(top, y); bottom = Math.max(bottom, y);
            }
        }
        if (right < left || bottom < top) return image;
        return Bitmap.createBitmap(image, left, top, right - left + 1, bottom - top + 1);
    }
    private static Bitmap fetch(String address) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(3500); connection.setReadTimeout(3500);
            try (java.io.InputStream stream = connection.getInputStream(); java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                byte[] block = new byte[4096]; int count;
                while ((count = stream.read(block)) >= 0) {
                    if (bytes.size() + count > 1024 * 1024) return null;
                    bytes.write(block, 0, count);
                }
                byte[] data = bytes.toByteArray();
                BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
                bounds.inJustDecodeBounds = false;
                bounds.inSampleSize = 1;
                while (Math.max(bounds.outWidth, bounds.outHeight) / bounds.inSampleSize > 256) bounds.inSampleSize *= 2;
                return BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            }
        } catch (Exception ignored) { return null; }
        finally { if (connection != null) connection.disconnect(); }
    }
}
