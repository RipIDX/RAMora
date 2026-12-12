package com.ramora.browser;

import android.app.Activity;
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.Bundle;
import android.os.Looper;
import android.widget.TextView;
import java.net.*;
import org.json.JSONObject;

final class WeatherWidget extends TextView implements LocationListener {
    private final Activity activity;
    private final LocationManager manager;
    private final Runnable timeout = () -> { stop(); setText("Погода · местоположение недоступно. Нажмите повторить"); };
    WeatherWidget(Activity activity, BrowserAppearance.Theme colors) {
        super(activity); this.activity = activity;
        manager = activity.getSystemService(LocationManager.class);
        setText("☀  Погода рядом · включить геолокацию"); setTextSize(14);
        int padding = Math.round(12 * getResources().getDisplayMetrics().density);
        setPadding(padding, padding, padding, padding);
        setOnClickListener(view -> {
            new RamoraDialog(activity, colors).setTitle("Погода по геолокации")
                    .setMessage("Для прогноза приблизительные координаты будут переданы Open-Meteo. Местоположение не сохраняется в RAMora.")
                    .setNegativeButton("Отмена", null).setPositiveButton("Продолжить", (dialog, which) -> {
                        if (activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                            activity.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 88);
                        else refresh();
                    }).show();
        });
    }
    void refresh() {
        if (activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        setText("Определяем погоду…"); stop();
        try {
            Location best = null;
            for (String provider : manager.getProviders(true)) {
                Location known = manager.getLastKnownLocation(provider);
                if (known != null && (best == null || known.getTime() > best.getTime())) best = known;
            }
            if (best != null && System.currentTimeMillis() - best.getTime() < 30 * 60 * 1000) { onLocationChanged(best); return; }
            if (!manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) { setText("Погода · включите определение местоположения"); return; }
            manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0, 0, this, Looper.getMainLooper());
            postDelayed(timeout, 20000);
        } catch (SecurityException | IllegalArgumentException error) { setText("Погода · нет доступа к геолокации"); }
    }
    private void stop() { removeCallbacks(timeout); try { manager.removeUpdates(this); } catch (SecurityException ignored) {} }
    @Override public void onLocationChanged(Location location) {
        stop();
        double lat = Math.round(location.getLatitude() * 100) / 100.0;
        double lon = Math.round(location.getLongitude() * 100) / 100.0;
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon + "&current=temperature_2m,weather_code&timezone=auto").openConnection();
                connection.setConnectTimeout(6000); connection.setReadTimeout(6000);
                String json;
                try (java.io.InputStream input = connection.getInputStream(); java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                    byte[] buffer = new byte[2048]; int count;
                    while ((count = input.read(buffer)) != -1) { if (bytes.size() + count > 65536) throw new java.io.IOException(); bytes.write(buffer, 0, count); }
                    json = bytes.toString("UTF-8");
                }
                JSONObject current = new JSONObject(json).getJSONObject("current");
                int temperature = (int) Math.round(current.getDouble("temperature_2m"));
                int code = current.getInt("weather_code");
                String description = code == 0 ? "Ясно" : code <= 3 ? "Облачно" : code <= 48 ? "Туман" : code <= 67 ? "Дождь" : code <= 77 ? "Снег" : code <= 82 ? "Ливень" : code <= 86 ? "Снегопад" : "Гроза";
                post(() -> setText((code <= 3 ? "☀  " : "☁  ") + (temperature > 0 ? "+" : "") + temperature + " °C · " + description + " · Open-Meteo"));
            } catch (Exception error) { post(() -> setText("Погода недоступна · нажмите повторить")); }
            finally { if (connection != null) connection.disconnect(); }
        }, "RAMora weather").start();
    }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
}
