package dev.luis.asyncDisplay.tour;

public final class Ease {

    private Ease() {
    }

    public static double clamp(double value) {
        return value < 0.0D ? 0.0D : Math.min(value, 1.0D);
    }

    public static double inOut(double t) {
        double x = clamp(t);
        return x < 0.5D ? 4.0D * x * x * x : 1.0D - Math.pow(-2.0D * x + 2.0D, 3.0D) / 2.0D;
    }

    public static double smooth(double t) {
        double x = clamp(t);
        return x * x * (3.0D - 2.0D * x);
    }

    public static double lerp(double from, double to, double t) {
        return from + (to - from) * t;
    }

    public static float wrap(float degrees) {
        float wrapped = degrees % 360.0F;
        if (wrapped > 180.0F) wrapped -= 360.0F;
        if (wrapped <= -180.0F) wrapped += 360.0F;
        return wrapped;
    }

    public static float lerpAngle(float from, float to, double t) {
        return from + wrap(to - from) * (float) t;
    }
}
