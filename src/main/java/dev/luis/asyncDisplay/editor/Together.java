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
        return objects.stream().anyMatch(object -> applies(spec, object));
    }

    public static boolean applies(Map<?, ?> spec, DisplayObject object) {
        if (spec.get("types") instanceof List<?> types && !types.contains(object.type().name())) return false;
        String key = String.valueOf(spec.get("key"));
        return !key.contains(ANY) || !indexes(object.config(), key).isEmpty();
    }

    public static double[] relative(float yaw, double right, double up, double forward) {
        int quarter = Math.floorMod(Math.round(yaw / 90.0F), 4);
        double[][] facing = { { 0, 1 }, { -1, 0 }, { 0, -1 }, { 1, 0 } };
        double fx = facing[quarter][0];
        double fz = facing[quarter][1];
        return new double[] { fx * forward - fz * right, up, fz * forward + fx * right };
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

    public static boolean attached(ConfigurationSection config) {
        return !config.getString("attach.to", "").isBlank();
    }

    public static boolean shift(ConfigurationSection config, double x, double y, double z) {
        if (x == 0.0D && y == 0.0D && z == 0.0D || attached(config)) return false;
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

}
