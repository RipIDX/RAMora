package com.ramora.browser;

import android.content.Context;
import android.content.res.Configuration;
import android.telephony.TelephonyManager;
import java.util.Locale;
import org.json.JSONObject;

final class AppLanguage {
    private static volatile String language = "ru";
    private static volatile JSONObject english = new JSONObject();
    private static volatile java.util.Map<String, String> originals = java.util.Collections.emptyMap();
    static String resolve(Context context) {
        String choice = context.getSharedPreferences("browser", Context.MODE_PRIVATE).getString("language", "auto");
        String sim = "";
        if ("auto".equals(choice)) {
            try {
                TelephonyManager phone = context.getSystemService(TelephonyManager.class);
                if (phone != null) sim = phone.getSimCountryIso();
            } catch (RuntimeException ignored) {}
        }
        return SimLanguagePolicy.resolve(choice, sim);
    }
    static Context wrap(Context base) {
        String selected = resolve(base);
        try (java.io.InputStream input = base.getAssets().open("languages/en.json"); java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            english = new JSONObject(output.toString("UTF-8"));
            java.util.Map<String, String> reverse = new java.util.HashMap<>();
            java.util.Iterator<String> keys = english.keys();
            while (keys.hasNext()) { String key = keys.next(); reverse.putIfAbsent(english.optString(key), key); }
            originals = java.util.Collections.unmodifiableMap(reverse);
        } catch (Exception ignored) { english = new JSONObject(); }
        language = selected;
        Locale locale = new Locale(selected);
        Locale.setDefault(locale);
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        configuration.setLocale(locale);
        return base.createConfigurationContext(configuration);
    }
    static String current() { return language; }
    static String source(String value) { return originals.getOrDefault(value, value); }
    static String text(String source) {
        if (source == null) return null;
        String original = source(source);
        if (!"en".equals(language)) return original;
        return english.optString(original, source);
    }
}
