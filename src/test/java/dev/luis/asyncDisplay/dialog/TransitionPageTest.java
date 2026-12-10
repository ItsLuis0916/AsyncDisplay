package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransitionPageTest {

    private static final Page PAGE = new Page("board", "transition", "animation", false, 0, null);

    private static ConfigurationSection screen(String name) throws Exception {
        try (Reader reader = new InputStreamReader(TransitionPageTest.class.getResourceAsStream("/gui/hologram.yml"),
                StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml.getConfigurationSection("screens." + name);
        }
    }

    private static YamlConfiguration board(String type, boolean click) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("""
                pages:
                  - [ "one" ]
                  - [ "two" ]
                page-click: %s
                page-every-seconds: 4
                animation:
                  transition: { type: %s }
                """.formatted(click, type));
        return config;
    }

    private static List<String> shown(ConfigurationSection screen, YamlConfiguration config) {
        return screen.getMapList("fields").stream().filter(field -> Dialogs.turnFits(field, config, PAGE))
                .map(field -> field.get("key") + ("transition.direction".equals(field.get("key"))
                        ? String.valueOf(field.get("options")) : ""))
                .toList();
    }

    private static long notes(ConfigurationSection screen, YamlConfiguration config) {
        return screen.getMapList("notes").stream().filter(note -> Dialogs.turnFits(note, config, PAGE)).count();
    }

    @Test
    void onlyFoldTypesAndNoneAreOfferedWithADescriptionEach() throws Exception {
        Map<?, ?> type = screen("transition").getMapList("fields").get(0);
        List<?> options = (List<?>) type.get("options");
        assertEquals("NONE", options.get(0));
        assertFalse(options.contains("SLIDE"));
        assertEquals(options.size(), ((Map<?, ?>) type.get("labels")).size());
        assertEquals(Boolean.TRUE, type.get("keep"));
    }

    @Test
    void sharedPagesShowTheDirectionOfTheChosenTypeOnly() throws Exception {
        ConfigurationSection screen = screen("transition");
        assertEquals(List.of("transition.type", "transition.duration-millis", "transition.direction[UP, DOWN]",
                "transition.sound"), shown(screen, board("ROLL", false)));
        assertTrue(shown(screen, board("CUBE", false)).contains("transition.direction[RIGHT, LEFT]"));
        assertEquals(4, shown(screen, board("PUSH", false)).size());
        assertEquals(3, shown(screen, board("ZOOM", false)).size());
        assertEquals(0, notes(screen, board("ROLL", false)));
    }

    @Test
    void clickedPagesHideTheDirectionAndSayItFollowsTheButton() throws Exception {
        ConfigurationSection screen = screen("transition");
        assertEquals(3, shown(screen, board("ROLL", true)).size());
        assertEquals(1, notes(screen, board("CUBE", true)));
        assertEquals(0, notes(screen, board("ZOOM", true)));
    }

    @Test
    void speedCurveSitsUnderMore() throws Exception {
        assertTrue(screen("transition").getMapList("fields").stream()
                .noneMatch(field -> "transition.easing".equals(field.get("key"))));
        assertEquals("transition.easing", screen("transitionmore").getMapList("fields").get(0).get("key"));
        assertTrue(screen("slide") == null && screen("timing") == null && screen("fade") == null);
    }
}
