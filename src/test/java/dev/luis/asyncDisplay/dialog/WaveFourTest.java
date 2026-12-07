package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void mixedColourStaysUntilSomethingIsPicked() {
        ColorChoice mixed = new ColorChoice(GroupChoice.MIXED, "");
        assertNull(mixed.changed(GroupChoice.MIXED, ""));
        assertNull(mixed.changed(ColorChoice.CUSTOM, ""));
        assertEquals("transparent", mixed.changed("transparent", ""));
        assertEquals("#FF00BFFC", mixed.changed(GroupChoice.MIXED, "#FF00BFFC"));
    }

    @Test
    void favouriteButtonSaysWhatItDoes() throws Exception {
        YamlConfiguration messages = load("messages.yml");
        assertEquals("Add to favourites", messages.getString("dialog.button.favorite"));
        assertEquals("Remove from favourites", messages.getString("dialog.button.unfavorite"));
    }

    @Test
    void mainMenuReachesPacksAndStatistics() throws Exception {
        assertTrue(ObjectList.HOME.containsAll(List.of("packs", "stats")));
        YamlConfiguration messages = load("messages.yml");
        YamlConfiguration gui = load("gui/hologram.yml");
        for (String id : List.of("packs", "stats", "newnpc", "done", "playeffect")) {
            assertNotNull(messages.getString("dialog.button." + id), id);
            assertNotNull(gui.getString("symbols.button." + id), id);
            assertTrue(gui.getStringList("tooltips.button." + id).size() >= 2, id);
        }
        assertEquals("Play sound", messages.getString("dialog.button.playsound"));
    }

    @Test
    void clickHintSitsNextToReactions() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        for (String screen : List.of("main", "npc", "model")) {
            List<Map<?, ?>> links = gui.getMapList("screens." + screen + ".life-links");
            assertTrue(links.stream().anyMatch(link -> "clickhint".equals(link.get("form"))), screen);
        }
        assertEquals(List.of("playeffect"), gui.getStringList("screens.texteffect.actions"));
    }
}
