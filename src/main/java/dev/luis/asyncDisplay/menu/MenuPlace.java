package dev.luis.asyncDisplay.menu;

public record MenuPlace(double x, double z, float yaw) {

    private static final double TINY = 1.0E-6D;

    public static MenuPlace facing(double fromX, double fromZ, double towardX, double towardZ, double distance) {
        double dx = towardX - fromX;
        double dz = towardZ - fromZ;
        double length = Math.hypot(dx, dz);
        if (length < TINY) {
            dx = 0.0D;
            dz = 1.0D;
            length = 1.0D;
        }
        dx /= length;
        dz /= length;
        float yaw = (float) Math.floorMod(Math.round(Math.toDegrees(Math.atan2(-dx, dz))), 360);
        return new MenuPlace(dx * distance, dz * distance, yaw);
    }
}
