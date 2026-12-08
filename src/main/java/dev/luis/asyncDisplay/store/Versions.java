package dev.luis.asyncDisplay.store;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class Versions {

    public record Version(long at, String content, List<String> changed) {
    }

    private static final int DEPTH = 2;

    private Versions() {
    }

    public static List<Version> of(List<UndoStack.Entry> history, String name, String current, int max) {
        List<UndoStack.Entry> flat = new ArrayList<>();
        for (UndoStack.Entry entry : history) {
            if (entry.group().isEmpty()) flat.add(entry);
            else flat.addAll(entry.group());
        }
        List<Version> versions = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (current != null) seen.add(current);
        for (int i = flat.size() - 1; i >= 0 && versions.size() < max; i--) {
            UndoStack.Entry entry = flat.get(i);
            if (!name.equals(entry.name()) || entry.before() == null || !seen.add(entry.before())) continue;
            versions.add(new Version(entry.at(), entry.before(), changed(entry.before(), entry.after())));
        }
        return versions;
    }

    public static List<String> parts(List<String> changed) {
        Set<String> parts = new LinkedHashSet<>();
        for (String key : changed) parts.add(key.split("\\.", 2)[0]);
        return List.copyOf(parts);
    }

    public static String patch(String current, String expected, String target) {
        if (current == null || expected == null || target == null) return null;
        Map<String, Object> now = leaves(current);
        Map<String, Object> from = leaves(expected);
        Map<String, Object> to = leaves(target);
        Set<String> keys = new LinkedHashSet<>(from.keySet());
        keys.addAll(to.keySet());
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(current);
        } catch (InvalidConfigurationException exception) {
            return null;
        }
        for (String key : keys) {
            if (Objects.equals(from.get(key), to.get(key)) || Objects.equals(now.get(key), to.get(key))) continue;
            if (!Objects.equals(now.get(key), from.get(key))) return null;
            config.set(key, to.get(key));
        }
        prune(config);
        return config.saveToString();
    }

    private static void prune(org.bukkit.configuration.ConfigurationSection section) {
        for (String key : section.getKeys(false)) {
            if (!(section.get(key) instanceof org.bukkit.configuration.ConfigurationSection child)) continue;
            prune(child);
            if (child.getKeys(false).isEmpty()) section.set(key, null);
        }
    }

    public static List<String> changed(String before, String after) {
        Map<String, Object> old = leaves(before);
        Map<String, Object> now = leaves(after);
        Set<String> keys = new LinkedHashSet<>();
        Set<String> all = new LinkedHashSet<>(old.keySet());
        all.addAll(now.keySet());
        for (String key : all) {
            if (Objects.equals(old.get(key), now.get(key))) continue;
            String[] parts = key.split("\\.");
            StringBuilder shown = new StringBuilder(parts[0]);
            for (int i = 1; i < Math.min(DEPTH, parts.length); i++) shown.append('.').append(parts[i]);
            keys.add(shown.toString());
        }
        return List.copyOf(keys);
    }

    private static Map<String, Object> leaves(String yaml) {
        YamlConfiguration config = new YamlConfiguration();
        if (yaml != null) {
            try {
                config.loadFromString(yaml);
            } catch (InvalidConfigurationException exception) {
                return Map.of();
            }
        }
        Map<String, Object> values = config.getValues(true);
        values.entrySet().removeIf(entry -> entry.getValue() instanceof org.bukkit.configuration.ConfigurationSection);
        return values;
    }
}
