package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.npc.NpcSpec;
import dev.luis.asyncDisplay.object.Placement;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.IntToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IngameFindingsTest {

    private static final double SPACING = 0.28D;
    private static final double TEXT_HEIGHT = 0.25D;

    @Test
    void newObjectsLandOnTheGround() {
        IntToDoubleFunction flat = block -> block < 64 ? block + 1 : Double.NaN;
        assertEquals(64.0D, Placement.ground(65.1D, 64, flat));
        assertEquals(64.0D, Placement.ground(62.4D, 64, flat));
        Map<Integer, Double> slab = Map.of(63, 63.5D);
        IntToDoubleFunction half = block -> slab.getOrDefault(block, Double.NaN);
        assertEquals(63.5D, Placement.ground(65.1D, 64, half));
        assertEquals(63.5D, Placement.ground(63.2D, 64, half));
        assertEquals(70.0D, Placement.ground(70.0D, 64, block -> Double.NaN));
    }

    @Test
    void sitEmoteUsesTheSittingNameHeight() {
        NpcSpec spec = NpcSpec.read(new YamlConfiguration(), 48.0F, 2.0D);
        double standing = spec.bodyHeight(1.8D, 1.0D);
        double sitting = spec.bodyHeight(1.8D, 0.7D);
        assertEquals(sitting * 2, standing * 2 + NpcSpec.nameLift(standing, sitting, 2, true), 1.0E-9D);
        assertEquals(0.0D, NpcSpec.nameLift(standing, sitting, 2, false));
        assertEquals(0.0D, NpcSpec.nameLift(sitting, sitting, 2, true));
        YamlConfiguration fixed = new YamlConfiguration();
        fixed.set("hitbox.height", 3.0D);
        assertEquals(3.0D, NpcSpec.read(fixed, 48.0F, 2.0D).bodyHeight(1.8D, 0.7D));
    }
}
