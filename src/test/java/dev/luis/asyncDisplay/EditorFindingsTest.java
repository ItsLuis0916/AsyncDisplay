package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.Tooltips;
import dev.luis.asyncDisplay.editor.Snap;
import dev.luis.asyncDisplay.npc.NpcSpec;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EditorFindingsTest {

    private static final Position RAW = new Position("world", 100.3D, 64.2D, -146.7D, 52.0F, 0.0F);

    @Test
    void theGridOnlySnapsWhatTheToolChanged() {
        Snap snap = new Snap(true, 0.5D, 15.0D);
        assertEquals(RAW, snap.apply(RAW, false, false));
        assertEquals(new Position("world", 100.3D, 64.2D, -146.7D, 45.0F, 0.0F), snap.apply(RAW, false, true));
        assertEquals(new Position("world", 100.5D, 64.0D, -146.5D, 52.0F, 0.0F), snap.apply(RAW, true, false));
    }

    @Test
    void thePositionTooltipListsWorldAndAllCoordinates() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (Reader reader = new InputStreamReader(getClass().getResourceAsStream("/gui/hologram.yml"),
                StandardCharsets.UTF_8)) {
            yaml.load(reader);
        }
        List<?> groups = yaml.getList("screens.position.summary");
        assertEquals("position.world\nposition.x \u00b7 position.y \u00b7 position.z",
                Tooltips.grouped(groups, key -> key));
        assertEquals("position.world", Tooltips.grouped(groups, key -> key.endsWith("world") ? key : null));
    }

    @Test
    void namesFollowTheBodyWithItsOwnTiming() {
        assertEquals(0, NpcSpec.followTicks(false, 0, 1.2F, 1.0F, 2));
        assertEquals(2, NpcSpec.followTicks(false, 0, 1.2F, 1.2F, 2));
        assertEquals(5, NpcSpec.followTicks(true, 5, 1.2F, 1.0F, 2));
        assertEquals(0.4D + 0.1D, new Attach("npc", 0.0D, 2.0D, 0.0D).lift(1.2F, 0.1D), 1.0E-6D);
        assertEquals(0.0D, new Attach("npc", 0.0D, 2.0D, 0.0D).lift(1.0F, 0.0D));
        assertEquals(1.8D + 0.3D + 0.54D, NpcSpec.nameTop(1.8D, 0.3D, 2, 0.27D, 1.0D), 1.0E-9D);
        assertEquals(0.0D, NpcSpec.nameTop(1.8D, 0.3D, 0, 0.27D, 1.0D));
    }
}
