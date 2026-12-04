package dev.luis.asyncDisplay.animation;

import java.util.List;

public final class Stagger {

    private Stagger() {
    }

    public static boolean fixed(AnimationSettings settings, Frame frame, int index) {
        String line = frame.lines().get(index);
        if (line.isBlank()) return true;
        if (!settings.keepUnchanged() || !settings.isPerLine()) return false;
        for (Frame other : settings.frames()) {
            if (index >= other.lines().size() || !other.lines().get(index).equals(line)) return false;
        }
        return true;
    }

    public static int rank(AnimationSettings settings, Frame frame, int index) {
        int rank = 0;
        int end = Math.min(index, frame.lines().size());
        for (int i = 0; i < end; i++) {
            if (!fixed(settings, frame, i)) rank++;
        }
        return rank;
    }

    public static int moving(AnimationSettings settings, Frame frame) {
        return rank(settings, frame, frame.lines().size());
    }

    public static int textRows(List<String> lines) {
        int rows = lines.size();
        while (rows > 0 && lines.get(rows - 1).isBlank()) rows--;
        return rows;
    }
}
