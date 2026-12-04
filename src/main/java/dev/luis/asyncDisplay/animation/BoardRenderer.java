package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.render.PacketBoard;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

public final class BoardRenderer {

    private final LongSupplier refreshMillis;

    private final Map<String, String> lastText = new HashMap<>();

    private final Map<String, Integer> lastSerial = new HashMap<>();

    private final Map<String, Long> armed = new HashMap<>();

    private final Map<String, Integer> sounded = new HashMap<>();

    private final Map<String, Integer> barSerial = new HashMap<>();

    private final Tweens tweens = new Tweens();

    private final Map<String, Long> lastRefresh = new HashMap<>();

    public BoardRenderer(LongSupplier refreshMillis) {
        this.refreshMillis = refreshMillis;
    }

    public void render(PacketBoard board, AnimationSettings settings, AnimationState state, long now) {
        Frame frame = state.visibleFrame();
        if (frame == null) return;

        boolean refreshDue = now - lastRefresh.getOrDefault(board.name(), 0L) >= refreshMillis.getAsLong();

        boolean block = settings.block(board.flat());
        List<String> lines = block ? List.of(String.join("\n", frame.lines())) : frame.lines();
        BarMode barMode = board.flat() ? BarMode.NONE : settings.bar().mode();

        int barRows = switch (barMode) {
            case NONE -> 0;
            case DOTS -> 1;
            case BAR -> 2;
        };
        int total = lines.size() + barRows;

        if (board.rowCount() != total) {
            lastText.keySet().removeIf(key -> key.startsWith(board.name() + "#"));
            tweens.forget(board.name() + "#");
        }
        board.ensureRows(total);
        board.trimTo(total);

        Integer seen = lastSerial.get(board.name());
        boolean freshPhase = seen == null || seen != state.phaseSerial();
        lastSerial.put(board.name(), state.phaseSerial());

        int barRow = barMode == BarMode.NONE ? -1 : resolveBarRow(settings, lines.size());

        int textRows = block ? board.visualRows(lines.getFirst()) : lines.size();
        boolean above = block && barRow == 0;

        for (int index = 0; index < lines.size(); index++) {
            double slot = barRow >= 0 && index >= barRow ? index + 1 : index;
            double offset = block
                    ? settings.blockOffset(textRows, board.lineHeight()) - (above ? settings.rowSpacing() : 0.0D)
                    : settings.rowStartOffset() - slot * settings.rowSpacing();
            int opacity = block ? board.style().textOpacity() & 0xFF : 255;
            long delay = block ? 0L : settings.rowDelayMillis() * Stagger.rank(settings, frame, index);
            renderRow(board, settings, state, index, lines.get(index), offset, opacity, delay, now, freshPhase,
                    refreshDue);
        }

        if (barMode != BarMode.NONE) {
            double slot = barRow >= 0 ? barRow : block ? lines.size() : Stagger.textRows(lines);
            double drop = slot * settings.rowSpacing();
            if (block) drop = above ? 0.0D : (textRows - 1) * board.lineHeight() + settings.rowSpacing();
            renderBar(board, settings, state, lines.size(), slot, drop, now, freshPhase);
        }

        if (refreshDue) lastRefresh.put(board.name(), now);
    }

    private static int resolveBarRow(AnimationSettings settings, int lineCount) {
        int row = settings.bar().row();
        if (row < 0) return -1;
        return Math.min(row, lineCount);
    }

    private void renderRow(PacketBoard board,
                           AnimationSettings settings,
                           AnimationState state,
                           int index,
                           String line,
                           double offset,
                           int opacity,
                           long delay,
                           long now,
                           boolean freshPhase,
                           boolean refreshDue) {

        String key = board.name() + "#" + index;

        float scale = rowScale(board, settings);
        double offsetY = offset * scale;

        board.setRowLook(index, board.style());

        Vector3f rest = new Vector3f(0.0F, (float) offsetY, 0.0F);
        Vector3f rowScale = new Vector3f(scale, scale, scale);

        boolean owned = false;
        boolean steady = steady(settings, state, index, line);
        if (!steady && (state.phase() != AnimationState.Phase.HOLDING || tweens.has(key))) {
            Vector3f away = offsetBy(rest, settings.transitionDirection(),
                    settings.transitionDistance() * scale);
            Vector3f from = offsetBy(rest, settings.enterDirection(),
                    settings.enterDistance() * scale);
            owned = tweens.run(key, settings, state, delay, opacity, rest, away, from, now,
                    (position, alpha, duration) ->
                            board.setTransformAndOpacity(index, position, rowScale, 0, duration, alpha));
        }
        if (!owned && freshPhase && !steady) {
            board.setTransformAndOpacity(index, rest, rowScale, 0, 0, opacity);
        }

        boolean dynamic = Placeholders.has(line);
        String previous = lastText.get(key);

        if (previous == null || !previous.equals(line)) {
            if (dynamic) {
                board.setPlaceholderText(index, line);
            } else {
                board.setText(index, TextFormat.parse(line));
            }
            lastText.put(key, line);
        } else if (dynamic && refreshDue) {
            board.setPlaceholderText(index, line);
        }

        if (!steady && state.phase() == AnimationState.Phase.EXITING
                && state.millisInPhase(now) > delay) {
            String soundKey = key + "!snd";
            Integer played = sounded.get(soundKey);
            if (played == null || played != state.phaseSerial()) {
                sounded.put(soundKey, state.phaseSerial());
                board.playRowSound(settings.sound(), index, lineCountOf(state));
            }
        }
    }

    static boolean steady(AnimationSettings settings, AnimationState state, int index, String line) {
        if (!settings.keepUnchanged() || !settings.isPerLine()) return false;
        Frame other = state.otherFrame();
        return other != null && index < other.lines().size() && other.lines().get(index).equals(line);
    }

    private static float rowScale(PacketBoard board, AnimationSettings settings) {

        return (float) (board.style().scale() * settings.scale());
    }

    private static int lineCountOf(AnimationState state) {
        Frame frame = state.visibleFrame();
        return frame == null ? 1 : Math.max(1, frame.lines().size());
    }

    private void renderBar(PacketBoard board,
                           AnimationSettings settings,
                           AnimationState state,
                           int lineCount,
                           double slot,
                           double drop,
                           long now,
                           boolean freshPhase) {

        BarSettings bar = settings.bar();

        float boardScale = rowScale(board, settings);
        double thicknessDrift = (bar.thickness() - 1.0D) * ROW_HEIGHT * 0.5D;

        double offsetY = (settings.rowStartOffset() + bar.offsetY()
                - thicknessDrift - drop) * boardScale;
        Vector3f rest = new Vector3f((float) (bar.offsetX() * boardScale), (float) offsetY, 0.0F);

        if (bar.mode() == BarMode.DOTS) {
            renderDots(board, settings, state, lineCount, slot, rest, boardScale, now, freshPhase);
            return;
        }

        int trackIndex = lineCount;
        int fillIndex = lineCount + 1;

        String fill = bar.foreground();
        if (bar.followFrameColor()) {
            Frame current = state.visibleFrame();
            String frameColor = current == null ? null : firstColorOf(current);
            if (frameColor != null) fill = TextFormat.recolor(fill, frameColor);
        }

        pushText(board, trackIndex, board.name() + "#bartrack", bar.background());
        pushText(board, fillIndex, board.name() + "#barfill", fill);

        board.setRowLook(trackIndex, board.style().backdrop(bar.backdrop(), bar.textShadow()));
        board.setRowLook(fillIndex, board.style().backdrop("transparent", bar.textShadow()));

        float thickness = (float) bar.thickness() * boardScale;
        float length = (float) bar.length() * boardScale;

        Frame frame = state.visibleFrame();
        long holdMillis = frame == null ? 4000L : frame.durationMillis();
        boolean holding = state.phase() == AnimationState.Phase.HOLDING;

        String motionKey = board.name() + "#bartrack!move";
        if (bar.animate() && (!holding || tweens.has(motionKey))) {
            Vector3f away = offsetBy(rest, settings.transitionDirection(),
                    settings.transitionDistance() * boardScale);
            Vector3f from = offsetBy(rest, settings.enterDirection(),
                    settings.enterDistance() * boardScale);
            int staggerIndex = staggerIndex(settings, state, slot);
            tweens.run(motionKey, settings, state, settings.rowDelayMillis() * staggerIndex, 255, rest, away, from,
                    now, (position, alpha, duration) -> {
                        board.setTransformAndOpacity(trackIndex, centered(position, length),
                                new Vector3f(length, thickness, 1.0F), 0, duration, alpha);
                        board.setTransformAndOpacity(fillIndex, anchored(position, 0.0F, bar, boardScale),
                                scaleX(0.0F, thickness, length), 0, duration, alpha);
                    });
            if (!holding || tweens.moving(motionKey, now)) return;
        }

        String armKey = board.name() + "#barfill!arm";
        Integer seen = barSerial.get(armKey);
        if (seen == null || seen != state.phaseSerial()) {
            barSerial.put(armKey, state.phaseSerial());
            board.setTransform(trackIndex, centered(rest, length), new Vector3f(length, thickness, 1.0F), 0, 0);
            board.setTransform(fillIndex, anchored(rest, 0.0F, bar, boardScale),
                    scaleX(0.0F, thickness, length), 0, 0);
            armed.put(armKey, now);
            return;
        }

        Long reset = armed.get(armKey);
        if (reset != null && holding && now - reset >= Tweens.ARM_MILLIS) {
            armed.remove(armKey);
            board.setTransform(fillIndex, anchored(rest, 1.0F, bar, boardScale),
                    scaleX(1.0F, thickness, length), 0, ticks(holdMillis - state.millisInPhase(now)));
        }
    }

    static int staggerIndex(AnimationSettings settings, AnimationState state, double slot) {
        Frame frame = state.visibleFrame();
        if (!settings.isPerLine() || frame == null) return 0;
        int last = Stagger.moving(settings, frame) - 1;
        return Math.max(0, Math.min(Stagger.rank(settings, frame, (int) Math.round(slot)), last));
    }

    private void renderDots(PacketBoard board,
                            AnimationSettings settings,
                            AnimationState state,
                            int index,
                            double slot,
                            Vector3f rest,
                            float boardScale,
                            long now,
                            boolean freshPhase) {

        BarSettings bar = settings.bar();

        String frameColor = null;
        if (bar.followFrameColor()) {
            Frame current = state.visibleFrame();
            frameColor = current == null ? null : firstColorOf(current);
        }

        String dots = BarRenderer.renderDots(bar, state.holdProgress(now),
                bar.dotCount(), frameColor);

        pushText(board, index, board.name() + "#bar", dots);
        board.setRowLook(index, board.style().backdrop(bar.backdrop(), bar.textShadow()));

        Vector3f scale = new Vector3f(boardScale, boardScale, boardScale);
        boolean holding = state.phase() == AnimationState.Phase.HOLDING;

        String motionKey = board.name() + "#bar!move";
        boolean owned = false;
        if (bar.animate() && (!holding || tweens.has(motionKey))) {
            Vector3f away = offsetBy(rest, settings.transitionDirection(),
                    settings.transitionDistance() * boardScale);
            Vector3f from = offsetBy(rest, settings.enterDirection(),
                    settings.enterDistance() * boardScale);
            int staggerIndex = staggerIndex(settings, state, slot);
            owned = tweens.run(motionKey, settings, state, settings.rowDelayMillis() * staggerIndex, 255, rest, away,
                    from, now, (position, alpha, duration) ->
                            board.setTransformAndOpacity(index, position, scale, 0, duration, alpha));
        }
        if (!owned && freshPhase) board.setTransformAndOpacity(index, rest, scale, 0, 0, 255);
    }

    private static String firstColorOf(Frame frame) {
        for (String line : frame.lines()) {
            String colour = TextFormat.firstHexColor(line);
            if (colour != null) return colour;
        }
        return null;
    }

    private static final float FILL_DEPTH = 0.001F;

    private static final double ROW_HEIGHT = 0.25D;

    static final float STRIKE_LEAD = 0.0125F;

    static Vector3f centered(Vector3f rest, float width) {
        return new Vector3f(rest.x - STRIKE_LEAD * width, rest.y, rest.z);
    }

    static Vector3f anchored(Vector3f rest, float fraction, BarSettings bar, float scale) {
        double half = bar.halfWidth() * bar.length() * scale;
        float width = (float) (fraction * bar.length() * scale);
        return new Vector3f(rest.x + bar.grow().shift(fraction, half) - STRIKE_LEAD * width, rest.y,
                rest.z + FILL_DEPTH);
    }


    private static Vector3f scaleX(float fraction, float thickness, float length) {
        return new Vector3f(Math.max(0.0001F, fraction * length), thickness, 1.0F);
    }

    private void pushText(PacketBoard board, int index, String key, String text) {
        String value = text == null ? "" : text;
        String previous = lastText.get(key);
        if (previous != null && previous.equals(value)) return;
        board.setText(index, TextFormat.parse(value));
        lastText.put(key, value);
    }

    private static Vector3f offsetBy(Vector3f base, Direction direction, double distance) {
        org.joml.Vector3f delta = direction.scaled((float) distance);
        return new Vector3f(base.x + delta.x, base.y + delta.y, base.z + delta.z);
    }

    private static int ticks(long millis) {
        return (int) Math.max(0L, Math.round(millis / 50.0D));
    }

    public void forget(String boardName) {
        lastSerial.remove(boardName);
        lastRefresh.remove(boardName);
        lastText.keySet().removeIf(key -> key.startsWith(boardName + "#"));
        armed.keySet().removeIf(key -> key.startsWith(boardName + "#"));
        barSerial.keySet().removeIf(key -> key.startsWith(boardName + "#"));
        tweens.forget(boardName + "#");
        sounded.keySet().removeIf(key -> key.startsWith(boardName + "#"));
    }
}
