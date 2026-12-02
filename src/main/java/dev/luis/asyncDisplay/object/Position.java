package dev.luis.asyncDisplay.object;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

public record Position(String world, double x, double y, double z, float yaw, float pitch) {

    public static Position read(ConfigurationSection root) {
        return new Position(root.getString("position.world", ""),
                finite(root.getDouble("position.x")),
                finite(root.getDouble("position.y")),
                finite(root.getDouble("position.z")),
                (float) finite(root.getDouble("position.yaw")),
                (float) finite(root.getDouble("position.pitch")));
    }

    public static Position of(Location location) {
        return new Position(location.getWorld().getName(), location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch());
    }

    public void write(ConfigurationSection root) {
        root.set("position.world", world);
        root.set("position.x", round(x));
        root.set("position.y", round(y));
        root.set("position.z", round(z));
        root.set("position.yaw", round(yaw));
        root.set("position.pitch", round(pitch));
    }

    public Location toLocation(World target) {
        return new Location(target, x, y, z, yaw, pitch);
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? value : 0.0D;
    }

    private static double round(double value) {
        return Math.round(value * 1000.0D) / 1000.0D;
    }
}
