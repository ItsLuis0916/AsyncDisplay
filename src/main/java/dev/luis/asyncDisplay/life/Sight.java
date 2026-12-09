package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.interact.Plane;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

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
        double turn = Math.toRadians(yaw);
        double tilt = Math.toRadians(pitch);
        double flat = Math.cos(tilt);
        Plane plane = Plane.hit(new Vector(-Math.sin(turn) * flat, -Math.sin(tilt), Math.cos(turn) * flat),
                new Vector(panel.x() - x, panel.y() - y, panel.z() - z), panel.billboard(), panel.yaw());
        return plane != null && plane.distance() > 0.0D && plane.distance() <= reach
                && Math.abs(plane.x()) <= panel.halfWidth() + padding
                && plane.y() >= panel.bottom() - padding && plane.y() <= panel.top() + padding
                ? plane.distance() : Double.NaN;
    }

    public static double[] spot(double x, double y, double z, float yaw, float pitch, Target part, double reach) {
        if (part.panel() != null) {
            Panel panel = part.panel();
            double turn = Math.toRadians(yaw);
            double tilt = Math.toRadians(pitch);
            double flat = Math.cos(tilt);
            Plane plane = Plane.hit(new Vector(-Math.sin(turn) * flat, -Math.sin(tilt), Math.cos(turn) * flat),
                    new Vector(panel.x() - x, panel.y() - y, panel.z() - z), panel.billboard(), panel.yaw());
            double span = panel.top() - panel.bottom();
            if (plane == null || plane.distance() <= 0.0D || plane.distance() > reach || panel.halfWidth() <= 0.0D
                    || span <= 0.0D) return null;
            return new double[]{plane.distance(), plane.x() / panel.halfWidth(), (panel.top() - plane.y()) / span};
        }
        BoundingBox box = part.box();
        double distance = hit(x, y, z, yaw, pitch, box, 0.0D, reach);
        if (Double.isNaN(distance) || box.getHeight() <= 0.0D) return null;
        double turn = Math.toRadians(yaw);
        double tilt = Math.toRadians(pitch);
        double flat = Math.cos(tilt);
        double px = x + -Math.sin(turn) * flat * distance;
        double py = y + -Math.sin(tilt) * distance;
        double pz = z + Math.cos(turn) * flat * distance;
        double rightX = -Math.cos(turn);
        double rightZ = -Math.sin(turn);
        double half = (Math.abs(rightX) * box.getWidthX() + Math.abs(rightZ) * box.getWidthZ()) / 2.0D;
        if (half <= 0.0D) return null;
        double across = ((px - box.getCenterX()) * rightX + (pz - box.getCenterZ()) * rightZ) / half;
        return new double[]{distance, across, (box.getMaxY() - py) / box.getHeight()};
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
