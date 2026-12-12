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
        MINESKIN,
        TEMPLATE
    }

    public static final SkinSource NONE = new SkinSource(Type.NONE, "");

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern MINESKIN = Pattern.compile("[A-Za-z0-9-]{8,64}");
    private static final String PREFIX = "name:";
    private static final String MINESKIN_PREFIX = "mineskin:";
    private static final String URL_PREFIX = "url:";

    public static SkinSource parse(String raw) {
        String value = raw == null ? "" : raw.trim();
        String lower = value.toLowerCase(Locale.ROOT);
        if (value.isEmpty() || lower.equals("none")) return NONE;
        if (lower.equals("viewer")) return new SkinSource(Type.VIEWER, "");
        if (lower.startsWith(MINESKIN_PREFIX)) {
            String id = value.substring(MINESKIN_PREFIX.length()).trim();
            return MINESKIN.matcher(id).matches() ? new SkinSource(Type.MINESKIN, id.toLowerCase(Locale.ROOT)) : null;
        }
        if (lower.startsWith(URL_PREFIX)) {
            value = value.substring(URL_PREFIX.length()).trim();
            lower = value.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null;
        }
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

    public boolean loadable() {
        return type == Type.NAME || type == Type.URL || type == Type.MINESKIN;
    }

    public boolean needsKey() {
        return type == Type.URL || type == Type.MINESKIN;
    }

    public String key() {
        return switch (type) {
            case NAME -> "name:" + value.toLowerCase(Locale.ROOT);
            case MINESKIN -> MINESKIN_PREFIX + value;
            default -> "url:" + value;
        };
    }
}
