package dev.luis.asyncDisplay.dialog;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record Slider(float start, float end, float step, float initial, double factor, Double empty) {

    private static final float SAME = 0.001F;

    public static Slider of(double min, double max, double step, double factor, Double empty, Double current,
                            double fallback) {
        double value = current != null ? current : empty != null ? empty : fallback;
        float initial = (float) round(value * factor, 3);
        return new Slider(Math.min((float) min, initial), Math.max((float) max, initial), (float) step,
                initial, factor, empty);
    }

    public boolean unchanged(float shown) {
        return Math.abs(shown - initial) < SAME;
    }

    public Double stored(float shown) {
        double value = round(round(shown, 3) / factor, 4);
        return empty != null && Math.abs(value - empty) < SAME ? null : value;
    }

    public static String shown(double value) {
        return BigDecimal.valueOf(round(value, 3)).stripTrailingZeros().toPlainString();
    }

    private static double round(double value, int places) {
        return BigDecimal.valueOf(value).setScale(places, RoundingMode.HALF_UP).doubleValue();
    }
}
