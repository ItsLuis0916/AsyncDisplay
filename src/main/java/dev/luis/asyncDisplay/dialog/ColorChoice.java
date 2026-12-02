package dev.luis.asyncDisplay.dialog;

import java.util.List;

public record ColorChoice(String choice, String own) {

    public static final String CUSTOM = "custom";

    public static ColorChoice of(String current, List<String> presets) {
        for (String preset : presets) {
            if (!preset.equals(CUSTOM) && preset.equalsIgnoreCase(current.trim())) return new ColorChoice(preset, "");
        }
        return new ColorChoice(CUSTOM, current);
    }

    public String changed(String picked, String typed) {
        String value = typed == null ? "" : typed.trim();
        if (!value.isEmpty() && !value.equals(own.trim())) return value;
        if (picked == null || picked.equals(choice)) return null;
        if (!picked.equals(CUSTOM)) return picked;
        return value.isEmpty() ? null : value;
    }
}
