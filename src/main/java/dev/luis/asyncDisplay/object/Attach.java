package dev.luis.asyncDisplay.object;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

public record Attach(String to, double x, double y, double z) {

    public static final int DEPTH = 8;

    public static final String KEY = "attach";


    public static boolean linked(ConfigurationSection root) {
        return root.getBoolean("attach.link", true);
    }

    public static Attach read(ConfigurationSection root) {
        String to = root.getString("attach.to", "").trim().toLowerCase(Locale.ROOT);
        if (to.isEmpty()) return null;
        return new Attach(to, root.getDouble("attach.offset.x"), root.getDouble("attach.offset.y"),
                root.getDouble("attach.offset.z"));
    }

    public static boolean loops(String name, ConfigurationSection root, Function<String, DisplayObject> lookup) {
        Attach attach = read(root);
        String at = attach == null ? null : attach.to();
        for (int depth = 0; at != null && depth <= DEPTH; depth++) {
            if (at.equals(name)) return true;
            DisplayObject next = lookup.apply(at);
            Attach hop = next == null ? null : read(next.config());
            at = hop == null ? null : hop.to();
        }
        return false;
    }

    public static Map<String, String> freed(Collection<DisplayObject> all, Set<String> gone,
                                            Function<String, DisplayObject> lookup) {
        Map<String, String> freed = new TreeMap<>();
        for (DisplayObject object : all) {
            YamlConfiguration config = object.config();
            Attach attach = read(config);
            if (attach == null || gone.contains(object.name()) || !gone.contains(attach.to())) continue;
            Position shown = resolved(object, lookup, DEPTH);
            config.set(KEY, null);
            new Position(shown.world(), shown.x(), shown.y(), shown.z(), object.position().yaw(),
                    object.position().pitch()).write(config);
            freed.put(object.name(), config.saveToString());
        }
        return freed;
    }

    private static Position resolved(DisplayObject object, Function<String, DisplayObject> lookup, int depth) {
        Attach attach = read(object.config());
        DisplayObject target = attach == null || depth <= 0 ? null : lookup.apply(attach.to());
        return target == null ? object.position() : attach.at(resolved(target, lookup, depth - 1), object.position());
    }

    public Position at(Position target, Position own) {
        return new Position(target.world(), target.x() + x, target.y() + y, target.z() + z, own.yaw(), own.pitch());
    }

    public double lift(float factor, double raise) {
        return y * (factor - 1.0F) + raise;
    }

    public static void offset(ConfigurationSection root, Position target, Position wanted) {
        root.set("attach.offset.x", round(wanted.x() - target.x()));
        root.set("attach.offset.y", round(wanted.y() - target.y()));
        root.set("attach.offset.z", round(wanted.z() - target.z()));
        root.set("position.yaw", round(wanted.yaw()));
    }

    private static double round(double value) {
        return Math.round(value * 1000.0D) / 1000.0D;
    }
}
