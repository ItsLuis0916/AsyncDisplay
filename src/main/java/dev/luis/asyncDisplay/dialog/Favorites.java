package dev.luis.asyncDisplay.dialog;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

public final class Favorites {

    private static final NamespacedKey KEY = new NamespacedKey("asyncdisplay", "favorites");

    private Favorites() {
    }

    public static Set<String> of(Player player) {
        return parse(player.getPersistentDataContainer().get(KEY, PersistentDataType.STRING));
    }

    public static boolean toggle(Player player, String name) {
        Set<String> names = of(player);
        boolean added = names.add(name);
        if (!added) names.remove(name);
        if (names.isEmpty()) player.getPersistentDataContainer().remove(KEY);
        else player.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, String.join(",", names));
        return added;
    }

    public static Set<String> parse(String raw) {
        Set<String> names = new TreeSet<>();
        if (raw == null || raw.isBlank()) return names;
        Arrays.stream(raw.split(",")).map(String::trim).filter(name -> !name.isEmpty()).forEach(names::add);
        return names;
    }
}
