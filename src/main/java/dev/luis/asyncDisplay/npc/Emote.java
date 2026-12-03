package dev.luis.asyncDisplay.npc;

import java.util.Locale;

public enum Emote {

    WAVE,
    SWING,
    SIT,
    LOOK_AROUND;

    public record Timing(int durationTicks, int intervalTicks, float angle) {
    }

    public record Frame(boolean swing, boolean sit, float yawOffset, boolean done) {
    }

    private static final Frame DONE = new Frame(false, false, 0.0F, true);

    public static Emote parse(String raw) {
        if (raw == null) return null;
        String value = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        for (Emote emote : values()) {
            if (emote.name().equals(value)) return emote;
        }
        return null;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public boolean needsArm() {
        return this == WAVE || this == SWING;
    }

    public Frame frame(Timing timing, long previousTick, long tick) {
        if (tick >= timing.durationTicks()) return DONE;
        long interval = Math.max(1, timing.intervalTicks());
        boolean swing = switch (this) {
            case WAVE -> previousTick < 0L || tick / interval > previousTick / interval;
            case SWING -> previousTick < 0L;
            case SIT, LOOK_AROUND -> false;
        };
        float offset = this == LOOK_AROUND
                ? (float) (Math.sin(2.0D * Math.PI * tick / timing.durationTicks()) * timing.angle())
                : 0.0F;
        return new Frame(swing, this == SIT, offset, false);
    }
}
