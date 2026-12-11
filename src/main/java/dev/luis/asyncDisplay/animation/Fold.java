package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Quaternion4f;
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

        default void send(int index, Vector3f translation, Quaternion4f rotation, Vector3f scale, int duration,
                          boolean rest) {
            send(index, translation, scale, duration, rest);
        }
    }

    public record Pose(Vector3f translation, Quaternion4f rotation, Vector3f scale) {
    }

    public static final Quaternion4f IDENTITY = new Quaternion4f(0.0F, 0.0F, 0.0F, 1.0F);
    private static final double QUARTER = Math.PI / 2.0D;
    private static final double HALF = Math.PI;
    private static final double HIDE = 0.25D;
    private static final double GOLDEN = 2.39996D;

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

    public boolean idle(String board) {
        Run run = runs.get(board);
        return run == null || run.mode == Mode.IDLE;
    }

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
        move(board, settings, parts, 0.0D, now, sink);
    }

    public void move(String board, AnimationSettings settings, List<Part> parts, double width, long now, Sink sink) {
        Run run = runs.get(board);
        if (run == null) return;
        TransitionType type = settings.transition();
        Quaternion4f still = type.turns() ? IDENTITY : null;
        if (run.mode == Mode.IDLE) {
            if (!run.placing) return;
            for (Part part : parts) sink.send(part.index(), part.rest(), still, part.size(), 0, true);
            return;
        }
        boolean exit = run.mode == Mode.EXIT;
        Easing easing = easing(type, settings.transitionEasing(), exit);
        int leg = legTicks(settings);
        for (Part part : parts) {
            int done = run.sent.getOrDefault(part.index(), -1);
            if (done == DONE) continue;
            if (run.swapped) {
                Pose hidden = pose(type, settings, part, false, 0.0D, width);
                sink.send(part.index(), hidden.translation(), hidden.rotation(), hidden.scale(), 0, false);
                continue;
            }
            long elapsed = now - run.start - part.delay();
            if (elapsed + EARLY_MILLIS < 0L) continue;
            int tick = (int) ((elapsed + EARLY_MILLIS) / TICK_MILLIS);
            if (tick <= done) continue;
            int end = easing == Easing.LINEAR ? leg : Math.min(leg, tick + LOOKAHEAD_TICKS);
            int duration = Math.max(1, end - tick);
            double factor = factor(easing, exit, end / (double) leg);
            Pose pose = pose(type, settings, part, exit, factor, width);
            sink.send(part.index(), pose.translation(), pose.rotation(), pose.scale(), duration, false);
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

    public static double factor(Easing easing, boolean exit, double progress) {
        double t = Math.max(0.0D, Math.min(1.0D, progress));
        return Math.max(0.0D, easing.clamped(exit ? 1.0D - t : t));
    }

    public static Easing easing(TransitionType type, Easing chosen, boolean exit) {
        if (type == TransitionType.BOUNCE_IN) return exit ? Easing.EASE_IN : Easing.EASE_OUT_BACK;
        if (type == TransitionType.POPCORN) return exit ? Easing.EASE_IN : Easing.EASE_OUT_BACK;
        if (type == TransitionType.POP) return exit ? Easing.EASE_IN_CUBIC : Easing.EASE_OUT_ELASTIC;
        return chosen;
    }

    public static Pose pose(TransitionType type, AnimationSettings settings, Part part, boolean exit, double factor,
                            double width) {
        return pose(type, settings.transitionDirection(), settings.transitionDistance(), part, exit, factor, width);
    }

    public static Pose pose(TransitionType type, Direction direction, double distance, Part part, boolean exit,
                            double factor, double width) {
        Vector3f pivot = exit ? part.out() : part.in();
        Vector3f rest = part.rest();
        Vector3f size = part.size();
        float k = (float) factor;
        float hide = (float) Math.min(1.0D, Math.max(0.0D, factor) / HIDE);
        float away = 1.0F - k;
        float side = direction == Direction.LEFT ? -1.0F : 1.0F;
        float half = (float) (width / 2.0D);
        return switch (type) {
            case CUBE -> {
                double angle = (exit ? 1.0D : -1.0D) * side * away * QUARTER;
                Vector3f center = new Vector3f(0.0F, rest.y, -half);
                yield new Pose(turnY(rest, center, angle), quaternionY(angle), scaled(size, hide, hide));
            }
            case SWING -> {
                double angle = side * away * QUARTER;
                Vector3f hinge = new Vector3f(-half * side, rest.y, 0.0F);
                yield new Pose(turnY(rest, hinge, angle), quaternionY(angle), scaled(size, hide, hide));
            }
            case DROP -> {
                double angle = (exit ? 1.0D : -1.0D) * away * QUARTER;
                float fall = (float) ((exit ? -1.0D : 1.0D) * distance * away);
                Vector3f turned = turnX(rest, pivot, angle);
                yield new Pose(new Vector3f(turned.x, turned.y + fall, turned.z), quaternionX(angle),
                        scaled(size, hide, hide));
            }
            case PUSH -> {
                float edge = (exit ? -half : half) * side;
                yield new Pose(new Vector3f(edge + (rest.x - edge) * k, rest.y, rest.z),
                        null, new Vector3f(size.x * Math.max(0.0F, k), size.y * hide, size.z));
            }
            case BOUNCE_IN -> new Pose(at(TransitionType.ZOOM, part, pivot, factor), null,
                    new Vector3f(size.x * k, size.y * k, size.z * Math.max(0.0F, k)));
            case SPIN_IN -> {
                double angle = (exit ? 1.0D : -1.0D) * side * away * HALF;
                Vector3f zoomed = at(TransitionType.ZOOM, part, pivot, factor);
                yield new Pose(turnY(zoomed, new Vector3f(0.0F, zoomed.y, 0.0F), angle), quaternionY(angle),
                        new Vector3f(size.x * k, size.y * k, size.z));
            }
            case STRETCH -> new Pose(new Vector3f(rest.x * k, rest.y, rest.z), null,
                    new Vector3f(size.x * k, size.y * hide, size.z));
            case TILT -> {
                double angle = -away * QUARTER;
                yield new Pose(turnX(rest, pivot, angle), quaternionX(angle), scaled(size, hide, hide));
            }
            case TWIST -> {
                double angle = (exit ? 1.0D : -1.0D) * side * away * HALF;
                Vector3f zoomed = at(TransitionType.ZOOM, part, pivot, factor);
                yield new Pose(turnZ(zoomed, new Vector3f(0.0F, pivot.y, 0.0F), angle), quaternionZ(angle),
                        new Vector3f(size.x * k, size.y * k, size.z));
            }
            case POP -> new Pose(at(TransitionType.ZOOM, part, pivot, factor), null,
                    new Vector3f(size.x * k, size.y * k, size.z * Math.max(0.0F, k)));
            case FLAP -> {
                double angle = (exit ? 1.0D : -1.0D) * away * QUARTER;
                yield new Pose(turnX(rest, pivot, angle), quaternionX(angle), scaled(size, hide, hide));
            }
            case CALENDAR -> {
                double angle = -away * QUARTER;
                yield new Pose(turnX(rest, pivot, angle), quaternionX(angle), scaled(size, hide, hide));
            }
            case LIFT -> {
                float shift = (float) ((exit ? 1.0D : -1.0D) * distance * away);
                Vector3f zoomed = at(TransitionType.ZOOM, part, pivot, factor);
                yield new Pose(new Vector3f(zoomed.x, zoomed.y + shift, zoomed.z), null,
                        new Vector3f(size.x * k, size.y * k, size.z));
            }
            case SQUISH -> {
                float wide = 1.0F + away;
                Vector3f squashed = at(TransitionType.FLIP, part, pivot, factor);
                yield new Pose(new Vector3f(rest.x * wide, squashed.y, rest.z), null,
                        new Vector3f(size.x * wide, size.y * k, size.z));
            }
            case WHIRL -> {
                double angle = (exit ? 1.0D : -1.0D) * side * away * 2.0D * HALF;
                Vector3f zoomed = at(TransitionType.ZOOM, part, pivot, factor);
                yield new Pose(turnZ(zoomed, new Vector3f(0.0F, pivot.y, 0.0F), angle), quaternionZ(angle),
                        new Vector3f(size.x * k, size.y * k, size.z));
            }
            case WOBBLE -> {
                Vector3f zoomed = at(TransitionType.ZOOM, part, pivot, factor);
                float shake = (float) (Math.sin(away * 4.0D * HALF) * 0.12D * half * away);
                yield new Pose(new Vector3f(zoomed.x + shake, zoomed.y, zoomed.z), null,
                        new Vector3f(size.x * k, size.y * k, size.z));
            }
            case DIAGONAL -> {
                double angle = (exit ? 1.0D : -1.0D) * side * away * QUARTER;
                yield new Pose(turnDiagonal(rest, pivot, side, angle), quaternionDiagonal(side, angle),
                        scaled(size, hide, hide));
            }
            case SCATTER -> {
                double heading = part.index() * GOLDEN + (exit ? 0.0D : 1.2D);
                float reach = (float) ((half + distance) * away);
                double tilt = (Math.cos(heading) >= 0.0D ? 1.0D : -1.0D) * side * away * 0.5D;
                yield new Pose(new Vector3f(rest.x + side * (float) Math.cos(heading) * reach,
                        rest.y + (float) Math.sin(heading) * reach * 0.6F, rest.z), quaternionZ(tilt),
                        scaled(size, hide, hide));
            }
            case SHUFFLE -> {
                float way = (part.index() % 2 == 0 ? -1.0F : 1.0F) * (exit ? 1.0F : -1.0F) * side;
                yield new Pose(new Vector3f(rest.x + way * (half + (float) distance) * away, rest.y, rest.z), null,
                        scaled(size, hide, hide));
            }
            case CASCADE -> {
                float fall = (float) ((exit ? -2.0D : 2.0D) * distance * away);
                double tilt = (exit ? 1.0D : -1.0D) * away * 0.6D;
                yield new Pose(turnX(new Vector3f(rest.x, rest.y + fall, rest.z), new Vector3f(0.0F, rest.y + fall, 0.0F),
                        tilt), quaternionX(tilt), scaled(size, hide, hide));
            }
            case SPREAD -> new Pose(new Vector3f(rest.x, rest.y + (rest.y - pivot.y) * away * 1.5F, rest.z), null,
                    new Vector3f(size.x * k, size.y * k, size.z));
            case DOMINO -> {
                double angle = (exit ? 1.0D : -1.0D) * side * away * QUARTER;
                yield new Pose(turnY(rest, new Vector3f(0.0F, rest.y, rest.z), angle), quaternionY(angle),
                        scaled(size, hide, hide));
            }
            case TICKER -> {
                double angle = (exit ? 1.0D : -1.0D) * away * QUARTER;
                yield new Pose(turnX(rest, pivot, angle), quaternionX(angle), scaled(size, hide, hide));
            }
            case RISE -> {
                float lift = (float) ((exit ? 1.0D : -1.0D) * (distance + 0.3D) * away);
                yield new Pose(new Vector3f(rest.x, rest.y + lift, rest.z), null, scaled(size, hide, hide));
            }
            case CONVEYOR -> {
                float run = side * (exit ? 1.0F : -1.0F) * (2.0F * half + (float) distance) * away;
                yield new Pose(new Vector3f(rest.x + run, rest.y, rest.z), null, scaled(size, hide, hide));
            }
            case POPCORN -> new Pose(at(TransitionType.ZOOM, part, pivot, factor), null,
                    new Vector3f(size.x * k, size.y * k, size.z * Math.max(0.0F, k)));
            case FAN -> {
                double angle = (exit ? -1.0D : 1.0D) * side * away * QUARTER;
                yield new Pose(turnZ(rest, new Vector3f(-half * side, rest.y, rest.z), angle), quaternionZ(angle),
                        scaled(size, hide, hide));
            }
            default -> new Pose(at(type, part, pivot, factor), null, size(type, part, factor));
        };
    }

    private static Vector3f scaled(Vector3f size, float x, float y) {
        return new Vector3f(size.x * x, size.y * y, size.z);
    }

    static Vector3f turnY(Vector3f point, Vector3f center, double angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float dx = point.x - center.x;
        float dz = point.z - center.z;
        return new Vector3f(center.x + dx * cos + dz * sin, point.y, center.z - dx * sin + dz * cos);
    }

    static Vector3f turnX(Vector3f point, Vector3f center, double angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float dy = point.y - center.y;
        float dz = point.z - center.z;
        return new Vector3f(point.x, center.y + dy * cos - dz * sin, center.z + dy * sin + dz * cos);
    }

    static Vector3f turnZ(Vector3f point, Vector3f center, double angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float dx = point.x - center.x;
        float dy = point.y - center.y;
        return new Vector3f(center.x + dx * cos - dy * sin, center.y + dx * sin + dy * cos, point.z);
    }

    static Vector3f turnDiagonal(Vector3f point, Vector3f center, float side, double angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float a = (float) Math.sqrt(0.5D);
        float kx = side * a;
        float dx = point.x - center.x;
        float dy = point.y - center.y;
        float dz = point.z - center.z;
        float dot = (kx * dx + a * dy) * (1.0F - cos);
        return new Vector3f(center.x + dx * cos + a * dz * sin + kx * dot,
                center.y + dy * cos - kx * dz * sin + a * dot,
                center.z + dz * cos + (kx * dy - a * dx) * sin);
    }

    static Quaternion4f quaternionDiagonal(float side, double angle) {
        float s = (float) (Math.sin(angle / 2.0D) * Math.sqrt(0.5D));
        return new Quaternion4f(side * s, s, 0.0F, (float) Math.cos(angle / 2.0D));
    }

    static Quaternion4f quaternionZ(double angle) {
        return new Quaternion4f(0.0F, 0.0F, (float) Math.sin(angle / 2.0D), (float) Math.cos(angle / 2.0D));
    }

    public static Quaternion4f quaternionY(double angle) {
        return new Quaternion4f(0.0F, (float) Math.sin(angle / 2.0D), 0.0F, (float) Math.cos(angle / 2.0D));
    }

    static Quaternion4f quaternionX(double angle) {
        return new Quaternion4f((float) Math.sin(angle / 2.0D), 0.0F, 0.0F, (float) Math.cos(angle / 2.0D));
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
