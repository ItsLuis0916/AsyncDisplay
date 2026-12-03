package dev.luis.asyncDisplay.object;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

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
