package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.animation.Direction;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.Stagger;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.animation.Tweens;
import dev.luis.asyncDisplay.rig.RigSettings;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Fix19Test {

    private static final long DELAY = 120L;
    private static final double SPACING = 0.28D;

    private static AnimationSettings tips() {
        AnimationSettings settings = new AnimationSettings("tips");
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionDirection(Direction.UP);
        settings.setTransitionMillis(500L);
        settings.setTransitionDistance(0.45D);
        settings.setKeepUnchanged(true);
        settings.setRowDelayMillis(DELAY);
        settings.setRowSpacing(SPACING);
        settings.bar().setMode(BarMode.BAR);
        for (String tip : List.of("a", "b", "c")) {
            settings.frames().add(new Frame(List.of("TIPS", "[Server Hologram]", " ", "tip " + tip,
                    "more " + tip, " "), 6000L));
        }
        return settings;
    }

    private static PacketBoard board() {
        PacketBoard board = new PacketBoard(null, "tips", new Location(null, 0.0D, 0.0D, 0.0D), false, SPACING);
        board.style(DisplayStyle.read(new YamlConfiguration(), 48.0F));
        board.metrics(Map.of(), 0.25D);
        return board;
    }

    private static PacketDisplay row(PacketBoard board, int index) throws ReflectiveOperationException {
        Field field = PacketBoard.class.getDeclaredField("rows");
        field.setAccessible(true);
        return (PacketDisplay) ((List<?>) field.get(board)).get(index);
    }

    @Test
    void onlyChangingTextRowsTakeAStaggerSlot() {
        AnimationSettings settings = tips();
        Frame frame = settings.frames().getFirst();
        for (int index : new int[]{0, 1, 2, 5}) assertTrue(Stagger.fixed(settings, frame, index), "row " + index);
        assertFalse(Stagger.fixed(settings, frame, 3));
        assertFalse(Stagger.fixed(settings, frame, 4));
        assertEquals(0, Stagger.rank(settings, frame, 3));
        assertEquals(1, Stagger.rank(settings, frame, 4));
        assertEquals(2, Stagger.moving(settings, frame));
        assertEquals(5, Stagger.textRows(frame.lines()));

        settings.setKeepUnchanged(false);
        assertEquals(3, Stagger.rank(settings, frame, 4));
        assertEquals(4, Stagger.moving(settings, frame));
    }

    @Test
    void boardMovesTheFirstChangingRowWhileTheSecondWaitsAndTheHeaderStays() throws Exception {
        AnimationSettings settings = tips();
        settings.setRowStartOffset(0.0D);
        PacketBoard board = board();
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        long cycle = 3L * (6000L + 500L + Tweens.TAIL_MILLIS);
        long base = cycle * 10L;
        AnimationState state = new AnimationState(settings, base);
        long now = base;
        for (; now <= base + 6000L; now += 50L) {
            state.advance(now);
            renderer.render(board, settings, state, now);
            if (state.phase() == AnimationState.Phase.EXITING) break;
        }
        assertEquals(AnimationState.Phase.EXITING, state.phase());
        float header = row(board, 0).translation().getY();
        float first = row(board, 3).translation().getY();
        float second = row(board, 4).translation().getY();
        assertEquals(0.0F, header, 1.0E-6F);
        assertNotEquals((float) (-3 * SPACING), first, 1.0E-4F);
        assertEquals((float) (-4 * SPACING), second, 1.0E-4F);
    }

    @Test
    void barSitsRightUnderTheLastTextRowNotUnderTrailingBlankRows() throws Exception {
        for (double thickness : new double[]{1.0D, 4.0D}) {
            AnimationSettings settings = tips();
            settings.setRowStartOffset(0.0D);
            settings.bar().setOffsetY(0.0D);
            settings.bar().setThickness(thickness);
            PacketBoard board = board();
            new BoardRenderer(() -> 1000L).render(board, settings, new AnimationState(settings, 0L), 0L);
            assertEquals(8, board.rowCount());
            double drift = (thickness - 1.0D) * 0.25D * 0.5D;
            assertEquals((float) (-5 * SPACING - drift), row(board, 6).translation().getY(), 1.0E-5F);
            assertEquals((float) thickness, row(board, 6).scale().getY(), 1.0E-5F);
        }
    }

    @Test
    void farViewersSwitchToThePlainNpcWithHysteresis() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("npc: {rig: {lod-distance: 24, lod-hysteresis: 4}}");
        RigSettings rig = RigSettings.read(config, "");
        assertEquals(4.0D, rig.lodHysteresis());

        boolean far = false;
        List<Boolean> walk = new ArrayList<>();
        double[] path = {10, 23, 24, 24.5, 30, 60, 30, 23, 21, 20.5, 19.5, 10, 23.9, 24.1};
        for (double distance : path) {
            far = rig.far(distance * distance, far);
            walk.add(far);
        }
        assertEquals(List.of(false, false, false, true, true, true, true, true, true, true, false, false, false,
                true), walk);

        int flips = 0;
        far = false;
        for (int step = 0; step < 200; step++) {
            double distance = 24.0D + Math.sin(step) * 1.5D;
            boolean next = rig.far(distance * distance, far);
            if (next != far) flips++;
            far = next;
        }
        assertTrue(flips <= 1, "flips " + flips);

        config.loadFromString("npc: {rig: {lod-distance: 0}}");
        assertFalse(RigSettings.read(config, "").far(1.0E9D, false));
    }
}
