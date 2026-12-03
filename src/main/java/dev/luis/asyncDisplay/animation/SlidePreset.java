package dev.luis.asyncDisplay.animation;

import java.util.Locale;

public enum SlidePreset {

    UP(Direction.UP, Direction.DOWN),

    DOWN(Direction.DOWN, Direction.UP),

    LEFT(Direction.LEFT, Direction.RIGHT),

    RIGHT(Direction.RIGHT, Direction.LEFT),

    BACK(Direction.BACKWARD, Direction.FORWARD),

    FRONT(Direction.FORWARD, Direction.BACKWARD),

    BOUNCE_UP(Direction.UP, Direction.UP),
    BOUNCE_LEFT(Direction.LEFT, Direction.LEFT),
    BOUNCE_RIGHT(Direction.RIGHT, Direction.RIGHT),
    BOUNCE_DOWN(Direction.DOWN, Direction.DOWN);

    private final Direction exit;
    private final Direction enter;

    SlidePreset(Direction exit, Direction enter) {
        this.exit = exit;
        this.enter = enter;
    }

    public Direction exit() {
        return exit;
    }

    public Direction enter() {
        return enter;
    }

    public void applyTo(AnimationSettings settings) {
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionDirection(exit);
        settings.setEnterDirection(enter);
    }

    public static SlidePreset parse(String raw, SlidePreset fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        for (SlidePreset preset : values()) {
            if (preset.name().equals(normalized)) return preset;
        }
        return fallback;
    }
}
