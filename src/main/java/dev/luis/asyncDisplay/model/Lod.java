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
}
