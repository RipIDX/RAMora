package com.ramora.browser;

import java.util.Locale;

final class SimLanguagePolicy {
    static String resolve(String choice, String simCountry) {
        if ("ru".equals(choice) || "en".equals(choice)) return choice;
        if (simCountry == null || simCountry.trim().isEmpty()) return "ru";
        return switch (simCountry.toUpperCase(Locale.ROOT)) {
            case "RU", "BY", "KZ", "KG" -> "ru";
            default -> "en";
        };
    }
}
