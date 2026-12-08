package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObjectPageTest {

    private static YamlConfiguration gui() throws Exception {
        try (InputStreamReader reader = new InputStreamReader(
                ObjectPageTest.class.getClassLoader().getResourceAsStream("gui/hologram.yml"), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    @Test
    void stepIsTheLastPartOfTheTitle() {
        assertEquals("Offset", Dialogs.lastStep("{name} ▷ Follows ▷ Offset"));
        assertEquals("Style", Dialogs.lastStep("{name} ▷ Style"));
        assertEquals("", Dialogs.lastStep("{name}"));
    }

    @Test
    void objectPagesHoldAtMostSixAreas() throws Exception {
        ConfigurationSection screens = gui().getConfigurationSection("screens");
        for (String root : List.of("main", "npc", "model", "menu")) {
            ConfigurationSection screen = screens.getConfigurationSection(root);
            List<String> labels = screen.getMapList("links").stream().map(link -> String.valueOf(link.get("label")))
                    .distinct().toList();
            assertTrue(labels.size() <= 6, root + " " + labels);
            assertEquals("More", labels.getLast(), root);
            assertTrue(labels.contains("Position") && labels.contains("Look"), root);
            assertTrue(screen.getStringList("actions").isEmpty(), root);
            assertFalse(screen.contains("extra-links") || screen.contains("life-links"), root);
            for (Map<?, ?> link : screen.getMapList("links")) {
                assertTrue(screens.contains(String.valueOf(link.get("form"))), root + " " + link);
            }
        }
        assertTrue(screens.getMapList("npc.links").stream().anyMatch(link -> "Emotes".equals(link.get("label"))));
        assertTrue(screens.getMapList("main.links").stream().noneMatch(link -> "Emotes".equals(link.get("label"))));
    }

    @Test
    void everyScreenTitleEndsInAStep() throws Exception {
        YamlConfiguration gui = gui();
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        for (String name : screens.getKeys(false)) {
            if (List.of("main", "npc", "model", "menu").contains(name)) continue;
            assertFalse(Dialogs.lastStep(screens.getString(name + ".title", "")).isEmpty(), name);
        }
        for (String page : List.of("emotes", "lines", "versions", "copy", "templates", "savetemplate", "delete",
                "attachpick")) {
            assertFalse(gui.getString("paths.pages." + page + ".label", "").isEmpty(), page);
        }
    }
}
