package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.interact.Plane;
import org.bukkit.util.BoundingBox;

public final class Sight {

    private static final double PARALLEL = 1.0E-9D;

    private Sight() {
    }

    public static boolean looks(double x, double y, double z, float yaw, float pitch, BoundingBox box,
                                double padding, double reach) {
        return !Double.isNaN(hit(x, y, z, yaw, pitch, box, padding, reach));
    }

    public static boolean looks(double x, double y, double z, float yaw, float pitch, Panel panel,
                                double padding, double reach) {
        return !Double.isNaN(hit(x, y, z, yaw, pitch, panel, padding, reach));
    }

    public static double hit(double x, double y, double z, float yaw, float pitch, BoundingBox box,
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
            if (x < box.getMinX() - padding || x > box.getMaxX() + padding) return Double.NaN;
        } else {
            double first = (box.getMinX() - padding - x) / dx;
            double second = (box.getMaxX() + padding - x) / dx;
            near = Math.max(near, Math.min(first, second));
            far = Math.min(far, Math.max(first, second));
        }
        if (Math.abs(dy) < PARALLEL) {
            if (y < box.getMinY() - padding || y > box.getMaxY() + padding) return Double.NaN;
        } else {
            double first = (box.getMinY() - padding - y) / dy;
            double second = (box.getMaxY() + padding - y) / dy;
            near = Math.max(near, Math.min(first, second));
            far = Math.min(far, Math.max(first, second));
        }
        if (Math.abs(dz) < PARALLEL) {
            if (z < box.getMinZ() - padding || z > box.getMaxZ() + padding) return Double.NaN;
        } else {
            double first = (box.getMinZ() - padding - z) / dz;
            double second = (box.getMaxZ() + padding - z) / dz;
            near = Math.max(near, Math.min(first, second));
            far = Math.min(far, Math.max(first, second));
        }
        return near <= far ? near : Double.NaN;
    }

    public static double hit(double x, double y, double z, float yaw, float pitch, Panel panel,
                             double padding, double reach) {
        double ox = panel.x() - x;
        double oy = panel.y() - y;
        double oz = panel.z() - z;
        if (beyond(ox, oy, oz, panel, padding, reach)) return Double.NaN;
        double turn = Math.toRadians(yaw);
        double tilt = Math.toRadians(pitch);
        double flat = Math.cos(tilt);
        Plane plane = Plane.hit(-Math.sin(turn) * flat, -Math.sin(tilt), Math.cos(turn) * flat, ox, oy, oz,
                panel.billboard(), panel.yaw(), false);
        return plane != null && plane.distance() > 0.0D && plane.distance() <= reach
                && Math.abs(plane.x()) <= panel.halfWidth() + padding
                && plane.y() >= panel.bottom() - padding && plane.y() <= panel.top() + padding
                ? plane.distance() : Double.NaN;
    }

    static boolean beyond(double ox, double oy, double oz, Panel panel, double padding, double reach) {
        double across = panel.halfWidth() + padding;
        double up = Math.max(Math.abs(panel.bottom() - padding), Math.abs(panel.top() + padding));
        double limit = reach + Math.sqrt(across * across + up * up);
        return ox * ox + oy * oy + oz * oz > limit * limit;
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
