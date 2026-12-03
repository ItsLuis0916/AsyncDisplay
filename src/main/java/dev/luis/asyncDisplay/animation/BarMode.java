package dev.luis.asyncDisplay.animation;

import java.util.Locale;

public enum BarMode {

    NONE,
    BAR,
    DOTS;

    public static BarMode parse(String raw, BarMode fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (BarMode mode : values()) {
            if (mode.name().equals(normalized)) return mode;
        }
        return fallback;
    }
}
