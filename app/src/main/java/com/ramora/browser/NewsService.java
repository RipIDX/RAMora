package com.ramora.browser;

import android.content.Context;
import android.telephony.TelephonyManager;
import org.xmlpull.v1.XmlPullParserFactory;
import org.xmlpull.v1.XmlPullParser;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class NewsService {
    record Source(String name, String url, String home, boolean local) {}
    record Article(String source, String title, String url, boolean local) {}
    record Feed(List<Article> articles, String status) {}
    private static final ExecutorService WORK = Executors.newFixedThreadPool(4);
    static String country(Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences("browser", Context.MODE_PRIVATE);
        String chosen = prefs.getString("newsCountry", "");
        if (chosen.matches("[A-Z]{2}")) return chosen;
        String detected = prefs.getString("detectedCountry", "");
        if (detected.matches("[A-Z]{2}")) return detected;
        try {
            TelephonyManager phone = context.getSystemService(TelephonyManager.class);
            String network = phone.getNetworkCountryIso();
            if (network != null && network.length() == 2) return network.toUpperCase(Locale.ROOT);
            String sim = phone.getSimCountryIso();
            if (sim != null && sim.length() == 2) return sim.toUpperCase(Locale.ROOT);
        } catch (RuntimeException ignored) {}
        String region = android.content.res.Resources.getSystem().getConfiguration().getLocales().get(0).getCountry();
        return region.length() == 2 ? region : "US";
    }
    static String label(String country) { return AppLanguage.text("Местные СМИ · ") + new Locale("", country).getDisplayCountry(); }
    static List<Source> sources(String country) {
        List<Source> list = new ArrayList<>();
        switch (country) {
            case "RU" -> {
                list.add(new Source(AppLanguage.text("Лента.ру · Наука и техника"), "https://lenta.ru/rss/news/science/", "https://lenta.ru/rubrics/science/", true));
                list.add(new Source("iXBT", "https://www.ixbt.com/export/news.rss", "https://www.ixbt.com/news/", true));
                list.add(new Source("Naked Science", "https://naked-science.ru/feed", "https://naked-science.ru/", true));
            }
            case "FR" -> {
                list.add(new Source("France 24", "https://www.france24.com/fr/rss", "https://www.france24.com/fr/", true));
                list.add(new Source("Le Monde", "https://www.lemonde.fr/rss/une.xml", "https://www.lemonde.fr/", true));
            }
            case "GB" -> list.add(new Source("BBC", "https://feeds.bbci.co.uk/news/rss.xml", "https://www.bbc.com/news", true));
            case "DE" -> list.add(new Source("Tagesschau", "https://www.tagesschau.de/xml/rss2/", "https://www.tagesschau.de/", true));
            default -> {
                String language = switch (country) { case "ES", "MX", "AR" -> "es"; case "IT" -> "it"; case "BR", "PT" -> "pt-419"; case "JP" -> "ja"; case "TR" -> "tr"; case "UA" -> "uk"; default -> "en"; };
                String home = "https://news.google.com/?hl=" + language + "&gl=" + country + "&ceid=" + country + ":" + language;
                list.add(new Source(AppLanguage.text("Google Новости · ") + new Locale("", country).getDisplayCountry(), home.replace("/?", "/rss?"), home, true));
            }
        }
        list.add(new Source("NASA", "https://www.nasa.gov/feed/", "https://www.nasa.gov/news/", false));
        list.add(new Source("BBC Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml", "https://www.bbc.com/news/science_and_environment", false));
        return list;
    }
    static Map<Source, Feed> fetch(String country) {
        Map<Source, Future<Feed>> requests = new LinkedHashMap<>();
        for (Source source : sources(country)) requests.put(source, WORK.submit(() -> fetchOne(source)));
        Map<Source, Feed> result = new LinkedHashMap<>();
        for (Map.Entry<Source, Future<Feed>> entry : requests.entrySet()) {
            try { result.put(entry.getKey(), entry.getValue().get(15, TimeUnit.SECONDS)); }
            catch (Exception error) { entry.getValue().cancel(true); result.put(entry.getKey(), new Feed(Collections.emptyList(), AppLanguage.text("Ошибка: ") + error.getClass().getSimpleName())); }
        }
        return result;
    }
    static Feed fetchOne(Source source) {
        HttpURLConnection connection = null;
        List<Article> articles = new ArrayList<>();
        try {
            connection = (HttpURLConnection) new URL(source.url()).openConnection();
            connection.setConnectTimeout(4500); connection.setReadTimeout(4500);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 RAMora/1.0 RSS Reader");
            int status = connection.getResponseCode();
            if (status != 200) return new Feed(articles, "HTTP " + status);
            byte[] xml;
            try (InputStream input = connection.getInputStream(); ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[8192]; int count;
                while ((count = input.read(chunk)) != -1) {
                    if (buffer.size() + count > 2 * 1024 * 1024) break;
                    buffer.write(chunk, 0, count);
                }
                xml = buffer.toByteArray();
            }
            XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(new ByteArrayInputStream(xml), null);
            String title = "", link = ""; boolean item = false, validRoot = false;
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT && articles.size() < 4) {
                String tag = parser.getName();
                if (event == XmlPullParser.START_TAG) {
                    if (parser.getDepth() == 1) {
                        validRoot = "rss".equals(tag) || "feed".equals(tag) || "RDF".equals(tag);
                        if (!validRoot) throw new IOException("Not an RSS or Atom document");
                    }
                    if ("item".equals(tag) || "entry".equals(tag)) { item = true; title = ""; link = ""; }
                    else if (item && "title".equals(tag) && title.isEmpty()) title = parser.nextText().trim();
                    else if (item && "link".equals(tag)) {
                        String href = parser.getAttributeValue(null, "href");
                        if (href != null) { if (link.isEmpty()) link = href.trim(); }
                        else link = parser.nextText().trim();
                    }
                } else if (event == XmlPullParser.END_TAG && ("item".equals(tag) || "entry".equals(tag))) {
                    if (!title.isEmpty() && BrowserEngine.isWebUrl(link)) articles.add(new Article(source.name(), title, link, source.local()));
                    item = false;
                }
            }
            if (!validRoot) throw new IOException("Missing RSS root");
            return new Feed(articles, articles.isEmpty() ? AppLanguage.text("Нет статей в RSS") : "OK · " + articles.size() + AppLanguage.text(" статьи"));
        } catch (Exception error) { return new Feed(articles, AppLanguage.text("Ошибка: ") + error.getClass().getSimpleName()); }
        finally { if (connection != null) connection.disconnect(); }
    }
}
