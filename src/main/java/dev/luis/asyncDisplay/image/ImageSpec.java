package dev.luis.asyncDisplay.image;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

public record ImageSpec(Source source, String file, String url, String qr, int width, int height, boolean dither) {

    public static final String KEY = "image";

    public enum Source {
        NONE,
        FILE,
        URL,
        QR
    }

    public static ImageSpec read(ConfigurationSection root) {
        ConfigurationSection image = root.getConfigurationSection(KEY);
        if (image == null) return new ImageSpec(Source.NONE, "", "", "", 1, 1, true);
        String file = image.getString("file", "").trim();
        String url = image.getString("url", "").trim();
        String qr = image.getString("qr", "");
        Source source = source(image.getString("source", ""), file, url, qr);
        return new ImageSpec(source, file, url, qr, Math.max(1, image.getInt("width", 1)),
                Math.max(1, image.getInt("height", 1)), image.getBoolean("dither", true));
    }

    public static Source chosen(ConfigurationSection root) {
        ConfigurationSection image = root.getConfigurationSection(KEY);
        String raw = image == null ? "" : image.getString("source", "").trim().toUpperCase(Locale.ROOT);
        for (Source source : new Source[]{Source.FILE, Source.URL, Source.QR}) {
            if (source.name().equals(raw)) return source;
        }
        Source derived = read(root).source();
        return derived == Source.NONE ? Source.QR : derived;
    }

    static Source source(String raw, String file, String url, String qr) {
        Source chosen;
        try {
            chosen = Source.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            chosen = !qr.isBlank() ? Source.QR : !url.isEmpty() ? Source.URL : Source.FILE;
        }
        String value = switch (chosen) {
            case FILE -> file;
            case URL -> url;
            case QR -> qr.isBlank() ? "" : qr;
            case NONE -> "";
        };
        return value.isEmpty() ? Source.NONE : chosen;
    }

    public ImageSpec limit(int blocks) {
        return new ImageSpec(source, file, url, qr, Math.min(width, blocks), Math.min(height, blocks), dither);
    }

    public String key() {
        String from = switch (source) {
            case QR -> "qr:" + qr;
            case URL -> "url:" + url;
            case FILE -> "file:" + file;
            case NONE -> "none";
        };
        return from + "|" + width + "x" + height + (dither && source != Source.QR ? "|d" : "");
    }
}
