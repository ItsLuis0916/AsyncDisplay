package dev.luis.asyncDisplay.life;

import org.bukkit.util.BoundingBox;

public final class Sight {

    private static final double PARALLEL = 1.0E-9D;

    private Sight() {
    }

    public static boolean looks(double x, double y, double z, float yaw, float pitch, BoundingBox box,
                                double padding, double reach) {
        double turn = Math.toRadians(yaw);
        double tilt = Math.toRadians(pitch);
        double flat = Math.cos(tilt);
        double dx = -Math.sin(turn) * flat;
        double dy = -Math.sin(tilt);
        double dz = Math.cos(turn) * flat;

        double near = 0.0D;
        double far = reach;

        if (Math.abs(dx) < PARALLEL) {
            if (x < box.getMinX() - padding || x > box.getMaxX() + padding) return false;
        } else {
            double first = (box.getMinX() - padding - x) / dx;
            double second = (box.getMaxX() + padding - x) / dx;
            near = Math.max(near, Math.min(first, second));
            far = Math.min(far, Math.max(first, second));
        }
        if (Math.abs(dy) < PARALLEL) {
            if (y < box.getMinY() - padding || y > box.getMaxY() + padding) return false;
        } else {
            double first = (box.getMinY() - padding - y) / dy;
            double second = (box.getMaxY() + padding - y) / dy;
            near = Math.max(near, Math.min(first, second));
            far = Math.min(far, Math.max(first, second));
        }
        if (Math.abs(dz) < PARALLEL) {
            if (z < box.getMinZ() - padding || z > box.getMaxZ() + padding) return false;
        } else {
            double first = (box.getMinZ() - padding - z) / dz;
            double second = (box.getMaxZ() + padding - z) / dz;
            near = Math.max(near, Math.min(first, second));
            far = Math.min(far, Math.max(first, second));
        }
        return near <= far;
    }

    public static double distanceSquared(double x, double y, double z, BoundingBox box) {
        double dx = Math.max(0.0D, Math.max(box.getMinX() - x, x - box.getMaxX()));
        double dy = Math.max(0.0D, Math.max(box.getMinY() - y, y - box.getMaxY()));
        double dz = Math.max(0.0D, Math.max(box.getMinZ() - z, z - box.getMaxZ()));
        return dx * dx + dy * dy + dz * dz;
    }

    public static boolean near(boolean inside, double distanceSquared, double radius, double hysteresis) {
        double limit = inside ? radius + hysteresis : radius;
        return distanceSquared <= limit * limit;
    }
}
