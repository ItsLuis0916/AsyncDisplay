package dev.luis.asyncDisplay.interact;

import java.util.Locale;

public enum ClickButton {

    LEFT,
    RIGHT,
    ANY;

    public static ClickButton parse(String raw, ClickButton fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String value = raw.trim().toUpperCase(Locale.ROOT);
        for (ClickButton button : values()) {
            if (button.name().equals(value)) return button;
        }
        return fallback;
    }

    public boolean matches(boolean leftClick) {
        return this == ANY || (leftClick ? this == LEFT : this == RIGHT);
    }
}
