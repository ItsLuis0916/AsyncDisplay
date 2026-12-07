package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.object.Groups;

public record GroupChoice(String choice) {

    public static final String NONE = "*none";
    public static final String MIXED = "*mixed";

    public static GroupChoice of(String current) {
        return new GroupChoice(current == null || current.isEmpty() ? NONE : current);
    }

    public String changed(String picked, String typed) {
        String now = choice.equals(NONE) ? "" : choice;
        String fresh = Groups.clean(typed);
        if (!fresh.isEmpty()) return fresh.equals(now) ? null : fresh;
        if (picked == null || picked.equals(choice)) return null;
        return picked.equals(NONE) ? "" : Groups.clean(picked);
    }
}
