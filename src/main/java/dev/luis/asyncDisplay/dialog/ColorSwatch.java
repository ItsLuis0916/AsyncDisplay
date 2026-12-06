package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.life.GlowColors;
import net.kyori.adventure.text.format.TextColor;

import java.util.regex.Pattern;

public final class ColorSwatch {

    private static final Pattern ARGB = Pattern.compile("#[0-9a-fA-F]{8}");
    private static final int ALPHA_DIGITS = 2;

    private ColorSwatch() {
    }

    public static String of(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (ARGB.matcher(trimmed).matches()) trimmed = "#" + trimmed.substring(1 + ALPHA_DIGITS);
        TextColor color = GlowColors.exact(trimmed);
        return color == null ? null : color.asHexString();
    }
}
