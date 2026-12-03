package dev.luis.asyncDisplay.util;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class Placeholders {

    private static final String PLAYER = "%player%";
    private static volatile boolean available;

    private Placeholders() {
    }

    public static void detect() {
        available = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    public static boolean has(String raw) {
        if (raw == null) return false;
        if (raw.contains(PLAYER)) return true;
        if (!available) return false;
        int first = raw.indexOf('%');
        return first >= 0 && raw.indexOf('%', first + 1) > first;
    }

    public static String apply(Player viewer, String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String value = raw.replace(PLAYER, viewer.getName());
        return available ? PlaceholderAPI.setPlaceholders(viewer, value) : value;
    }
}
