package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.animation.TransitionType;

final class PageTurn {

    record Step(boolean swapped, boolean done, boolean exit, double factor, int ticks) {
    }

    private static final long TICK_MILLIS = 50L;
    private static final long EARLY_MILLIS = 25L;
    private static final int LOOKAHEAD_TICKS = 2;

    private PageTurn() {
    }

    static int legTicks(long millis) {
        return (int) Math.max(1L, Math.round(millis / 2.0D / TICK_MILLIS));
    }

    static Step at(TransitionType type, Easing chosen, long millis, long elapsed) {
        int leg = legTicks(millis);
        long legMillis = leg * TICK_MILLIS;
        long at = Math.max(0L, elapsed) + EARLY_MILLIS;
        if (at < legMillis) return leg(type, chosen, leg, at, true, false);
        long swap = legMillis + Fold.GAP_MILLIS;
        if (at < swap) return new Step(false, false, true, 0.0D, 0);
        long grow = swap + TICK_MILLIS;
        if (at < grow) return new Step(true, false, false, 0.0D, 0);
        if (at - grow < legMillis) return leg(type, chosen, leg, at - grow, false, true);
        return new Step(true, true, false, 1.0D, 0);
    }

    private static Step leg(TransitionType type, Easing chosen, int leg, long at, boolean exit, boolean swapped) {
        Easing easing = Fold.easing(type, chosen, exit);
        int tick = (int) (at / TICK_MILLIS);
        int end = easing == Easing.LINEAR ? leg : Math.min(leg, tick + LOOKAHEAD_TICKS);
        return new Step(swapped, false, exit, Fold.factor(easing, exit, end / (double) leg), Math.max(1, end - tick));
    }
}
