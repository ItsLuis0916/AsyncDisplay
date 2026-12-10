package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.render.DisplayStyle;
import dev.luis.asyncDisplay.render.PacketBoard;
import dev.luis.asyncDisplay.render.Perf;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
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

    private final Fold folds = new Fold();

    private final Map<String, Long> lastRefresh = new HashMap<>();
    private final Map<String, Frame> shownFrame = new HashMap<>();
    private final Map<String, Long> shownSince = new HashMap<>();
    private final Map<String, Boolean> lively = new HashMap<>();
    private final Map<String, Effected> effected = new HashMap<>();
    private final Map<String, Long> effectSounded = new HashMap<>();

    private static final class Effected {
        private final String line;
        private final TextEffect source;
        private final TextEffect.Line split;
        private final String body;
        private final List<TextEffect.Glyph> glyphs;
        private final int length;
        private long step;
        private String out;

        private Effected(String line, TextEffect source) {
            this.line = line;
            this.source = source;
            this.split = TextEffect.split(line, source);
            boolean animated = split.effect() != null && split.body() != null;
            this.body = animated ? TextFormat.mini(split.body()) : split.body();
            this.glyphs = animated && body != null ? TextEffect.glyphs(body) : List.of();
            this.length = TextEffect.visible(glyphs);
        }
    }
    private final Map<String, String[]> rowKeys = new HashMap<>();

    public BoardRenderer(LongSupplier refreshMillis) {
        this.refreshMillis = refreshMillis;
    }

    public void render(PacketBoard board, AnimationSettings settings, AnimationState state, long now) {
        boolean refreshDue = now - lastRefresh.getOrDefault(board.name(), 0L) >= refreshMillis.getAsLong();
        if (settings.transition().folds() && !board.flat()) {
            renderFold(board, settings, state, now, refreshDue);
            if (refreshDue) lastRefresh.put(board.name(), now);
            return;
        }

        Frame frame = state.visibleFrame();
        if (frame == null) return;
        since(board, frame, settings, now);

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
        if (freshPhase && seen != null && state.phase() == AnimationState.Phase.EXITING) {
            board.playCue(Sounds.get().transition(settings.transition().name(), settings.transitionSound()));
        }

        int barRow = barMode == BarMode.NONE ? -1 : resolveBarRow(settings, lines.size());

        int textRows = block ? board.visualRows(TextEffect.bodies(frame.lines())) : lines.size();
        boolean above = block && barRow == 0;

        for (int index = 0; index < lines.size(); index++) {
            double slot = barRow >= 0 && index >= barRow ? index + 1 : index;
            double offset = block
                    ? settings.blockOffset(textRows, board.lineHeight()) - (above ? settings.rowSpacing() : 0.0D)
                    : settings.rowStartOffset() - slot * settings.rowSpacing();
            int opacity = block ? board.style().textOpacity() & 0xFF : 255;
            long delay = block ? 0L : settings.rowDelayMillis() * Stagger.rank(settings, frame, index);
            renderRow(board, settings, state, index, lines.get(index), offset, opacity, delay, now, freshPhase,
                    refreshDue, block ? frame : null);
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
                           boolean refreshDue,
                           Frame merged) {

        String key = rowKey(board.name(), index);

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

        pushText(board, settings, index, line, merged, now, refreshDue);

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

    private void pushText(PacketBoard board, AnimationSettings settings, int index, String line, Frame block,
                          long now, boolean refreshDue) {
        if (block == null || !rowEffects(settings, block)) {
            pushLine(board, index, effect(board, settings, index, line, now), refreshDue, null);
            return;
        }
        List<String> raw = block.lines();
        StringBuilder out = new StringBuilder();
        TextEffect first = null;
        for (int row = 0; row < raw.size(); row++) {
            if (row > 0) out.append('\n');
            String part = effect(board, settings, row, raw.get(row), now);
            out.append(part == null || part.isEmpty() ? " " : part);
            if (first == null) first = animated(board, rowKey(board.name(), row));
        }
        pushLine(board, index, out.toString(), refreshDue, first);
    }

    static boolean rowEffects(AnimationSettings settings, Frame frame) {
        return settings.merged() && settings.textEffect() != null || inline(frame);
    }

    private static boolean inline(Frame frame) {
        for (String line : frame.lines()) {
            if (TextEffect.inline(line)) return true;
        }
        return false;
    }

    private void pushLine(PacketBoard board, int index, String line, boolean refreshDue, TextEffect merged) {
        String key = rowKey(board.name(), index);
        boolean dynamic = Placeholders.has(line);
        String previous = lastText.get(key);
        if (previous == null || !previous.equals(line)) {
            TextEffect effect = merged != null ? merged : animated(board, key);
            if (dynamic) {
                board.setPlaceholderText(index, line);
            } else if (effect != null) {
                Perf.effect(effect.type().ordinal(), line.length());
                board.setEffectText(index, TextFormat.parseFlat(line), TextEffect.viewCos(), TextEffect.viewNear());
            } else {
                board.setText(index, TextFormat.parse(line));
            }
            lastText.put(key, line);
        } else if (dynamic && refreshDue) {
            board.setPlaceholderText(index, line);
        }
    }

    private static final class FoldLayout {
        private final Frame frame;
        private final AnimationSettings settings;
        private final DisplayStyle style;
        private final double lineHeight;
        private final List<String> lines;
        private final int total;
        private final float scale;
        private final Vector3f[] rests;
        private final Vector3f[] sizes;
        private final Vector3f[] pivotsOut;
        private final Vector3f[] pivotsIn;
        private final long[] delays;
        private final Vector3f barRest;
        private final double width;
        private final List<Fold.Part> parts;

        private FoldLayout(Frame frame, AnimationSettings settings, DisplayStyle style, double lineHeight,
                           List<String> lines, int total, float scale, Vector3f[] rests, Vector3f[] sizes,
                           Vector3f[] pivotsOut, Vector3f[] pivotsIn, long[] delays, Vector3f barRest, double width) {
            this.frame = frame;
            this.settings = settings;
            this.style = style;
            this.lineHeight = lineHeight;
            this.lines = lines;
            this.total = total;
            this.scale = scale;
            this.rests = rests;
            this.sizes = sizes;
            this.pivotsOut = pivotsOut;
            this.pivotsIn = pivotsIn;
            this.delays = delays;
            this.barRest = barRest;
            this.width = width;
            this.parts = new ArrayList<>(total);
            for (int index = 0; index < total; index++) {
                parts.add(new Fold.Part(index, rests[index], sizes[index], pivotsOut[index], pivotsIn[index],
                        delays[index]));
            }
        }

        private boolean fits(Frame frame, AnimationSettings settings, DisplayStyle style, double lineHeight) {
            return this.frame == frame && this.settings == settings && this.style == style
                    && this.lineHeight == lineHeight;
        }
    }

    private final Map<String, FoldLayout> layouts = new HashMap<>();
    private boolean cacheFolds = true;

    public void cacheFolds(boolean on) {
        cacheFolds = on;
        if (!on) layouts.clear();
    }

    private FoldLayout layout(PacketBoard board, AnimationSettings settings, Frame frame) {
        FoldLayout cached = cacheFolds ? layouts.get(board.name()) : null;
        if (cached != null && cached.fits(frame, settings, board.style(), board.lineHeight())) return cached;
        FoldLayout built = buildLayout(board, settings, frame);
        if (cacheFolds) layouts.put(board.name(), built);
        return built;
    }

    private static FoldLayout buildLayout(PacketBoard board, AnimationSettings settings, Frame frame) {
        TransitionType type = settings.transition();
        boolean block = settings.block(false);
        List<String> lines = block ? List.of(String.join("\n", frame.lines())) : frame.lines();
        BarSettings bar = settings.bar();
        BarMode barMode = bar.mode();
        int barRows = switch (barMode) {
            case NONE -> 0;
            case DOTS -> 1;
            case BAR -> 2;
        };
        int total = lines.size() + barRows;
        float scale = rowScale(board, settings);
        double lineHeight = board.lineHeight() > 0.0D ? board.lineHeight() : ROW_HEIGHT;
        int barRow = barMode == BarMode.NONE ? -1 : resolveBarRow(settings, lines.size());
        int textRows = block ? board.visualRows(TextEffect.bodies(frame.lines())) : lines.size();
        boolean above = block && barRow == 0;

        Vector3f[] rests = new Vector3f[total];
        Vector3f[] sizes = new Vector3f[total];
        float[] middles = new float[total];
        long[] delays = new long[total];
        double top = -Double.MAX_VALUE;
        double bottom = Double.MAX_VALUE;
        double width = 0.0D;
        long rowDelay = type.staggers() && settings.isPerLine() ? settings.rowDelayMillis() : 0L;

        for (int index = 0; index < lines.size(); index++) {
            double slot = barRow >= 0 && index >= barRow ? index + 1 : index;
            double offset = block
                    ? settings.blockOffset(textRows, board.lineHeight()) - (above ? settings.rowSpacing() : 0.0D)
                    : settings.rowStartOffset() - slot * settings.rowSpacing();
            double height = (block ? textRows : 1) * lineHeight * scale;
            rests[index] = new Vector3f(0.0F, (float) (offset * scale), 0.0F);
            sizes[index] = new Vector3f(scale, scale, scale);
            middles[index] = (float) (offset * scale + height / 2.0D);
            delays[index] = rowDelay * Stagger.rank(settings, frame, index);
            if (!lines.get(index).isBlank()) {
                top = Math.max(top, offset * scale + height);
                bottom = Math.min(bottom, offset * scale);
                if (type.wide()) width = Math.max(width, board.textWidth(lines.get(index)) * scale);
            }
        }

        Vector3f barRest = null;
        if (barMode != BarMode.NONE) {
            double slot = barRow >= 0 ? barRow : block ? lines.size() : Stagger.textRows(lines);
            double drop = slot * settings.rowSpacing();
            if (block) drop = above ? 0.0D : (textRows - 1) * board.lineHeight() + settings.rowSpacing();
            double thicknessDrift = (bar.thickness() - 1.0D) * ROW_HEIGHT * 0.5D;
            double barY = (settings.rowStartOffset() + bar.offsetY() - thicknessDrift - drop) * scale;
            barRest = new Vector3f((float) (bar.offsetX() * scale), (float) barY, 0.0F);
            float barMiddle = (float) (barY + bar.thickness() * lineHeight * scale / 2.0D);
            width = Math.max(width, bar.length() * scale);
            top = Math.max(top, barMiddle);
            bottom = Math.min(bottom, barMiddle);
            long barDelay = rowDelay * Math.max(0, Stagger.moving(settings, frame) - 1);
            for (int index = lines.size(); index < total; index++) {
                middles[index] = barMiddle;
                delays[index] = barDelay;
                rests[index] = barRest;
                sizes[index] = new Vector3f(scale, scale, scale);
            }
        }

        if (top < bottom) {
            top = 0.0D;
            bottom = 0.0D;
        }
        boolean down = settings.transitionDirection() == Direction.DOWN;
        float center = (float) ((top + bottom) / 2.0D);
        float out = type == TransitionType.ROLL ? (float) (down ? bottom : top) : center;
        float in = type == TransitionType.ROLL ? (float) (down ? top : bottom) : center;
        if (type.fromTop()) out = in = (float) top;
        if (type.fromBottom()) out = in = (float) bottom;
        Vector3f[] pivotsOut = new Vector3f[total];
        Vector3f[] pivotsIn = new Vector3f[total];
        boolean own = type == TransitionType.BLINDS;
        for (int index = 0; index < total; index++) {
            pivotsOut[index] = new Vector3f(0.0F, own ? middles[index] : out, 0.0F);
            pivotsIn[index] = new Vector3f(0.0F, own ? middles[index] : in, 0.0F);
        }
        return new FoldLayout(frame, settings, board.style(), board.lineHeight(), lines, total, scale, rests, sizes,
                pivotsOut, pivotsIn, delays, barRest, width);
    }

    private void renderFold(PacketBoard board, AnimationSettings settings, AnimationState state, long now,
                            boolean refreshDue) {
        Fold.View view = folds.step(board.name(), state, now);
        Frame frame = view.page();
        if (frame == null) return;
        since(board, frame, settings, now);

        TransitionType type = settings.transition();
        FoldLayout layout = layout(board, settings, frame);
        List<String> lines = layout.lines;
        int total = layout.total;
        BarMode barMode = settings.bar().mode();
        if (board.rowCount() != total) lastText.keySet().removeIf(key -> key.startsWith(board.name() + "#"));
        board.ensureRows(total);
        board.trimTo(total);
        int opacity = settings.block(false) ? board.style().textOpacity() & 0xFF : 255;

        for (int index = 0; index < lines.size(); index++) {
            board.setRowLook(index, board.style());
            pushText(board, settings, index, lines.get(index), settings.block(false) ? frame : null, now, refreshDue);
        }

        List<Fold.Part> parts = layout.parts;
        if (barMode != BarMode.NONE) {
            foldBar(board, settings, state, view, frame, lines.size(), layout.barRest, layout.scale, layout.rests,
                    layout.sizes, now);
            for (int index = lines.size(); index < total; index++) {
                Fold.Part part = parts.get(index);
                if (part.rest() == layout.rests[index] && part.size() == layout.sizes[index]) continue;
                parts.set(index, new Fold.Part(index, layout.rests[index], layout.sizes[index],
                        layout.pivotsOut[index], layout.pivotsIn[index], layout.delays[index]));
            }
        }

        if (view.exited()) {
            board.playRowSound(settings.sound(), 0, Math.max(1, lines.size()));
            board.playCue(Sounds.get().transition(type.name(), settings.transitionSound()));
        }

        int textCount = lines.size();
        folds.move(board.name(), settings, parts, layout.width, now, new Fold.Sink() {
            @Override
            public void send(int index, Vector3f translation, Vector3f size, int duration, boolean rest) {
                send(index, translation, null, size, duration, rest);
            }

            @Override
            public void send(int index, Vector3f translation, Quaternion4f rotation, Vector3f size, int duration,
                             boolean rest) {
                if (rotation != null) board.setRotation(index, rotation);
                if (rest) {
                    board.setTransformAndOpacity(index, translation, size, 0, 0, index < textCount ? opacity : 255);
                } else {
                    board.setTransform(index, translation, size, 0, duration);
                }
            }
        });

        if (barMode == BarMode.BAR) runFill(board, state, view, settings.bar(), lines.size() + 1, layout.barRest,
                layout.scale, now);
    }

    private void since(PacketBoard board, Frame frame, AnimationSettings settings, long now) {
        if (shownFrame.get(board.name()) != frame) {
            shownFrame.put(board.name(), frame);
            shownSince.put(board.name(), now);
        }
        lively.put(board.name(), board.within(TextEffect.animateDistance()));
    }

    private TextEffect animated(PacketBoard board, String key) {
        if (board.flat()) return null;
        Effected row = effected.get(key);
        return row == null || row.split.body() == null ? null : row.split.effect();
    }

    String effect(PacketBoard board, AnimationSettings settings, int index, String line, long now) {
        String key = rowKey(board.name(), index);
        Effected row = effected.get(key);
        if (row == null || row.source != settings.textEffect() || row.line != line && !row.line.equals(line)) {
            row = new Effected(line, settings.textEffect());
            effected.put(key, row);
        }
        TextEffect effect = row.split.effect();
        if (effect == null || row.split.body() == null || board.flat()) return row.split.body();
        long elapsed = now - shownSince.getOrDefault(board.name(), now);
        boolean near = lively.getOrDefault(board.name(), true);
        if (!near && effect.type().settles() || effect.settled(row.length, elapsed)) return row.split.body();
        long frame = near ? effect.frame(elapsed) : 0L;
        if (row.out == null || row.step != frame) {
            long at = frame * effect.interval();
            if (near) effectSound(board, settings, effect, effect.step(at), row.out == null, now);
            row.out = effect.apply(row.glyphs, row.body, at);
            row.step = frame;
        }
        return row.out;
    }

    private void effectSound(PacketBoard board, AnimationSettings settings, TextEffect effect, long step,
                             boolean first, long now) {
        Sounds.Effect kind = switch (effect.type()) {
            case TYPEWRITER -> Sounds.Effect.TYPEWRITER;
            case COUNTER -> Sounds.Effect.COUNTER;
            case SCRAMBLE -> Sounds.Effect.SCRAMBLE;
            case BLINK -> Sounds.Effect.BLINK;
            default -> null;
        };
        if (kind == null) return;
        Sounds.EffectSound sound = Sounds.get().effect(kind, settings.textEffectSound());
        if (sound == null) return;
        boolean due = kind == Sounds.Effect.SCRAMBLE ? first : step % sound.every() == 0;
        if (!due) return;
        Long last = effectSounded.get(board.name());
        if (last != null && last == now) return;
        effectSounded.put(board.name(), now);
        board.playCue(sound.cue());
    }

    private void foldBar(PacketBoard board, AnimationSettings settings, AnimationState state, Fold.View view,
                         Frame frame, int index, Vector3f rest, float scale, Vector3f[] rests, Vector3f[] sizes,
                         long now) {
        BarSettings bar = settings.bar();
        String frameColor = bar.followFrameColor() ? firstColorOf(frame) : null;
        if (bar.mode() == BarMode.DOTS) {
            double progress = view.mode() == Fold.Mode.IDLE ? state.holdProgress(now)
                    : view.mode() == Fold.Mode.EXIT ? 1.0D : 0.0D;
            pushText(board, index, board.name() + "#bar",
                    BarRenderer.renderDots(bar, progress, bar.dotCount(), frameColor));
            board.setRowLook(index, board.style().backdrop(bar.backdrop(), bar.textShadow()));
            rests[index] = rest;
            sizes[index] = new Vector3f(scale, scale, scale);
            return;
        }
        String fill = frameColor == null ? bar.foreground() : TextFormat.recolor(bar.foreground(), frameColor);
        pushText(board, index, board.name() + "#bartrack", bar.background());
        pushText(board, index + 1, board.name() + "#barfill", fill);
        board.setRowLook(index, board.style().backdrop(bar.backdrop(), bar.textShadow()));
        board.setRowLook(index + 1, board.style().backdrop("transparent", bar.textShadow()));

        float thickness = (float) bar.thickness() * scale;
        float length = (float) bar.length() * scale;
        float fraction = switch (view.mode()) {
            case IDLE -> (float) state.holdProgress(now);
            case EXIT -> 1.0F;
            case GROW -> 0.0F;
        };
        rests[index] = centered(rest, length);
        sizes[index] = new Vector3f(length, thickness, 1.0F);
        rests[index + 1] = anchored(rest, fraction, bar, scale);
        sizes[index + 1] = scaleX(fraction, thickness, length);
    }

    private void runFill(PacketBoard board, AnimationState state, Fold.View view, BarSettings bar, int fillIndex,
                         Vector3f rest, float scale, long now) {
        if (view.mode() != Fold.Mode.IDLE || view.placing()) return;
        String key = board.name() + "#barfill!fold";
        Integer seen = barSerial.get(key);
        if (seen != null && seen == view.landings()) return;
        barSerial.put(key, view.landings());
        float thickness = (float) bar.thickness() * scale;
        float length = (float) bar.length() * scale;
        board.setTransform(fillIndex, anchored(rest, 1.0F, bar, scale), scaleX(1.0F, thickness, length), 0,
                ticks(state.holdLeft(now)));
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

    String rowKey(String boardName, int index) {
        String[] keys = rowKeys.get(boardName);
        if (keys == null || keys.length <= index) {
            String[] grown = new String[Math.max(index + 1, keys == null ? 8 : keys.length * 2)];
            if (keys != null) System.arraycopy(keys, 0, grown, 0, keys.length);
            keys = grown;
            rowKeys.put(boardName, keys);
        }
        String key = keys[index];
        if (key == null) {
            key = boardName + "#" + index;
            keys[index] = key;
        }
        return key;
    }

    public boolean resting(PacketBoard board, AnimationState state) {
        if (state.phase() != AnimationState.Phase.HOLDING || !folds.idle(board.name())) return false;
        for (int index = 0; index < board.rowCount(); index++) {
            if (tweens.has(rowKey(board.name(), index))) return false;
        }
        return true;
    }

    public void replay(String boardName, long now) {
        if (shownSince.containsKey(boardName)) shownSince.put(boardName, now);
    }

    public void forget(String boardName) {
        rowKeys.remove(boardName);
        lastSerial.remove(boardName);
        lastRefresh.remove(boardName);
        lastText.keySet().removeIf(key -> key.startsWith(boardName + "#"));
        armed.keySet().removeIf(key -> key.startsWith(boardName + "#"));
        barSerial.keySet().removeIf(key -> key.startsWith(boardName + "#"));
        tweens.forget(boardName + "#");
        folds.forget(boardName);
        layouts.remove(boardName);
        shownFrame.remove(boardName);
        shownSince.remove(boardName);
        lively.remove(boardName);
        effectSounded.remove(boardName);
        effected.keySet().removeIf(key -> key.startsWith(boardName + "#"));
        sounded.keySet().removeIf(key -> key.startsWith(boardName + "#"));
    }
}
