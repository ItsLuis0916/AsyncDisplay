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

    SPIN_IN,

    STRETCH,

    UNFOLD,

    TILT,

    TWIST,

    POP,

    FLAP,

    CALENDAR,

    LIFT,

    SQUISH,

    WHIRL,

    WOBBLE,

    DIAGONAL,

    SCATTER,

    SHUFFLE,

    CASCADE,

    SPREAD,

    DOMINO,

    TICKER,

    RISE,

    CONVEYOR,

    POPCORN,

    FAN;

    public boolean folds() {
        return this != NONE && this != SLIDE;
    }

    public boolean turns() {
        return this == CUBE || this == SWING || this == DROP || this == SPIN_IN || this == TILT || this == TWIST
                || this == FLAP || this == CALENDAR || this == WHIRL || this == DIAGONAL
                || this == SCATTER || this == CASCADE || this == DOMINO || this == TICKER || this == FAN;
    }

    public boolean wide() {
        return this == CUBE || this == SWING || this == PUSH;
    }

    public boolean staggers() {
        return this == SLIDE || this == BLINDS || this == SCATTER || this == SHUFFLE || this == CASCADE
                || this == DOMINO || this == TICKER || this == RISE || this == CONVEYOR || this == POPCORN || this == FAN;
    }

    public boolean ownPivot() {
        return this == BLINDS || this == DOMINO || this == TICKER || this == POPCORN;
    }

    public boolean fromTop() {
        return this == UNFOLD || this == CALENDAR;
    }

    public boolean fromBottom() {
        return this == TILT;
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
