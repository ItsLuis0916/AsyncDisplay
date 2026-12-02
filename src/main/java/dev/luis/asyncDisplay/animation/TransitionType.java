package dev.luis.asyncDisplay.animation;

import java.util.Locale;

public enum TransitionType {

    NONE,

    SLIDE;

    public static TransitionType parse(String raw, TransitionType fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (TransitionType type : values()) {
            if (type.name().equals(normalized)) return type;
        }
        return fallback;
    }
}
