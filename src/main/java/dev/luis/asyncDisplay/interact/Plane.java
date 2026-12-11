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
        return hit(look.getX(), look.getY(), look.getZ(), toOrigin.getX(), toOrigin.getY(), toOrigin.getZ(), billboard,
                originYaw, twoSided);
    }

    public static Plane hit(double lx, double ly, double lz, double ox, double oy, double oz, byte billboard,
                            float originYaw, boolean twoSided) {
        boolean centered = billboard == BILLBOARD_CENTER;
        double fx;
        double fy;
        double fz;
        if (centered) {
            fx = lx;
            fy = ly;
            fz = lz;
        } else if (billboard == BILLBOARD_FIXED) {
            double yaw = Math.toRadians(originYaw);
            fx = Math.sin(yaw);
            fy = 0.0D;
            fz = -Math.cos(yaw);
        } else {
            fx = ox;
            fy = 0.0D;
            fz = oz;
        }
        double facing = fx * fx + fy * fy + fz * fz;
        if (facing < FLAT) return null;
        facing = Math.sqrt(facing);
        fx /= facing;
        fy /= facing;
        fz /= facing;

        double rx = -fz;
        double rz = fx;
        double right = rx * rx + rz * rz;
        if (right < FLAT) return null;
        right = Math.sqrt(right);
        rx /= right;
        rz /= right;

        double ux = 0.0D;
        double uy = 1.0D;
        double uz = 0.0D;
        if (centered) {
            ux = -rz * fy;
            uy = rz * fx - rx * fz;
            uz = rx * fy;
            double up = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= up;
            uy /= up;
            uz /= up;
        }
        double nx = -rz * uy;
        double ny = rz * ux - rx * uz;
        double nz = rx * uy;

        double denominator = lx * nx + ly * ny + lz * nz;
        if (Math.abs(denominator) < FLAT) return null;
        double distance = (ox * nx + oy * ny + oz * nz) / denominator;
        double hx = lx * distance - ox;
        double hy = ly * distance - oy;
        double hz = lz * distance - oz;
        double across = hx * rx + hz * rz;
        return new Plane(distance, twoSided && denominator > 0.0D ? -across : across, hx * ux + hy * uy + hz * uz);
    }
}
