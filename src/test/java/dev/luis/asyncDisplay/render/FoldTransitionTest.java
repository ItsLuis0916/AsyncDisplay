package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TransitionType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoldTransitionTest {

    private static final long TICK = 50L;
    private static final long HOLD = 2000L;
    private static final long MOVE = 600L;
    private static final int TEXT_ROWS = 8;
    private static final int TRACK = TEXT_ROWS;
    private static final int FILL = TEXT_ROWS + 1;
    private static final float EPSILON = 1.0E-4F;
    private static final String[] COLORS = {"<#85FF00>", "<#17FF8B>", "<#00C8E0>"};

    private static final class Seen {
        private Object ref;
        private Component text;
        private float fromY;
        private float toY;
        private float fromSize;
        private float toSize;
        private double start;
        private int duration;
        private boolean known;

        private float lerp(float from, float to, double tick) {
            if (duration <= 0 || tick >= start + duration) return to;
            return (float) (from + (to - from) * Math.max(0.0D, (tick - start) / duration));
        }

        private float size(double tick) {
            return lerp(fromSize, toSize, tick);
        }

        private float y(double tick) {
            return lerp(fromY, toY, tick);
        }
    }

    private record Cycle(long exitStart, long swap, long standing, long fillStart, long fillEnd) {
    }

    private record Run(List<Cycle> cycles, List<Long> exitPhaseTicks, int restSize) {
    }

    private static AnimationSettings tips(TransitionType type, Easing easing) {
        AnimationSettings settings = new AnimationSettings("tips");
        settings.setTransition(type);
        settings.setTransitionMillis(MOVE);
        settings.setTransitionEasing(easing);
        settings.setRowDelayMillis(60L);
        settings.bar().setMode(BarMode.BAR);
        settings.bar().setRow(-1);
        settings.bar().setFollowFrameColor(true);
        settings.bar().setThickness(4.0D);
        settings.bar().setOffsetY(-0.3D);
        for (int page = 0; page < COLORS.length; page++) {
            settings.frames().add(new Frame(List.of("<#FFE23B><b>TIPS</b>", "<dark_gray>[Server Hologram]", " ",
                    COLORS[page] + "Command " + page, " ", "<white>first line " + page,
                    "<white>second line " + page, " "), HOLD));
        }
        return settings;
    }

    private static PacketBoard board() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("style: {billboard: FIXED, scale: 1.1, shadow: true, background: transparent}");
        PacketBoard board = new PacketBoard(null, "tips", new Location(null, 0.0D, 0.0D, 0.0D), false, 0.28D);
        board.style(DisplayStyle.read(config, 48.0F));
        board.metrics(Map.of(), 0.25D);
        return board;
    }

    private static PacketDisplay row(PacketBoard board, int index) throws ReflectiveOperationException {
        Field field = PacketBoard.class.getDeclaredField("rows");
        field.setAccessible(true);
        return (PacketDisplay) ((List<?>) field.get(board)).get(index);
    }

    private static int duration(PacketDisplay display) throws ReflectiveOperationException {
        Field field = PacketDisplay.class.getDeclaredField("interpolationDuration");
        field.setAccessible(true);
        return field.getInt(display);
    }

    private static int page(Component text) {
        String plain = PlainTextComponentSerializer.plainText().serialize(text).trim();
        if (plain.isEmpty() || !Character.isDigit(plain.charAt(plain.length() - 1))) return -1;
        return plain.charAt(plain.length() - 1) - '0';
    }

    private static Run drive(TransitionType type, Easing easing, long[] jitter) throws Exception {
        AnimationSettings settings = tips(type, easing);
        PacketBoard board = board();
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        long cycle = COLORS.length * (HOLD + MOVE + 50L);
        long base = cycle * 40L + HOLD / 2L;
        AnimationState state = new AnimationState(settings, base);
        Seen[] seen = new Seen[TEXT_ROWS + 2];
        for (int i = 0; i < seen.length; i++) seen[i] = new Seen();
        float rest = 0.0F;
        float trackRest = 0.0F;
        List<Cycle> cycles = new ArrayList<>();
        List<Long> exitPhase = new ArrayList<>();
        long exitStart = -1L;
        long swap = -1L;
        long standing = -1L;
        AnimationState.Phase last = null;

        for (long tick = 0; tick < 2L * cycle / TICK; tick++) {
            long now = base + tick * TICK + (jitter.length == 0 ? 0L : jitter[(int) (tick % jitter.length)]);
            state.advance(now);
            if (state.phase() == AnimationState.Phase.EXITING && last != AnimationState.Phase.EXITING) {
                exitPhase.add(tick);
            }
            last = state.phase();
            renderer.render(board, settings, state, now);
            assertEquals(TEXT_ROWS + 2, board.rowCount());

            float[] before = new float[seen.length];
            for (int i = 0; i < seen.length; i++) before[i] = seen[i].size(tick);
            boolean swapped = false;
            for (int i = 0; i < TEXT_ROWS; i++) {
                PacketDisplay display = row(board, i);
                if (seen[i].text != null && display.text() != seen[i].text) swapped = true;
                seen[i].text = display.text();
            }
            if (swapped && tick > 0) {
                for (int i = 0; i < seen.length; i++) {
                    assertTrue(Math.abs(before[i]) < EPSILON,
                            type + " row " + i + " still " + before[i] + " tall when the text changed at " + tick);
                }
                swap = tick;
            }

            for (int i = 0; i < seen.length; i++) {
                PacketDisplay display = row(board, i);
                if (display.translation() == seen[i].ref) continue;
                Seen model = seen[i];
                model.fromY = model.y(tick);
                model.fromSize = model.size(tick);
                model.ref = display.translation();
                model.toY = display.translation().getY();
                model.toSize = display.scale().getY();
                model.start = tick;
                model.duration = duration(display);
                if (!model.known) {
                    model.known = true;
                    model.fromY = model.toY;
                    model.fromSize = model.toSize;
                }
                if (i == 3 && model.toSize < rest - EPSILON && exitStart < 0L) exitStart = tick;
                if (i == FILL && model.duration > MOVE / TICK && exitStart >= 0L) {
                    for (int r = 0; r < TEXT_ROWS; r++) {
                        assertEquals(rest, seen[r].size(tick), EPSILON,
                                type + " fill started at " + tick + " before row " + r + " stood");
                    }
                    cycles.add(new Cycle(exitStart, swap, standing, tick, tick + model.duration));
                    exitStart = -1L;
                    swap = -1L;
                    standing = -1L;
                }
            }
            if (rest == 0.0F) {
                rest = row(board, 3).scale().getY();
                trackRest = row(board, TRACK).scale().getY();
            }

            for (double at : new double[]{tick + 0.25D, tick + 0.5D, tick + 0.75D}) {
                Set<Integer> pages = new HashSet<>();
                for (int i = 0; i < TEXT_ROWS; i++) {
                    int shown = page(seen[i].text);
                    if (shown >= 0 && seen[i].size(at) > EPSILON) pages.add(shown);
                }
                assertTrue(pages.size() <= 1, type + " shows pages " + pages + " at tick " + at);
                if (!type.staggers() && trackRest > 0.0F) {
                    assertEquals(seen[3].size(at) / rest, seen[TRACK].size(at) / trackRest, 1.0E-3F,
                            type + " bar out of step at " + at);
                }
            }
            if (swap >= 0L && standing < 0L && tick > swap) {
                boolean up = true;
                for (int i = 0; i < TEXT_ROWS; i++) up &= Math.abs(seen[i].size(tick + 1) - rest) < EPSILON;
                if (up) standing = tick;
            }
        }
        return new Run(cycles, exitPhase, (int) (rest * 1000));
    }

    @Test
    void neverTwoPagesAndTheBarFoldsWithTheBoard() throws Exception {
        for (TransitionType type : List.of(TransitionType.FLIP, TransitionType.ZOOM, TransitionType.ROLL,
                TransitionType.BLINDS, TransitionType.CUBE, TransitionType.SWING, TransitionType.DROP,
                TransitionType.PUSH, TransitionType.BOUNCE_IN, TransitionType.SPIN_IN, TransitionType.STRETCH,
                TransitionType.UNFOLD, TransitionType.TILT, TransitionType.TWIST, TransitionType.POP,
                TransitionType.FLAP, TransitionType.CALENDAR, TransitionType.LIFT, TransitionType.SQUISH,
                TransitionType.WHIRL, TransitionType.WOBBLE, TransitionType.DIAGONAL, TransitionType.SCATTER,
                TransitionType.SHUFFLE, TransitionType.CASCADE, TransitionType.SPREAD, TransitionType.DOMINO,
                TransitionType.TICKER, TransitionType.RISE, TransitionType.CONVEYOR, TransitionType.POPCORN,
                TransitionType.FAN)) {
            for (long[] jitter : new long[][]{{}, {0L, 14L, -9L, 6L, -12L}}) {
                Run run = drive(type, Easing.EASE_IN_OUT, jitter);
                assertTrue(run.cycles().size() >= 4, type + " " + run.cycles());
            }
        }
    }

    @Test
    void foldRunsOnScheduleAndTheFillOnlyRunsWhileThePageStands() throws Exception {
        for (TransitionType type : List.of(TransitionType.FLIP, TransitionType.ZOOM, TransitionType.ROLL,
                TransitionType.BOUNCE_IN, TransitionType.SPIN_IN)) {
            Run run = drive(type, Easing.EASE_OUT, new long[0]);
            List<Cycle> cycles = run.cycles();
            for (int i = 0; i < cycles.size(); i++) {
                Cycle cycle = cycles.get(i);
                assertTrue(run.exitPhaseTicks().contains(cycle.exitStart())
                        || run.exitPhaseTicks().contains(cycle.exitStart() - 1), type + " " + cycle);
                assertTrue(cycle.swap() > cycle.exitStart(), type + " " + cycle);
                assertTrue(cycle.fillStart() - cycle.exitStart() <= (MOVE + 4 * TICK) / TICK, type + " " + cycle);
                assertTrue(cycle.fillStart() - cycle.swap() >= MOVE / 2 / TICK, type + " " + cycle);
                if (i + 1 < cycles.size()) {
                    long next = cycles.get(i + 1).exitStart();
                    assertTrue(Math.abs(cycle.fillEnd() - next) <= 1, type + " fill ends " + cycle.fillEnd()
                            + " next fold " + next);
                }
            }
            assertFalse(cycles.isEmpty(), type.name());
        }
    }

    @Test
    void blindsFoldRowsOneAfterAnother() throws Exception {
        AnimationSettings settings = tips(TransitionType.BLINDS, Easing.EASE_IN_OUT);
        PacketBoard board = board();
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        long base = COLORS.length * (HOLD + MOVE + 50L) * 40L;
        AnimationState state = new AnimationState(settings, base);
        long[] first = new long[TEXT_ROWS];
        Object[] refs = new Object[TEXT_ROWS];
        java.util.Arrays.fill(first, -1L);
        for (long tick = 0; tick < (HOLD + MOVE + 300L) / TICK; tick++) {
            long now = base + HOLD - 200L + tick * TICK;
            state.advance(now);
            renderer.render(board, settings, state, now);
            for (int i = 0; i < TEXT_ROWS; i++) {
                PacketDisplay display = row(board, i);
                if (refs[i] != null && display.translation() != refs[i] && first[i] < 0L
                        && display.scale().getY() < 1.0F) first[i] = tick;
                refs[i] = display.translation();
            }
        }
        assertTrue(first[3] >= 0L && first[5] > first[3] && first[6] > first[5],
                java.util.Arrays.toString(first));
    }

    @Test
    void aLateKeyframeNeverStopsTheFold() {
        AnimationSettings settings = tips(TransitionType.FLIP, Easing.EASE_IN_OUT);
        long base = COLORS.length * (HOLD + MOVE + 50L) * 40L;
        AnimationState state = new AnimationState(settings, base);
        Fold fold = new Fold();
        Vector3f rest = new Vector3f(0.0F, 0.0F, 0.0F);
        Vector3f size = new Vector3f(1.0F, 1.0F, 1.0F);
        List<Fold.Part> parts = List.of(new Fold.Part(0, rest, size, rest, rest, 0L));
        List<float[]> sent = new ArrayList<>();
        for (long tick = 0; tick < (HOLD + MOVE) / TICK; tick++) {
            long now = base + HOLD / 2L + tick * TICK;
            state.advance(now);
            fold.step("tips", state, now);
            long at = tick;
            fold.move("tips", settings, parts, now, (index, translation, scale, duration, placed) ->
                    sent.add(new float[]{at, scale.getY(), duration}));
        }
        List<float[]> exit = sent.stream().filter(packet -> packet[1] < 1.0F && packet[2] > 0).toList();
        assertTrue(exit.size() >= 3, exit.size() + "");
        long first = (long) exit.getFirst()[0];
        for (int late = 1; late < exit.size() - 1; late++) {
            float from = 1.0F;
            float to = 1.0F;
            double start = first;
            int duration = 0;
            float last = Float.MAX_VALUE;
            for (long tick = first; tick <= first + MOVE / 2 / TICK; tick++) {
                for (float[] packet : exit) {
                    long arrives = (long) packet[0] + (packet == exit.get(late) ? 1 : 0);
                    if (arrives != tick) continue;
                    float now = duration <= 0 || tick >= start + duration ? to
                            : (float) (from + (to - from) * (tick - start) / duration);
                    from = now;
                    to = packet[1];
                    start = tick;
                    duration = (int) packet[2];
                }
                for (double part : new double[]{0.25D, 0.75D}) {
                    float shown = duration <= 0 || tick + part >= start + duration ? to
                            : (float) (from + (to - from) * (tick + part - start) / duration);
                    if (to > 0.0F || shown > 0.0F) {
                        assertTrue(shown < last, "late " + late + " stalls at " + (tick + part));
                    }
                    last = shown;
                }
            }
        }
    }

    @Test
    void turningTransitionsRotateMidwayAndLandSquare() {
        for (TransitionType type : List.of(TransitionType.CUBE, TransitionType.SWING, TransitionType.DROP,
                TransitionType.SPIN_IN, TransitionType.TILT, TransitionType.TWIST, TransitionType.FLAP,
                TransitionType.CALENDAR, TransitionType.WHIRL, TransitionType.DIAGONAL)) {
            AnimationSettings settings = tips(type, Easing.EASE_IN_OUT);
            long base = COLORS.length * (HOLD + MOVE + 50L) * 40L;
            AnimationState state = new AnimationState(settings, base);
            Fold fold = new Fold();
            Vector3f rest = new Vector3f(0.0F, 0.3F, 0.0F);
            Vector3f size = new Vector3f(1.0F, 1.0F, 1.0F);
            List<Fold.Part> parts = List.of(new Fold.Part(0, rest, size, rest, rest, 0L));
            List<Object[]> sent = new ArrayList<>();
            for (long tick = 0; tick < 2L * (HOLD + MOVE) / TICK; tick++) {
                long now = base + tick * TICK;
                state.advance(now);
                fold.step("tips", state, now);
                fold.move("tips", settings, parts, 2.0D, now, new Fold.Sink() {
                    @Override
                    public void send(int index, Vector3f translation, Vector3f scale, int duration, boolean placed) {
                        throw new AssertionError(type + " lost its rotation");
                    }

                    @Override
                    public void send(int index, Vector3f translation,
                                     com.github.retrooper.packetevents.util.Quaternion4f rotation, Vector3f scale,
                                     int duration, boolean placed) {
                        sent.add(new Object[]{rotation, scale, placed});
                    }
                });
            }
            boolean turned = false;
            for (Object[] packet : sent) {
                com.github.retrooper.packetevents.util.Quaternion4f rotation =
                        (com.github.retrooper.packetevents.util.Quaternion4f) packet[0];
                Vector3f scale = (Vector3f) packet[1];
                if (Math.abs(rotation.getW()) < 0.99F && scale.getY() > 0.3F) turned = true;
                if ((boolean) packet[2]) assertEquals(1.0F, rotation.getW(), EPSILON, type + " rests turned");
                if (type != TransitionType.SPIN_IN && type != TransitionType.TWIST && type != TransitionType.WHIRL && scale.getY() > EPSILON) {
                    assertTrue(Math.abs(rotation.getW()) > 0.5F, type + " edge-on but visible");
                }
            }
            assertTrue(turned, type + " never turned");
        }
    }

    @Test
    void scaleTransitionsNeverTouchTheOpacity() throws Exception {
        AnimationSettings settings = tips(TransitionType.FLIP, Easing.EASE_IN_OUT);
        PacketBoard board = board();
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        long base = COLORS.length * (HOLD + MOVE + 50L) * 40L;
        AnimationState state = new AnimationState(settings, base);
        for (long tick = 0; tick < 2L * (HOLD + MOVE) / TICK; tick++) {
            long now = base + tick * TICK;
            state.advance(now);
            renderer.render(board, settings, state, now);
            for (int i = 0; i < TEXT_ROWS; i++) assertEquals((byte) -1, row(board, i).textOpacityValue());
        }
    }

    @Test
    void zoomShrinksTowardsTheMiddleOnBothAxes() throws Exception {
        AnimationSettings settings = tips(TransitionType.ZOOM, Easing.LINEAR);
        PacketBoard board = board();
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        long cycle = COLORS.length * (HOLD + MOVE + 50L);
        long base = cycle * 40L;
        AnimationState state = new AnimationState(settings, base);
        float minX = Float.MAX_VALUE;
        Vector3f top = null;
        for (long tick = 0; tick < (HOLD + MOVE) / TICK; tick++) {
            long now = base + HOLD / 2L + tick * TICK;
            state.advance(now);
            renderer.render(board, settings, state, now);
            minX = Math.min(minX, row(board, 0).scale().getX());
            if (row(board, 0).scale().getY() == 0.0F) top = row(board, 0).translation();
        }
        assertEquals(0.0F, minX);
        assertTrue(top != null && Math.abs(top.getY() - row(board, 6).translation().getY()) < 1.0F);
    }
}
