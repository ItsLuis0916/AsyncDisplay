package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.hologram.AnimationReader;
import org.bukkit.configuration.ConfigurationSection;

public record Swap(TransitionType type, Easing easing, long millis, double distance) {

    private static final long TICK_MILLIS = 50L;

    public record Keyframe(Turn turn, int ticks) {
    }

    public static Swap read(String name, ConfigurationSection animation, long fallbackMillis) {
        AnimationSettings own = animation == null ? null : AnimationReader.read(name, animation);
        if (own == null || !own.isEnabled() || own.transition() == TransitionType.NONE) {
            return new Swap(TransitionType.FLIP, Easing.EASE_IN_OUT, fallbackMillis, 0.0D);
        }
        return new Swap(Turn.played(own.transition()), own.transitionEasing(),
                Math.max(PageBar.MIN_FLIP_MILLIS, own.transitionMillis()), own.transitionDistance());
    }

    public long legMillis() {
        return PageTurn.legTicks(millis) * TICK_MILLIS;
    }

    public long phaseMillis() {
        return legMillis() + Fold.GAP_MILLIS + TICK_MILLIS;
    }

    public Keyframe leaving(long elapsed, int sign) {
        PageTurn.Step step = PageTurn.at(type, easing, millis, elapsed);
        float left = step.swapped() ? 0.0F : (float) step.factor();
        return new Keyframe(new Turn(type, sign, true, left, distance), step.ticks());
    }

    public Keyframe arriving(long elapsed, int sign) {
        PageTurn.Step step = PageTurn.at(type, easing, millis, Math.max(0L, elapsed) + legMillis() + Fold.GAP_MILLIS);
        return new Keyframe(new Turn(type, sign, false, (float) step.factor(), distance), step.ticks());
    }

    public float amount(long elapsed, boolean leaving) {
        long run = leaving ? elapsed : elapsed - TICK_MILLIS;
        double progress = Math.min(1.0D, Math.max(0.0D, run / (double) legMillis()));
        return (float) Fold.factor(Fold.easing(type, easing, leaving), leaving, progress);
    }
}
