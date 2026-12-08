package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmotesPageTest {

    private static final ConfigurationSection LAYOUT = YamlConfiguration.loadConfiguration(new InputStreamReader(
                    EmotesPageTest.class.getClassLoader().getResourceAsStream("gui/hologram.yml"), StandardCharsets.UTF_8))
            .getConfigurationSection("emote-page");
    private static final List<EmotesPage.Slot> SLOTS = EmotesPage.slots(LAYOUT);

    private static EmotesPage.Slot slot(String key) {
        return EmotesPage.slot(SLOTS, EmotesPage.PREFIX + key);
    }

    private static YamlConfiguration npc(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return config;
    }

    @Test
    void fixedMoments() {
        assertEquals(List.of("standing", "every", "near", "look", "click"), SLOTS.stream().map(EmotesPage.Slot::key).toList());
        assertTrue(slot("standing").keyed());
        assertFalse(slot("standing").shows(false));
        assertTrue(slot("every").shows(false));
        assertFalse(slot("near").keyed());
        assertNull(EmotesPage.slot(SLOTS, "reactions.0.value"));
    }

    @Test
    void slotsReadAndWriteTheOldPlaces() throws Exception {
        YamlConfiguration config = npc("""
                type: NPC
                rig: { enabled: true, idle: breathe }
                emote: { idle: NONE }
                reactions:
                - { trigger: LOOK, effect: GLOW }
                - { trigger: NEAR, effect: EMOTE, value: wave }
                - { trigger: RIGHT_CLICK, effect: EMOTE, value: nod }
                """);
        assertEquals("breathe", EmotesPage.current(config, slot("standing"), "breathe", "none"));
        assertEquals("", EmotesPage.current(config, slot("every"), "breathe", "none"));
        assertEquals("wave", EmotesPage.current(config, slot("near"), "breathe", "none"));
        assertEquals("nod", EmotesPage.current(config, slot("click"), "breathe", "none"));
        assertEquals("", EmotesPage.current(config, slot("look"), "breathe", "none"));
        assertEquals(Set.of(1, 2), EmotesPage.owned(config.getMapList("reactions"), SLOTS));

        EmotesPage.apply(config, slot("look"), "glance");
        EmotesPage.apply(config, slot("near"), "bow");
        EmotesPage.apply(config, slot("click"), null);
        EmotesPage.apply(config, slot("standing"), null);
        EmotesPage.apply(config, slot("every"), "yawn");
        List<Map<?, ?>> reactions = config.getMapList("reactions");
        assertEquals(3, reactions.size());
        assertEquals("bow", reactions.get(1).get("value"));
        assertEquals("LOOK", reactions.get(2).get("trigger"));
        assertEquals("glance", reactions.get(2).get("value"));
        assertEquals("none", config.getString("rig.idle"));
        assertEquals("", EmotesPage.current(config, slot("standing"), "breathe", "none"));
        assertEquals("yawn", config.getString("emote.idle"));
        EmotesPage.apply(config, slot("every"), null);
        assertFalse(config.contains("emote.idle"));
        assertFalse(reactions.stream().anyMatch(reaction -> "nod".equals(reaction.get("value"))));
    }
}
