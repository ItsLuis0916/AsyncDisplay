package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.object.Position;

public record Snap(boolean on, double move, double angle) {

    public Position apply(Position raw, boolean rotated) {
        if (!on) return raw;
        return new Position(raw.world(), nearest(raw.x(), move), nearest(raw.y(), move), nearest(raw.z(), move),
                rotated ? (float) (nearest(raw.yaw(), angle) % 360.0D) : raw.yaw(), raw.pitch());
    }

    public float turn(float yaw, int steps) {
        if (angle <= 0.0D || steps == 0) return yaw;
        double base = steps > 0 ? Math.floor(yaw / angle + 1.0E-4D) : Math.ceil(yaw / angle - 1.0E-4D);
        return (float) ((base + steps) * angle % 360.0D);
    }

    public Snap toggled() {
        return new Snap(!on, move, angle);
    }

    public static double nearest(double value, double step) {
        return step <= 0.0D ? value : Math.round(value / step) * step;
    }

    public static Position center(Position at) {
        return new Position(at.world(), Math.floor(at.x()) + 0.5D, at.y(), Math.floor(at.z()) + 0.5D,
                at.yaw(), at.pitch());
    }
}
