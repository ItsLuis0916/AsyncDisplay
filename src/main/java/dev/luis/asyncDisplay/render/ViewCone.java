package dev.luis.asyncDisplay.render;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

public final class ViewCone {

    private static volatile boolean enabled = true;
    private static volatile double cos = Math.cos(Math.toRadians(75.0D));
    private static volatile double keepCos = Math.cos(Math.toRadians(85.0D));
    private static volatile double near = 6.0D;
    private static volatile int resumeTicks = 3;

    private ViewCone() {
    }

    public static void configure(ConfigurationSection file) {
        enabled = file.getBoolean("render.pause-behind.enabled", true);
        double cone = file.getDouble("text-effects.view-cone-degrees", 75.0D);
        double margin = Math.max(0.0D, file.getDouble("render.pause-behind.hysteresis-degrees", 10.0D));
        cos = cosine(cone);
        keepCos = cos < -1.0D ? cos : cosine(Math.min(179.0D, cone + margin));
        near = Math.max(0.0D, file.getDouble("text-effects.view-always-within", 6.0D));
        resumeTicks = Math.max(0, Math.min(59, file.getInt("render.pause-behind.resume-ticks", 3)));
    }

    private static double cosine(double degrees) {
        return degrees <= 0.0D || degrees >= 180.0D ? -2.0D : Math.cos(Math.toRadians(degrees));
    }

    public static boolean enabled() {
        return enabled;
    }

    public static double cos() {
        return cos;
    }

    public static int resumeTicks() {
        return resumeTicks;
    }

    public static boolean sees(Location eye, World world, double x, double y, double z, double radius,
                               boolean shown) {
        if (!enabled) return true;
        return sees(eye, world, x, y, z, radius, shown ? keepCos : cos, near);
    }

    public static boolean sees(Location eye, World world, double x, double y, double z, double radius,
                               double cos, double near) {
        if (cos < -1.0D || eye.getWorld() != world) return true;
        double dx = x - eye.getX();
        double dy = y - eye.getY();
        double dz = z - eye.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= near + radius) return true;
        double yaw = Math.toRadians(eye.getYaw());
        double pitch = Math.toRadians(eye.getPitch());
        double flat = Math.cos(pitch);
        double dot = -Math.sin(yaw) * flat * dx - Math.sin(pitch) * dy + Math.cos(yaw) * flat * dz;
        return dot >= cos * distance - radius;
    }
}
