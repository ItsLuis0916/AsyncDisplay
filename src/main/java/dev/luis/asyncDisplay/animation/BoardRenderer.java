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

    private static final int STEP_TICKS = 1;

    private static final long ARM_MILLIS = 100L;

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
            renderRow(board, settings, state, index, lines.get(index), offset, opacity, now, freshPhase, refreshDue);
        }

        if (barMode != BarMode.NONE) {
            double slot = barRow >= 0 ? barRow : lines.size();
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
                           long now,
                           boolean freshPhase,
                           boolean refreshDue) {

        String key = board.name() + "#" + index;

        float scale = rowScale(board, settings);
        double offsetY = offset * scale;

        board.setRowLook(index, board.style());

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

        Vector3f rest = new Vector3f(0.0F, (float) offsetY, 0.0F);
        Vector3f rowScale = new Vector3f(scale, scale, scale);

        if (state.phase() == AnimationState.Phase.HOLDING) {
            if (freshPhase) {
                board.setTransformAndOpacity(index, rest, rowScale, 0, 0, opacity);
            }
            return;
        }

        Vector3f away = offsetBy(rest, settings.transitionDirection(),
                settings.transitionDistance() * scale);
        Vector3f from = offsetBy(rest, settings.enterDirection(),
                settings.enterDistance() * scale);

        Vector3f start = state.phase() == AnimationState.Phase.EXITING ? rest : from;
        Vector3f target = state.phase() == AnimationState.Phase.EXITING ? away : rest;

        double progress = legProgress(settings, state, index, now);
        double eased = settings.transitionEasing().clamped(progress);
        Vector3f position = lerp(start, target, (float) eased);

        if (progress > 0.0D && state.phase() == AnimationState.Phase.EXITING) {
            String soundKey = key + "!snd";
            Integer played = sounded.get(soundKey);
            if (played == null || played != state.phaseSerial()) {
                sounded.put(soundKey, state.phaseSerial());
                board.playRowSound(settings.sound(), index, lineCountOf(state));
            }
        }

        int alpha = settings.isFade() ? fadeAlpha(settings, state, index, now) : 255;
        board.setTransformAndOpacity(index, position, rowScale, 0, STEP_TICKS, alpha * opacity / 255);
    }

    private static float rowScale(PacketBoard board, AnimationSettings settings) {
        return (float) (board.style().scale() * settings.scale());
    }

    private static double legProgress(AnimationSettings settings, AnimationState state, int index, long now) {
        long half = Math.max(1L, settings.transitionMillis() / 2L);
        long delay = settings.rowDelayMillis() * index;
        double raw = (double) (state.millisInPhase(now) - delay) / (double) half;
        return Math.max(0.0D, Math.min(1.0D, raw));
    }

    private static int lineCountOf(AnimationState state) {
        Frame frame = state.visibleFrame();
        return frame == null ? 1 : Math.max(1, frame.lines().size());
    }

    private static Vector3f lerp(Vector3f from, Vector3f to, float t) {
        return new Vector3f(
                from.x + (to.x - from.x) * t,
                from.y + (to.y - from.y) * t,
                from.z + (to.z - from.z) * t);
    }

    private static int fadeAlpha(AnimationSettings settings, AnimationState state, int index, long now) {
        if (state.phase() == AnimationState.Phase.HOLDING) return 255;

        long phaseMillis = Math.max(1L, settings.transitionMillis() / 2L);
        long window = Math.min(settings.fadeMillis(), phaseMillis);
        window = Math.max(1L, Math.round(window * settings.fadePortion()));

        long delay = settings.rowDelayMillis() * index;
        double fadeProgress = (double) (state.millisInPhase(now) - delay) / (double) window;
        fadeProgress = Math.max(0.0D, Math.min(1.0D, fadeProgress));

        double eased = settings.fadeEasing().clamped(fadeProgress);
        double visible = state.phase() == AnimationState.Phase.EXITING ? 1.0D - eased : eased;

        return (int) Math.round(1.0D + visible * 254.0D);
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

        if (bar.animate() && !holding) {
            Vector3f away = offsetBy(rest, settings.transitionDirection(),
                    settings.transitionDistance() * boardScale);
            Vector3f from = offsetBy(rest, settings.enterDirection(),
                    settings.enterDistance() * boardScale);

            Vector3f start = state.phase() == AnimationState.Phase.EXITING ? rest : from;
            Vector3f target = state.phase() == AnimationState.Phase.EXITING ? away : rest;

            int staggerIndex = staggerIndex(settings, slot, lineCount);
            double eased = settings.transitionEasing()
                    .clamped(legProgress(settings, state, staggerIndex, now));
            Vector3f position = lerp(start, target, (float) eased);
            int alpha = settings.isFade() ? fadeAlpha(settings, state, staggerIndex, now) : 255;

            board.setTransformAndOpacity(trackIndex, position,
                    new Vector3f(length, thickness, 1.0F), 0, STEP_TICKS, alpha);
            board.setTransformAndOpacity(fillIndex, anchored(position, 0.0F, bar, boardScale),
                    scaleX(0.0F, thickness, length), 0, STEP_TICKS, alpha);
            return;
        }

        if (bar.animate() && settings.isFade()) {
            board.setOpacity(trackIndex, 255);
            board.setOpacity(fillIndex, 255);
        }

        if (freshPhase) board.setTransform(trackIndex, rest, new Vector3f(length, thickness, 1.0F), 0, 0);

        String armKey = board.name() + "#barfill!arm";
        if (freshPhase) {
            board.setTransform(fillIndex, anchored(rest, 0.0F, bar, boardScale),
                    scaleX(0.0F, thickness, length), 0, 0);
            armed.put(armKey, now);
            return;
        }

        Long reset = armed.get(armKey);
        if (reset != null && holding && now - reset >= ARM_MILLIS) {
            armed.remove(armKey);
            board.setTransform(fillIndex, anchored(rest, 1.0F, bar, boardScale),
                    scaleX(1.0F, thickness, length), 0, ticks(holdMillis - state.millisInPhase(now)));
        }
    }

    private static int staggerIndex(AnimationSettings settings, double slot, int lineCount) {
        if (!settings.isPerLine()) return 0;
        return Math.max(0, Math.min((int) Math.round(slot), lineCount - 1));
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

        if (!bar.animate() || holding) {
            if (freshPhase) board.setTransformAndOpacity(index, rest, scale, 0, 0, 255);
            return;
        }

        Vector3f away = offsetBy(rest, settings.transitionDirection(),
                settings.transitionDistance() * boardScale);
        Vector3f from = offsetBy(rest, settings.enterDirection(),
                settings.enterDistance() * boardScale);

        Vector3f start = state.phase() == AnimationState.Phase.EXITING ? rest : from;
        Vector3f target = state.phase() == AnimationState.Phase.EXITING ? away : rest;

        int staggerIndex = staggerIndex(settings, slot, index);
        double eased = settings.transitionEasing()
                .clamped(legProgress(settings, state, staggerIndex, now));
        Vector3f position = lerp(start, target, (float) eased);
        int alpha = settings.isFade() ? fadeAlpha(settings, state, staggerIndex, now) : 255;

        board.setTransformAndOpacity(index, position, scale, 0, STEP_TICKS, alpha);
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

    private static Vector3f anchored(Vector3f rest, float fraction, BarSettings bar, float scale) {
        double half = bar.halfWidth() * bar.length() * scale;
        return new Vector3f(rest.x + bar.grow().shift(fraction, half), rest.y, rest.z + FILL_DEPTH);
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
        sounded.keySet().removeIf(key -> key.startsWith(boardName + "#"));
    }
}
