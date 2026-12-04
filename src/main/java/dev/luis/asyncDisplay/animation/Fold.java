package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Fold {

    public static final long GAP_MILLIS = 50L;

    static final long TICK_MILLIS = 50L;
    private static final long EARLY_MILLIS = 25L;
    private static final int DONE = Integer.MAX_VALUE;
    private static final int LOOKAHEAD_TICKS = 2;

    public enum Mode {
        IDLE,
        EXIT,
        GROW
    }

    public record Part(int index, Vector3f rest, Vector3f size, Vector3f out, Vector3f in, long delay) {
    }

    public record View(Mode mode, Frame page, boolean exited, boolean swapped, boolean placing, int landings) {
    }

    public interface Sink {
        void send(int index, Vector3f translation, Vector3f scale, int duration, boolean rest);
    }

    private static final class Run {
        private Frame page;
        private Mode mode = Mode.IDLE;
        private int exitSerial = Integer.MIN_VALUE;
        private long start;
        private long until;
        private boolean finished;
        private boolean placed;
        private boolean placing;
        private boolean exited;
        private boolean swapped;
        private int landings;
        private final Map<Integer, Integer> sent = new HashMap<>();
    }

    private final Map<String, Run> runs = new HashMap<>();

    public View step(String board, AnimationState state, long now) {
        Run run = runs.computeIfAbsent(board, ignored -> new Run());
        Frame current = state.currentFrame();
        boolean leaving = state.phase() == AnimationState.Phase.EXITING;
        run.exited = false;
        run.swapped = false;
        run.placing = false;
        if (run.page == null) {
            run.page = current;
            if (leaving) run.exitSerial = state.phaseSerial();
        } else if (run.mode != Mode.EXIT
                && (leaving ? state.phaseSerial() != run.exitSerial : run.page != current)) {
            begin(run, Mode.EXIT, now);
            run.exitSerial = state.phaseSerial();
            run.exited = true;
        } else if (run.mode == Mode.EXIT && run.finished && !leaving
                && now >= run.until + TICK_MILLIS - EARLY_MILLIS) {
            run.page = current;
            begin(run, Mode.GROW, now + TICK_MILLIS);
            run.swapped = true;
        } else if (run.mode == Mode.GROW && run.finished && now >= run.until - EARLY_MILLIS) {
            run.mode = Mode.IDLE;
            run.landings++;
        }
        if (run.mode == Mode.IDLE && !run.placed) {
            run.placed = true;
            run.placing = true;
        }
        return new View(run.mode, run.page, run.exited, run.swapped, run.placing, run.landings);
    }

    public void move(String board, AnimationSettings settings, List<Part> parts, long now, Sink sink) {
        Run run = runs.get(board);
        if (run == null) return;
        if (run.mode == Mode.IDLE) {
            if (!run.placing) return;
            for (Part part : parts) sink.send(part.index(), part.rest(), part.size(), 0, true);
            return;
        }
        TransitionType type = settings.transition();
        Easing easing = settings.transitionEasing();
        int leg = legTicks(settings);
        boolean exit = run.mode == Mode.EXIT;
        for (Part part : parts) {
            int done = run.sent.getOrDefault(part.index(), -1);
            if (done == DONE) continue;
            if (run.swapped) {
                sink.send(part.index(), at(type, part, part.in(), 0.0D), size(type, part, 0.0D), 0, false);
                continue;
            }
            long elapsed = now - run.start - part.delay();
            if (elapsed + EARLY_MILLIS < 0L) continue;
            int tick = (int) ((elapsed + EARLY_MILLIS) / TICK_MILLIS);
            if (tick <= done) continue;
            int end = easing == Easing.LINEAR ? leg : Math.min(leg, tick + LOOKAHEAD_TICKS);
            int duration = Math.max(1, end - tick);
            double factor = factor(easing, exit, end / (double) leg);
            sink.send(part.index(), at(type, part, exit ? part.out() : part.in(), factor), size(type, part, factor),
                    duration, false);
            if (end < leg) {
                run.sent.put(part.index(), tick);
                continue;
            }
            run.sent.put(part.index(), DONE);
            run.until = Math.max(run.until, now + duration * TICK_MILLIS);
        }
        boolean finished = true;
        for (Part part : parts) {
            if (run.sent.getOrDefault(part.index(), -1) != DONE) finished = false;
        }
        run.finished = finished;
    }

    public void forget(String board) {
        runs.remove(board);
    }

    private static void begin(Run run, Mode mode, long start) {
        run.mode = mode;
        run.start = start;
        run.until = 0L;
        run.finished = false;
        run.sent.clear();
    }

    static int legTicks(AnimationSettings settings) {
        return (int) Math.max(1L, Math.round(settings.transitionMillis() / 2.0D / TICK_MILLIS));
    }

    static double factor(Easing easing, boolean exit, double progress) {
        double t = Math.max(0.0D, Math.min(1.0D, progress));
        return Math.max(0.0D, easing.clamped(exit ? 1.0D - t : t));
    }

    static Vector3f at(TransitionType type, Part part, Vector3f pivot, double factor) {
        Vector3f rest = part.rest();
        float k = (float) factor;
        float x = type == TransitionType.ZOOM ? pivot.x + (rest.x - pivot.x) * k : rest.x;
        return new Vector3f(x, pivot.y + (rest.y - pivot.y) * k, rest.z);
    }

    static Vector3f size(TransitionType type, Part part, double factor) {
        Vector3f size = part.size();
        float k = (float) factor;
        return new Vector3f(type == TransitionType.ZOOM ? size.x * k : size.x, size.y * k, size.z);
    }
}
