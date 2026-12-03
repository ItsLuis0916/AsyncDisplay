package dev.luis.asyncDisplay.animation;

import org.joml.Vector3f;

import java.util.Locale;

public enum Direction {

    UP(0.0F, 1.0F, 0.0F),
    DOWN(0.0F, -1.0F, 0.0F),
    LEFT(-1.0F, 0.0F, 0.0F),
    RIGHT(1.0F, 0.0F, 0.0F),
    FORWARD(0.0F, 0.0F, 1.0F),
    BACKWARD(0.0F, 0.0F, -1.0F);

    private final float x;
    private final float y;
    private final float z;

    Direction(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vector3f scaled(float distance) {
        return new Vector3f(x * distance, y * distance, z * distance);
    }

    public Direction opposite() {
        return switch (this) {
            case UP -> DOWN;
            case DOWN -> UP;
            case LEFT -> RIGHT;
            case RIGHT -> LEFT;
            case FORWARD -> BACKWARD;
            case BACKWARD -> FORWARD;
        };
    }

    public static Direction parse(String raw, Direction fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (Direction direction : values()) {
            if (direction.name().equals(normalized)) return direction;
        }
        return fallback;
    }
}
