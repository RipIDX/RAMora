package com.ramora.browser;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public final class NewsServiceTest {
    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String[] body = {"<rss xmlns:atom='http://www.w3.org/2005/Atom'><channel><atom:link href='https://example.com/feed'/><item><title> Российская наука </title><link> https://example.com/news </link></item></channel></rss>"};
        server.createContext("/feed", exchange -> {
            byte[] bytes = body[0].getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/feed";
            NewsService.Source source = new NewsService.Source("Fixture", url, "https://example.com", true);
            NewsService.Feed rss = NewsService.fetchOne(source);
            require(rss.articles().size() == 1, "RSS: " + rss.status());
            require(rss.articles().get(0).title().equals("Российская наука"), "UTF-8 title and whitespace");
            require(rss.articles().get(0).url().equals("https://example.com/news"), "Trim RSS link");
            body[0] = "<feed xmlns='http://www.w3.org/2005/Atom'><entry><title>Sciences françaises</title><link href='https://example.fr/news'/></entry></feed>";
            require(NewsService.fetchOne(source).articles().size() == 1, "Atom namespace and href");
            body[0] = "<rss><channel><item><title>Unsafe link</title><link>javascript:alert(1)</link></item></channel></rss>";
            require(NewsService.fetchOne(source).articles().isEmpty(), "Reject non-HTTP article");
            body[0] = "not an RSS document";
            require(NewsService.fetchOne(source).status().startsWith("Ошибка"), "Report invalid feed");
            require(NewsService.sources("RU").stream().filter(NewsService.Source::local).count() == 3, "Russian sources present");
            require(NewsService.sources("FR").stream().anyMatch(s -> s.local() && s.name().equals("France 24")), "French sources present");
            require(NewsService.sources("FR").stream().filter(s -> !s.local()).count() == 2, "World sources preserved");
            System.out.println("PASS: RSS/Atom, encoding, whitespace, invalid links, invalid feed, RU/FR and world routing");
            if (args.length > 0 && args[0].equals("--live")) {
                for (String region : new String[]{"RU", "FR"}) {
                    int count = 0;
                    for (NewsService.Source real : NewsService.sources(region)) {
                        if (!real.local()) continue;
                        NewsService.Feed result = NewsService.fetchOne(real);
                        System.out.println(region + " · " + real.name() + ": " + result.status());
                        count += result.articles().size();
                    }
                    require(count > 0, "No live articles for " + region);
                }
            }
        } finally { server.stop(0); }
    }
    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
