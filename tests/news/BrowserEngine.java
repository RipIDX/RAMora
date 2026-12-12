package com.ramora.browser;

// Host-side URL validation double; Android's Uri class is not executable on the JVM.
final class BrowserEngine {
    static boolean isWebUrl(String value) {
        try {
            java.net.URI uri = java.net.URI.create(value);
            return ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) && uri.getHost() != null;
        } catch (RuntimeException error) { return false; }
    }
}
