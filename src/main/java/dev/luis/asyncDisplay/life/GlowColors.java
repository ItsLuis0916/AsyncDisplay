package dev.luis.asyncDisplay.life;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.Locale;
import java.util.regex.Pattern;

public final class GlowColors {

    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

    private GlowColors() {
    }

    public static TextColor exact(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        NamedTextColor named = NamedTextColor.NAMES.value(trimmed.toLowerCase(Locale.ROOT));
        if (named != null) return named;
        return HEX.matcher(trimmed).matches() ? TextColor.fromHexString(trimmed) : null;
    }

    public static NamedTextColor nearest(String value) {
        TextColor color = exact(value);
        return color == null ? null : NamedTextColor.nearestTo(color);
    }

    public static boolean bar(String value) {
        return value != null && BossBar.Color.NAMES.value(value.trim().toLowerCase(Locale.ROOT)) != null;
    }

    public static boolean valid(String value) {
        return exact(value) != null;
    }
}
