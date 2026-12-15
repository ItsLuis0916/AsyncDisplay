package dev.luis.asyncDisplay.tour;

public final class LookBreak {

    private static final double MIN_AUTO = 0.5D;

    private final double threshold;
    private double yaw;
    private double pitch;
    private boolean broken;

    public LookBreak(double threshold) {
        this.threshold = Math.max(0.1D, threshold);
    }

    public boolean broken() {
        return broken;
    }

    public void reset() {
        yaw = 0.0D;
        pitch = 0.0D;
        broken = false;
    }

    public boolean update(double autoYaw, double autoPitch, double mouseYaw, double mousePitch) {
        if (broken) return true;
        yaw = axis(yaw, autoYaw, mouseYaw);
        pitch = axis(pitch, autoPitch, mousePitch);
        broken = yaw >= threshold || pitch >= threshold;
        return broken;
    }

    private static double axis(double sum, double auto, double mouse) {
        if (Math.abs(auto) < MIN_AUTO) return sum + Math.abs(mouse);
        return Math.max(0.0D, sum - Math.signum(auto) * mouse);
    }
}
