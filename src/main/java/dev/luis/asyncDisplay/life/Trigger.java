package dev.luis.asyncDisplay.life;

public enum Trigger {
    LOOK,
    LOOK_AWAY,
    NEAR,
    LEAVE,
    LEFT_CLICK,
    RIGHT_CLICK,
    CLICK,
    IDLE;

    private static final String ANY_CLICK = "ANY_CLICK";

    boolean holds() {
        return this == LOOK || this == NEAR || this == IDLE;
    }

    public boolean click() {
        return this == LEFT_CLICK || this == RIGHT_CLICK || this == CLICK;
    }

    public boolean clicks(boolean left) {
        return this == CLICK || this == (left ? LEFT_CLICK : RIGHT_CLICK);
    }

    public static Trigger parse(Object raw) {
        if (raw == null) return null;
        String name = raw.toString().trim().toUpperCase(java.util.Locale.ROOT).replace('-', '_');
        if (name.equals(ANY_CLICK)) return CLICK;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
