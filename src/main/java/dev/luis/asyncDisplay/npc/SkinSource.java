package dev.luis.asyncDisplay.npc;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

public record SkinSource(Type type, String value) {

    public enum Type {
        NONE,
        VIEWER,
        NAME,
        URL,
        TEMPLATE
    }

    public static final SkinSource NONE = new SkinSource(Type.NONE, "");

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final String PREFIX = "name:";

    public static SkinSource parse(String raw) {
        String value = raw == null ? "" : raw.trim();
        String lower = value.toLowerCase(Locale.ROOT);
        if (value.isEmpty() || lower.equals("none")) return NONE;
        if (lower.equals("viewer")) return new SkinSource(Type.VIEWER, "");
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            try {
                return URI.create(value).getHost() == null ? null : new SkinSource(Type.URL, value);
            } catch (IllegalArgumentException exception) {
                return null;
            }
        }
        if (value.indexOf('%') >= 0) return new SkinSource(Type.TEMPLATE, value);
        if (lower.startsWith(PREFIX)) value = value.substring(PREFIX.length());
        return NAME.matcher(value).matches() ? new SkinSource(Type.NAME, value) : null;
    }

    public String key() {
        return type == Type.NAME ? "name:" + value.toLowerCase(Locale.ROOT) : "url:" + value;
    }
}
