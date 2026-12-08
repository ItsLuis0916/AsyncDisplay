package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaveFourTest {

    private static YamlConfiguration load(String name) throws Exception {
        try (InputStreamReader reader = new InputStreamReader(
                WaveFourTest.class.getClassLoader().getResourceAsStream(name), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    @Test
    void removedFeaturesLeaveNoButtons() throws Exception {
        YamlConfiguration messages = load("messages.yml");
        YamlConfiguration gui = load("gui/hologram.yml");
        for (String id : List.of("packs", "stats", "newnpc", "favorite", "unfavorite", "select", "selection",
                "together", "groupvisible", "exportpack", "exportgroup", "spawn", "spawncreate")) {
            assertFalse(ObjectList.HOME.contains(id), id);
            assertNull(messages.getString("dialog.button." + id), id);
            assertNull(gui.getString("symbols.button." + id), id);
            assertTrue(gui.getStringList("tooltips.button." + id).isEmpty(), id);
        }
        for (String id : List.of("done", "playeffect")) {
            assertNotNull(messages.getString("dialog.button." + id), id);
            assertNotNull(gui.getString("symbols.button." + id), id);
            assertTrue(gui.getStringList("tooltips.button." + id).size() >= 2, id);
        }
        assertEquals("Play sound", messages.getString("dialog.button.playsound"));
    }

    @Test
    void clicksLiveOnlyInReactions() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        for (String screen : List.of("main", "npc", "model")) {
            List<Map<?, ?>> links = gui.getMapList("screens." + screen + ".links");
            assertTrue(links.stream().anyMatch(link -> "reactions".equals(link.get("form"))), screen);
        }
        for (String screen : List.of("more", "npcmore", "modelmore", "reactions")) {
            List<Map<?, ?>> links = gui.getMapList("screens." + screen + ".links");
            assertTrue(links.stream().noneMatch(link -> "clickhint".equals(link.get("form"))), screen);
        }
        assertEquals(List.of("playeffect"), gui.getStringList("screens.texteffect.actions"));
    }
}
