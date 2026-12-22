package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.life.GlowColors;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record ColorChoice(String choice, String own) {

    public static final String CUSTOM = "custom";
    private static final Pattern WORD = Pattern.compile("none|off|default|transparent|#[0-9a-f]{8}|<.*>");

    public static boolean usable(String value) {
        String word = value.trim().toLowerCase(Locale.ROOT);
        return word.isEmpty() || WORD.matcher(word).matches() || GlowColors.valid(word) || GlowColors.bar(word);
    }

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
