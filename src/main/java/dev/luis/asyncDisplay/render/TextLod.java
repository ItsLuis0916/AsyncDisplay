package dev.luis.asyncDisplay.render;

import java.util.function.ToIntFunction;

public record TextLod(double distance, double hysteresis, int lines, boolean shadow) {

    public static final TextLod OFF = new TextLod(0.0D, 0.0D, 0, false);

    public boolean on() {
        return distance > 0.0D;
    }

    public boolean far(double distanceSquared, double scale, boolean wasFar) {
        if (!on()) return false;
        double limit = Math.max(0.0D, distance * Math.max(1.0D, scale) - (wasFar ? hysteresis : 0.0D));
        return distanceSquared > limit * limit;
    }

    public String shorten(String text, ToIntFunction<String> rows) {
        if (lines <= 0) return text;
        String[] split = text.split("\n", -1);
        if (split.length <= lines) return text;
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < lines; i++) {
            if (i > 0) out.append('\n');
            out.append(split[i]);
        }
        for (int i = lines; i < split.length; i++) {
            int keep = Math.max(1, rows.applyAsInt(split[i]));
            for (int row = 0; row < keep; row++) out.append('\n').append(' ');
        }
        return out.toString();
    }
}
