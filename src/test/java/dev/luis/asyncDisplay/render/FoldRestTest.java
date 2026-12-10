package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.store.OldKeys;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FoldRestTest {

    private static final double LINE = 0.25D;
    private static final double SCALE = 1.45D;

    @Test
    void flipRestsWhereNoTransitionRests() throws Exception {
        for (String bar : List.of("NONE", "BAR")) {
            for (int lines : new int[]{1, 4, 10}) {
                double rows = top("SLIDE", true, "NONE", lines);
                assertEquals(rows, top("NONE", false, bar, lines), 1.0E-4D, "NONE " + lines);
                assertEquals(rows, top("FLIP", false, bar, lines), 1.0E-4D, "FLIP " + lines);
                assertEquals(rows, top("FLIP", true, bar, lines), 1.0E-4D, "FLIP merged " + lines);
            }
        }
    }

    private static double top(String type, boolean perLine, String bar, int lines) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(OldKeys.migrate("content: TEXT\nstyle: {scale: " + SCALE + "}\nanimation:\n"
                + "  enabled: true\n  transition: {type: " + type + "}\n  lines: {per-line: " + perLine + "}\n"
                + "  bar: {mode: " + bar + "}\n  frames:\n  - [" + String.join(", ", Collections.nCopies(lines, "a"))
                + "]\n"));
        HologramSpec spec = HologramSpec.read("a", config, 48.0F);
        PacketBoard board = new PacketBoard(null, "a", new Location(null, 0.0D, 0.0D, 0.0D), false, 0.28D);
        board.style(spec.style());
        board.metrics(Map.of(), LINE);
        if (LineMerge.mergeable(spec.animation(), spec.style(), LINE, 0.03D, board::visualRows)) {
            spec.animation().setPerLine(false);
            spec.animation().setMerged(true);
        }
        boolean single = spec.singleDisplay();
        double bottom = single ? spec.animation().blockOffset(lines, LINE) * SCALE
                : -(lines - 1) * spec.animation().rowSpacing() * SCALE;
        double lift = HologramEngine.anchor(spec, new HologramEngine.Bounds(bottom, LINE * SCALE));
        new BoardRenderer(() -> 1000L).render(board, spec.animation(), new AnimationState(spec.animation(), 0L), 0L);
        Field field = PacketBoard.class.getDeclaredField("rows");
        field.setAccessible(true);
        PacketDisplay first = (PacketDisplay) ((List<?>) field.get(board)).get(0);
        return lift + first.translation().getY() + (single ? lines : 1) * LINE * SCALE;
    }
}
