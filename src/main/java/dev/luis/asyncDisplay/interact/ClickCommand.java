package dev.luis.asyncDisplay.interact;

public record ClickCommand(ClickAction action, String value) {

    public static ClickCommand parse(String raw) {
        if (raw == null || raw.isBlank()) return null;

        String trimmed = raw.trim();
        int colon = trimmed.indexOf(':');

        ClickAction action = ClickAction.parse(colon < 0 ? trimmed : trimmed.substring(0, colon));
        if (action == null) return new ClickCommand(ClickAction.COMMAND, trimmed);

        return new ClickCommand(action, colon < 0 ? "" : trimmed.substring(colon + 1).trim());
    }
}
