package dev.luis.asyncDisplay.animation;

import java.util.Locale;

public enum TransitionType {

    NONE,

    SLIDE,

    FLIP,

    ZOOM,

    ROLL,

    BLINDS,

    CUBE,

    SWING,

    DROP,

    PUSH,

    BOUNCE_IN,

    SPIN_IN;

    public boolean folds() {
        return this != NONE && this != SLIDE;
    }

    public boolean turns() {
        return this == CUBE || this == SWING || this == DROP || this == SPIN_IN;
    }

    public boolean wide() {
        return this == CUBE || this == SWING || this == PUSH;
    }

    public boolean staggers() {
        return this == SLIDE || this == BLINDS;
    }

    public static TransitionType parse(String raw, TransitionType fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (TransitionType type : values()) {
            if (type.name().equals(normalized)) return type;
        }
        return fallback;
    }
}
