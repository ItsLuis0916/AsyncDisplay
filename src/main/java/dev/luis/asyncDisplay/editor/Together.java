package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.YamlPaths;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Together {

    public record Common(Object value, boolean mixed) {
    }

    private static final String ANY = ".*.";

    private Together() {
    }

    public static boolean fits(Map<?, ?> spec, List<DisplayObject> objects) {
        if (objects.isEmpty()) return false;
        for (DisplayObject object : objects) {
            if (spec.get("types") instanceof List<?> types && !types.contains(object.type().name())) return false;
            if (String.valueOf(spec.get("key")).contains(ANY)
                    && indexes(object.config(), String.valueOf(spec.get("key"))).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public static Common common(List<? extends ConfigurationSection> configs, String key, Object fallback) {
        Set<Object> seen = new LinkedHashSet<>();
        Object first = null;
        for (ConfigurationSection config : configs) {
            for (Object value : values(config, key, fallback)) {
                if (first == null) first = value;
                seen.add(normal(value));
            }
        }
        return new Common(first, seen.size() > 1);
    }

    public static List<Object> values(ConfigurationSection config, String key, Object fallback) {
        List<Object> values = new ArrayList<>();
        for (String path : paths(config, key)) {
            Object value = YamlPaths.get(config, path);
            values.add(value == null ? fallback : value);
        }
        return values;
    }

    public static void apply(ConfigurationSection config, String key, Object value) {
        for (String path : paths(config, key)) YamlPaths.set(config, path, value);
    }

    public static boolean shift(ConfigurationSection config, double x, double y, double z, Set<String> moving) {
        if (x == 0.0D && y == 0.0D && z == 0.0D) return false;
        String to = config.getString("attach.to", "").trim().toLowerCase(Locale.ROOT);
        if (!to.isEmpty()) {
            if (moving.contains(to)) return false;
            config.set("attach.offset.x", round(config.getDouble("attach.offset.x") + x));
            config.set("attach.offset.y", round(config.getDouble("attach.offset.y") + y));
            config.set("attach.offset.z", round(config.getDouble("attach.offset.z") + z));
            return true;
        }
        Position at = Position.read(config);
        new Position(at.world(), at.x() + x, at.y() + y, at.z() + z, at.yaw(), at.pitch()).write(config);
        List<String> points = config.getStringList("path.points");
        if (!points.isEmpty()) config.set("path.points", WalkPath.shift(points, x, y, z));
        return true;
    }

    private static List<String> paths(ConfigurationSection config, String key) {
        int star = key.indexOf(ANY);
        if (star < 0) return List.of(key);
        String head = key.substring(0, star);
        String tail = key.substring(star + ANY.length());
        return indexes(config, key).stream().map(index -> head + "." + index + "." + tail).toList();
    }

    private static List<String> indexes(ConfigurationSection config, String key) {
        Object list = YamlPaths.get(config, key.substring(0, key.indexOf(ANY)));
        if (list instanceof List<?> entries) {
            List<String> indexes = new ArrayList<>();
            for (int i = 0; i < entries.size(); i++) indexes.add(String.valueOf(i));
            return indexes;
        }
        return list instanceof ConfigurationSection section ? List.copyOf(section.getKeys(false)) : List.of();
    }

    private static Object normal(Object value) {
        if (value instanceof Number number) return number.doubleValue();
        return value instanceof String text ? text.toLowerCase(Locale.ROOT) : value;
    }

    private static double round(double value) {
        return Math.round(value * 1000.0D) / 1000.0D;
    }
}
