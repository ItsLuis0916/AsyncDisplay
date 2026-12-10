package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnfoldTest {

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(text);
        return config;
    }

    private static final String TEMPLATE = """
            page: [ "<white>More" ]
            transition: { type: ROLL, duration-millis: 400 }
            reactions:
              - { trigger: LOOK, effect: PAGE, value: 2 }
              - { trigger: LOOK_AWAY, effect: PAGE, value: 1 }
            """;

    @Test
    void plainTextBecomesTwoPagesThatTurnOnLook() throws Exception {
        YamlConfiguration config = yaml("""
                text: [ "Bob", "LOOK here" ]
                reactions:
                  - { trigger: CLICK, effect: SOUND, value: x }
                  - { trigger: LOOK, effect: PAGE, value: 3 }
                """);
        Unfold.apply(config, yaml(TEMPLATE));
        assertEquals(List.of(List.of("Bob", "LOOK here"), List.of("<white>More")), config.getList("pages"));
        assertFalse(config.getBoolean("page-click", true));
        List<Map<?, ?>> reactions = config.getMapList("reactions");
        assertEquals(3, reactions.size());
        assertEquals("SOUND", reactions.get(0).get("effect"));
        assertEquals("LOOK_AWAY", reactions.get(2).get("trigger"));
        assertTrue(Unfold.turns(config));
        assertEquals("ROLL", config.getString("animation.transition.type"));
        assertEquals(400, config.getInt("animation.transition.duration-millis"));
        assertTrue(Dialogs.personal(config));
    }

    @Test
    void existingPagesStayAndTheTimerStops() throws Exception {
        YamlConfiguration config = yaml("""
                pages:
                  - [ "one" ]
                  - [ "two" ]
                  - [ "three" ]
                page-every-seconds: 4
                animation:
                  transition: { type: ZOOM }
                """);
        Unfold.apply(config, yaml(TEMPLATE));
        assertEquals(3, config.getList("pages").size());
        assertFalse(config.contains("page-every-seconds"));
        assertEquals(2, config.getMapList("reactions").size());
        assertEquals("ZOOM", config.getString("animation.transition.type"));
        assertFalse(config.contains("animation.transition.duration-millis"));
    }
}
