package com.ramora.browser;

final class TransferFiles {
    static boolean validId(String value) { return value != null && value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"); }
    static String safeName(String value) {
        String name = value == null ? "" : value.replaceAll("[\\p{Cntrl}\\p{Cf}/\\\\:*?\"<>|]", "_").trim();
        while (name.startsWith(".")) name = name.substring(1);
        if (name.trim().isEmpty()) name = "download";
        return name.substring(0, Math.min(120, name.length()));
    }
    static String mime(String value) {
        String type = value == null ? "" : value.split(";", 2)[0].trim().toLowerCase(java.util.Locale.ROOT);
        return type.matches("[a-z0-9!#$&^_.+-]+/[a-z0-9!#$&^_.+-]+") ? type : "application/octet-stream";
    }
}
