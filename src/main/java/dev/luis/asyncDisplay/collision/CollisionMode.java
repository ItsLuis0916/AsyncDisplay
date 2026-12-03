package dev.luis.asyncDisplay.collision;

import java.util.Locale;

public enum CollisionMode {
    OFF,
    BOX,
    PARTS;

    public static CollisionMode parse(Object raw, CollisionMode fallback) {
        if (Boolean.FALSE.equals(raw)) return OFF;
        if (raw == null) return fallback;
        try {
            return valueOf(raw.toString().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
