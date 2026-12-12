package com.ramora.browser;

import android.content.SharedPreferences;
import android.net.Uri;

final class BrowserSearch {
    record Engine(String name, String template) {}
    static final Engine[] ENGINES = {
        new Engine("Google", "https://www.google.com/search?q={query}"),
        new Engine(AppLanguage.text("Яндекс"), "https://yandex.ru/search/?text={query}"),
        new Engine("Bing", "https://www.bing.com/search?q={query}"),
        new Engine("DuckDuckGo", "https://duckduckgo.com/?q={query}"),
        new Engine("Brave Search", "https://search.brave.com/search?q={query}"),
        new Engine("Ecosia", "https://www.ecosia.org/search?q={query}"),
        new Engine("Yahoo", "https://search.yahoo.com/search?p={query}")
    };
    static Engine selected(SharedPreferences preferences) {
        String custom = preferences.getString("searchCustomTemplate", "");
        if (valid(custom)) return new Engine(preferences.getString("searchCustomName", AppLanguage.text("Свой поиск")), custom);
        int index = preferences.getInt("searchEngine", 3);
        return ENGINES[Math.max(0, Math.min(index, ENGINES.length - 1))];
    }
    static String url(SharedPreferences preferences, String query) {
        return selected(preferences).template().replace("{query}", Uri.encode(query));
    }
    static boolean valid(String template) {
        if (template == null || !template.contains("{query}")) return false;
        Uri uri = Uri.parse(template.replace("{query}", "test"));
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isEmpty()
                && uri.getUserInfo() == null && !template.matches(".*[\\s\\r\\n].*");
    }
}
