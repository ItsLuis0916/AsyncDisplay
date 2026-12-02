package dev.luis.asyncDisplay.animation;

import java.util.Locale;

public enum BarGrow {

    RIGHT(-1.0F),

    LEFT(1.0F),

    BOTH(0.0F);

    private final float shiftSign;

    BarGrow(float shiftSign) {
        this.shiftSign = shiftSign;
    }

    public float shift(float fraction, double halfWidth) {
        return shiftSign * (1.0F - fraction) * (float) halfWidth;
    }

    public static BarGrow parse(String raw, BarGrow fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (BarGrow grow : values()) {
            if (grow.name().equals(normalized)) return grow;
        }
        return fallback;
    }
}
