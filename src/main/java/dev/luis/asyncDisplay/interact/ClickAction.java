package dev.luis.asyncDisplay.interact;

import java.util.Locale;

public enum ClickAction {

    PAGE_NEXT,
    PAGE_PREV,
    PAGE,
    COMMAND,
    CONSOLE,
    MESSAGE,
    SOUND,
    DIALOG,
    SERVER,
    TELEPORT,
    GIVE;

    public static ClickAction parse(String raw) {
        if (raw == null) return null;
        String value = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        for (ClickAction action : values()) {
            if (action.name().equals(value)) return action;
        }
        return null;
    }
}
