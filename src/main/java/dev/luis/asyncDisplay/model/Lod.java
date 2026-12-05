package dev.luis.asyncDisplay.model;

import java.util.List;

public final class Lod {

    public record Level(double distance, double minVolume) {
    }

    private Lod() {
    }

    public static int visible(float[] volumesDescending, double distance, double viewDistance,
                              List<Level> levels, double floor, int budget) {
        if (distance > viewDistance || budget <= 0) return 0;
        double minimum = floor;
        for (Level level : levels) {
            if (distance >= level.distance()) minimum = Math.max(minimum, level.minVolume());
        }
        int count = 0;
        int limit = Math.min(budget, volumesDescending.length);
        while (count < limit && volumesDescending[count] >= (float) minimum) count++;
        return count;
    }

    public static int held(float[] volumesDescending, double distance, double viewDistance, List<Level> levels,
                           int budget, int shown, double hysteresis) {
        int count = visible(volumesDescending, distance, viewDistance, levels, 0.0D, budget);
        if (count >= shown || hysteresis <= 0.0D || distance > viewDistance) return count;
        int kept = visible(volumesDescending, Math.max(0.0D, distance - hysteresis), viewDistance, levels, 0.0D, budget);
        return Math.max(count, Math.min(shown, kept));
    }
}
