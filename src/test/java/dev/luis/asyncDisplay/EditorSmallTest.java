package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.Labels;
import dev.luis.asyncDisplay.npc.NpcSpec;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorSmallTest {

    private static Map<?, ?> field(String screen, String key) {
        YamlConfiguration gui = YamlConfiguration.loadConfiguration(new InputStreamReader(Objects.requireNonNull(
                EditorSmallTest.class.getResourceAsStream("/gui/hologram.yml")), StandardCharsets.UTF_8));
        return gui.getMapList("screens." + screen + ".fields").stream()
                .filter(spec -> key.equals(spec.get("key"))).findFirst().orElseThrow();
    }

    @Test
    void unknownEntityTypeStaysSelectable() {
        Map<?, ?> spec = field("npclook", "entity");
        assertEquals("option", spec.get("type"));
        assertEquals(Boolean.TRUE, spec.get("keep"));
        List<String> options = ((List<?>) spec.get("options")).stream().map(String::valueOf).toList();
        assertEquals("minecraft:player", options.getFirst());

        List<String> unknown = Labels.kept(options, "other:thing");
        assertEquals("other:thing", unknown.getLast());
        assertEquals(options.size() + 1, unknown.size());

        List<String> shortForm = Labels.kept(options, "ZOMBIE");
        assertTrue(shortForm.contains("ZOMBIE"));
        assertEquals(options.size(), shortForm.size());
        assertEquals(options, Labels.kept(options, ""));
    }

    @Test
    void constantGlowDefaultsToAquaInCodeAndDialog() {
        assertEquals("aqua", field("npcstyle", "glow.color").get("default"));
        assertEquals("aqua", NpcSpec.read(new YamlConfiguration(), 48.0F, 2.0D).glowColor());
    }
}
