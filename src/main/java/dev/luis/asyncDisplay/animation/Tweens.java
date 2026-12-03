package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.IntStream;

public final class Tweens {

    public interface Sink {
        void send(Vector3f position, int alpha, int duration);
    }

    public record Motion(long millis, boolean fade, long fadeMillis, Easing move, Easing shade, boolean full) {

        public Motion(long millis, boolean fade, long fadeMillis, Easing move, Easing shade) {
            this(millis, fade, fadeMillis, move, shade, false);
        }
    }

    private static final long TICK_MILLIS = 50L;
    private static final long EARLY_MILLIS = 25L;
    static final long ARM_MILLIS = 75L;
    private static final int CURVE_TICKS = 2;
    static final int GAP_TICKS = 2;
    static final int TAIL_TICKS = 2;
    public static final long TAIL_MILLIS = (GAP_TICKS + TAIL_TICKS + 1L) * TICK_MILLIS;

    private static final class Tween {
        private final int serial;
        private final boolean entering;
        private final long swapped;
        private long ready = -1L;
        private long started = -1L;
        private long landed = Long.MAX_VALUE;
        private int segment;
        private int tail;
        private long marked;

        private Tween(int serial, boolean entering, long swapped) {
            this.serial = serial;
            this.entering = entering;
            this.swapped = swapped;
        }
    }

    private final Map<String, Tween> running = new HashMap<>();

    boolean has(String key) {
        return running.containsKey(key);
    }

    public boolean moving(String key, long now) {
        Tween tween = running.get(key);
        return tween != null && now < tween.landed;
    }

    void forget(String prefix) {
        running.keySet().removeIf(key -> key.startsWith(prefix));
    }

    boolean run(String key, AnimationSettings settings, AnimationState state, long delay, int restAlpha,
                Vector3f rest, Vector3f away, Vector3f from, long now, Sink sink) {
        boolean fade = settings.isFade();
        long half = settings.transitionMillis() / 2L;
        long window = Math.round(Math.min(settings.fadeMillis(), half) * settings.fadePortion());
        return run(key, state.phaseSerial(), state.phase() == AnimationState.Phase.HOLDING,
                state.phase() == AnimationState.Phase.ENTERING, state.millisInPhase(now),
                new Motion(half, fade, window, settings.transitionEasing(), settings.fadeEasing(),
                        settings.isFadeFull()),


                delay, restAlpha, rest, away, from, now, sink);
    }

    static boolean split(Motion motion, int restAlpha) {
        return motion.full() && motion.fade() && restAlpha >= Fade.SIGN_SPLIT;
    }

    public boolean run(String key, int serial, boolean holding, boolean entering, long millisInPhase, Motion motion,
                       long delay, int restAlpha, Vector3f rest, Vector3f away, Vector3f from, long now, Sink sink) {
        Tween tween = running.get(key);
        if (!holding && (tween == null || tween.serial != serial)) {
            tween = new Tween(serial, entering, now);
            running.put(key, tween);
            if (tween.entering) {
                sink.send(from, motion.fade() ? Fade.hidden(restAlpha) : restAlpha, 0);
                return true;
            }
        }
        if (tween == null) return false;
        if (holding && !tween.entering) {
            running.remove(key);
            return false;
        }

        boolean split = split(motion, restAlpha);
        if (!tween.entering) {
            long elapsed = millisInPhase - delay;
            segments(tween, motion, elapsed, restAlpha, rest, away, now, sink);
            if (split) fadeOut(tween, motion, elapsed, restAlpha, away, now, sink);
            return true;
        }

        if (tween.ready < 0L) {
            if (!motion.fade()) {
                tween.ready = tween.swapped + Math.max(delay, ARM_MILLIS);
            } else {
                if (now - tween.swapped < Math.max(delay, EARLY_MILLIS)) return true;
                sink.send(from, split ? Fade.FAINTEST : Fade.low(restAlpha), 0);
                tween.ready = now + ARM_MILLIS;
                return true;
            }
        }
        if (now < tween.ready) return true;
        if (split && !fadeIn(tween, from, now, sink)) return true;
        if (tween.started < 0L) tween.started = now;
        segments(tween, motion, now - tween.started, restAlpha, from, rest, now, sink);
        return true;
    }

    private static void fadeOut(Tween tween, Motion motion, long elapsed, int restAlpha, Vector3f away, long now,
                                Sink sink) {
        if (tween.segment == 0 || tween.tail >= 3) return;
        int leg = ticks(Math.max(1L, motion.millis()));
        int[] at = {leg, leg + GAP_TICKS, leg + GAP_TICKS + TAIL_TICKS};
        if (elapsed < at[tween.tail] * TICK_MILLIS - EARLY_MILLIS) return;
        switch (tween.tail++) {
            case 0 -> sink.send(away, Fade.SIGN_SPLIT - 1, 0);
            case 1 -> sink.send(away, Fade.FAINTEST, TAIL_TICKS);
            default -> {
                sink.send(away, Fade.hidden(restAlpha), 0);
                tween.landed = now;
            }
        }
        if (tween.tail < 3) tween.landed = Long.MAX_VALUE;
    }

    private static boolean fadeIn(Tween tween, Vector3f from, long now, Sink sink) {
        if (tween.tail >= 3) return true;
        if (tween.tail > 0 && now - tween.marked < (tween.tail == 1 ? TAIL_TICKS : GAP_TICKS) * TICK_MILLIS
                - EARLY_MILLIS) return false;
        switch (tween.tail++) {
            case 0 -> sink.send(from, Fade.SIGN_SPLIT - 1, TAIL_TICKS);
            case 1 -> sink.send(from, Fade.SIGN_SPLIT, 0);
            default -> {
                return true;
            }
        }
        tween.marked = now;
        return false;
    }

    private static void segments(Tween tween, Motion motion, long elapsed, int restAlpha,

                                 Vector3f start, Vector3f target, long now, Sink sink) {
        int leg = ticks(Math.max(1L, motion.millis()));
        int window = motion.fade() ? Math.min(leg, ticks(motion.fadeMillis())) : leg;
        boolean curved = motion.move().overshoots();
        int[] ends = IntStream.rangeClosed(1, leg)
                .filter(tick -> tick == leg || tick == window || curved && tick % CURVE_TICKS == 0)
                .toArray();

        while (tween.segment + 1 < ends.length && elapsed >= ends[tween.segment] * TICK_MILLIS - EARLY_MILLIS) {
            tween.segment++;
        }
        if (tween.segment >= ends.length) return;
        int begin = tween.segment == 0 ? 0 : ends[tween.segment - 1];
        if (elapsed < begin * TICK_MILLIS - EARLY_MILLIS) return;

        int end = ends[tween.segment++];
        int at = Math.max(begin, (int) ((elapsed + EARLY_MILLIS) / TICK_MILLIS));
        int duration = Math.max(1, end - at);
        float eased = (float) motion.move().clamped((double) end / leg);

        int alpha = restAlpha;
        if (motion.fade()) {
            double faded = motion.shade().clamped((double) end / window);
            alpha = Fade.alpha(restAlpha, tween.entering ? faded : 1.0D - faded);
        }

        if (tween.segment == ends.length) tween.landed = now + duration * TICK_MILLIS;
        sink.send(new Vector3f(
                start.x + (target.x - start.x) * eased,
                start.y + (target.y - start.y) * eased,
                start.z + (target.z - start.z) * eased), alpha, duration);
    }

    private static int ticks(long millis) {
        return (int) Math.max(1L, Math.round(millis / (double) TICK_MILLIS));
    }
}
