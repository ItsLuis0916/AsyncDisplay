package dev.luis.asyncDisplay.interact;

import org.bukkit.util.Vector;

public record Plane(double distance, double x, double y) {

    private static final byte BILLBOARD_FIXED = 0;
    private static final byte BILLBOARD_CENTER = 3;
    private static final double FLAT = 1.0E-6D;

    public static Plane hit(Vector look, Vector toOrigin, byte billboard, float originYaw) {
        return hit(look, toOrigin, billboard, originYaw, false);
    }

    public static Plane hit(Vector look, Vector toOrigin, byte billboard, float originYaw, boolean twoSided) {
        boolean centered = billboard == BILLBOARD_CENTER;
        double yaw = Math.toRadians(originYaw);
        Vector facing = centered ? look.clone()
                : billboard == BILLBOARD_FIXED ? new Vector(Math.sin(yaw), 0.0D, -Math.cos(yaw))
                : new Vector(toOrigin.getX(), 0.0D, toOrigin.getZ());
        if (facing.lengthSquared() < FLAT) return null;
        facing.normalize();

        Vector worldUp = new Vector(0.0D, 1.0D, 0.0D);
        Vector right = facing.clone().crossProduct(worldUp);
        if (right.lengthSquared() < FLAT) return null;
        right.normalize();

        Vector up = centered ? right.clone().crossProduct(facing).normalize() : worldUp;
        Vector normal = right.clone().crossProduct(up);

        double denominator = look.dot(normal);
        if (Math.abs(denominator) < FLAT) return null;
        double distance = toOrigin.dot(normal) / denominator;
        Vector hit = look.clone().multiply(distance).subtract(toOrigin);
        double across = hit.dot(right);
        return new Plane(distance, twoSided && denominator > 0.0D ? -across : across, hit.dot(up));
    }
}
