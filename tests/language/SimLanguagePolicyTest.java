package com.ramora.browser;

public final class SimLanguagePolicyTest {
    public static void main(String[] args) {
        expect("ru", "auto", "RU");
        expect("ru", "auto", "by");
        expect("ru", "auto", "KZ");
        expect("ru", "auto", "KG");
        expect("en", "auto", "US");
        expect("en", "auto", "FR");
        expect("en", "auto", "GB");
        expect("ru", "auto", "");
        expect("ru", "auto", null);
        expect("en", "en", "RU");
        expect("en", "en", "");
        expect("ru", "ru", "US");
        expect("ru", "ru", "FR");
        expect("ru", "ru", null);
        System.out.println("PASS: 14 SIM-only resolution, fallback and manual override cases");
    }
    private static void expect(String expected, String choice, String country) {
        String actual = SimLanguagePolicy.resolve(choice, country);
        if (!actual.equals(expected)) throw new AssertionError(choice + "/" + country + ": " + actual);
    }
}
