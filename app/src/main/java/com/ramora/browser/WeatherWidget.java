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
    private final BrowserAppearance.Theme colors;
    private Runnable countryChanged = () -> {};
    private int generation;
    private boolean locating;
    private boolean manualCity;
    void onCountryChanged(Runnable action) { countryChanged = action; }
    private final Runnable timeout = () -> { stop(); setText(AppLanguage.text("Погода · местоположение недоступно. Нажмите повторить")); };
    WeatherWidget(Activity activity, BrowserAppearance.Theme colors) {
        super(activity); this.activity = activity; this.colors = colors;
        manager = activity.getSystemService(LocationManager.class);
        setText(AppLanguage.text("☀  Погода рядом · включить геолокацию")); setTextSize(14);
        int padding = Math.round(12 * getResources().getDisplayMetrics().density);
        setPadding(padding, padding, padding, padding);
        setOnClickListener(view -> {
            new RamoraDialog(activity, colors).setTitle(AppLanguage.text("Погода по геолокации"))
                    .setItems(new String[]{AppLanguage.text("Определить местоположение"), AppLanguage.text("Выбрать город вручную"), AppLanguage.text("Открыть настройки геолокации")}, (dialog, which) -> {
                        if (which == 1) { chooseCity(); return; }
                        if (which == 2) { activity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return; }
                        manualCity = false;
                        if (activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
                                || activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                            activity.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}, 88);
                        else refresh();
                    }).setNegativeButton(AppLanguage.text("Отмена"), null).show();
        });
    }
    void refresh() {
        manualCity = false;
        if (activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        setText(AppLanguage.text("Определяем погоду…")); stop(); int ticket = ++generation;
        try {
            Location best = null;
            for (String provider : manager.getProviders(true)) {
                Location known;
                try { known = manager.getLastKnownLocation(provider); } catch (SecurityException denied) { continue; }
                if (known != null && (best == null || known.getTime() > best.getTime())) best = known;
            }
            if (best != null && System.currentTimeMillis() - best.getTime() < 24 * 60 * 60 * 1000) { onLocationChanged(best); return; }
            locating = true; boolean requested = false;
            for (String provider : manager.getProviders(true)) {
                if (LocationManager.PASSIVE_PROVIDER.equals(provider)) continue;
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 30) manager.getCurrentLocation(provider, null, activity.getMainExecutor(), location -> {
                        if (locating && ticket == generation && location != null) onLocationChanged(location);
                    });
                    else manager.requestLocationUpdates(provider, 0, 0, this, Looper.getMainLooper());
                    requested = true;
                } catch (SecurityException | IllegalArgumentException denied) {}
            }
            if (!requested) { setText(AppLanguage.text("Погода · включите геолокацию или выберите город")); return; }
            postDelayed(timeout, 30000);
        } catch (SecurityException | IllegalArgumentException error) { setText(AppLanguage.text("Погода · нет доступа к геолокации")); }
    }
    private void stop() { locating = false; removeCallbacks(timeout); try { manager.removeUpdates(this); } catch (SecurityException ignored) {} }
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
                String description = code == 0 ? AppLanguage.text("Ясно") : code <= 3 ? AppLanguage.text("Облачно") : code <= 48 ? AppLanguage.text("Туман") : code <= 67 ? AppLanguage.text("Дождь") : code <= 77 ? AppLanguage.text("Снег") : code <= 82 ? AppLanguage.text("Ливень") : code <= 86 ? AppLanguage.text("Снегопад") : AppLanguage.text("Гроза");
                post(() -> setText((code <= 3 ? "☀  " : "☁  ") + (temperature > 0 ? "+" : "") + temperature + " °C · " + description + " · Open-Meteo"));
                if (!manualCity && Geocoder.isPresent()) {
                    try {
                        java.util.List<Address> addresses = new Geocoder(activity, java.util.Locale.getDefault()).getFromLocation(lat, lon, 1);
                        if (addresses != null && !addresses.isEmpty()) setCountry(addresses.get(0).getCountryCode());
                    } catch (Exception ignored) {}
                }
            } catch (Exception error) { post(() -> setText(AppLanguage.text("Погода недоступна · нажмите повторить"))); }
            finally { if (connection != null) connection.disconnect(); }
        }, "RAMora weather").start();
    }

    private void setCountry(String country) {
        if (country == null || !country.matches("(?i)[a-z]{2}")) return;
        String code = country.toUpperCase(java.util.Locale.ROOT);
        android.content.SharedPreferences prefs = activity.getSharedPreferences("browser", Context.MODE_PRIVATE);
        if (code.equals(prefs.getString("detectedCountry", ""))) return;
        prefs.edit().putString("detectedCountry", code).apply();
        post(countryChanged);
    }

    private void chooseCity() {
        android.widget.EditText city = new android.widget.EditText(activity); city.setHint(AppLanguage.text("Город, например Париж"));
        android.app.AlertDialog dialog = new RamoraDialog(activity, colors).setTitle(AppLanguage.text("Погода в городе")).setView(city)
                .setNegativeButton(AppLanguage.text("Отмена"), null).setPositiveButton(AppLanguage.text("Найти"), null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String query = city.getText().toString().trim();
            if (query.length() < 2) { city.setError(AppLanguage.text("Введите название города")); return; }
            dialog.dismiss(); setText(AppLanguage.text("Ищем город…"));
            new Thread(() -> {
                HttpURLConnection connection = null;
                try {
                    connection = (HttpURLConnection) new URL("https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(query, "UTF-8") + "&count=5&language=" + AppLanguage.current() + "&format=json").openConnection();
                    connection.setConnectTimeout(6000); connection.setReadTimeout(6000);
                    String data;
                    try (java.io.InputStream input = connection.getInputStream(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                        byte[] buffer = new byte[2048]; int count;
                        while ((count = input.read(buffer)) != -1) { if (out.size() + count > 65536) throw new java.io.IOException(); out.write(buffer, 0, count); }
                        data = out.toString("UTF-8");
                    }
                    org.json.JSONArray results = new JSONObject(data).optJSONArray("results");
                    if (results == null || results.length() == 0) { post(() -> setText(AppLanguage.text("Город не найден · попробуйте другое название"))); return; }
                    String[] names = new String[results.length()];
                    for (int i = 0; i < names.length; i++) { JSONObject item = results.getJSONObject(i); names[i] = item.optString("name") + ", " + item.optString("admin1") + ", " + item.optString("country"); }
                    post(() -> new RamoraDialog(activity, colors).setTitle(AppLanguage.text("Выберите город")).setItems(names, (choose, index) -> {
                        try {
                            JSONObject item = results.getJSONObject(index);
                            manualCity = true; stop(); setCountry(item.optString("country_code"));
                            Location location = new Location("manual"); location.setLatitude(item.getDouble("latitude")); location.setLongitude(item.getDouble("longitude"));
                            onLocationChanged(location);
                        } catch (Exception error) { setText(AppLanguage.text("Не удалось выбрать город")); }
                    }).show());
                } catch (Exception error) { post(() -> setText(AppLanguage.text("Поиск города недоступен · нажмите повторить"))); }
                finally { if (connection != null) connection.disconnect(); }
            }, "RAMora city").start();
        })); dialog.show();
    }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
}
