package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.sound.SoundCue;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundPickerTest {

    private static final YamlConfiguration GUI = YamlConfiguration.loadConfiguration(new InputStreamReader(
            SoundPickerTest.class.getClassLoader().getResourceAsStream("gui/hologram.yml"), StandardCharsets.UTF_8));

    private static List<SoundPicker.Group> groups() {
        return SoundPicker.groups(GUI.getMapList("sound-groups"));
    }

    @Test
    void everyListedSoundExistsAndParses() throws Exception {
        Set<String> names = new HashSet<>();
        for (java.lang.reflect.Field field : Class.forName("org.bukkit.Sound", false,
                SoundPickerTest.class.getClassLoader()).getFields()) {
            names.add(field.getName());
        }
        assertTrue(names.contains("ENTITY_PLAYER_LEVELUP"));
        for (SoundPicker.Group group : groups()) {
            for (String key : group.sounds()) {
                assertTrue(names.contains(key.replace('.', '_').toUpperCase(Locale.ROOT)), key);
                SoundCue cue = SoundCue.parse(key);
                assertNotNull(cue, key);
                assertEquals(key, cue.key());
            }
        }
    }

    @Test
    void noSoundIsListedTwiceAndEveryGroupHasAnIcon() {
        Set<String> seen = new HashSet<>();
        for (SoundPicker.Group group : groups()) {
            assertTrue(GUI.isString("symbols.soundgroup." + group.key()), group.key());
            for (String key : group.sounds()) assertTrue(seen.add(key), key);
        }
        assertTrue(groups().size() >= 5);
    }

    @Test
    void emptyGroupsAreLeftOut() {
        List<Map<?, ?>> spec = new ArrayList<>();
        spec.add(Map.of("key", "a", "label", "A", "about", "x", "sounds", List.of()));
        spec.add(Map.of("key", "b", "label", "B", "about", "y", "sounds", List.of("UI.Button.Click")));
        List<SoundPicker.Group> groups = SoundPicker.groups(spec);
        assertEquals(1, groups.size());
        assertEquals(List.of("ui.button.click"), groups.get(0).sounds());
    }

    @Test
    void namesAreReadable() {
        assertEquals("Player levelup", SoundPicker.name("entity.player.levelup"));
        assertEquals("Note block pling", SoundPicker.name("block.note_block.pling"));
        assertEquals("Button click", SoundPicker.name("minecraft:ui.button.click"));
        assertEquals("Rain", SoundPicker.name("weather.rain"));
        assertEquals("Solo", SoundPicker.name("solo"));
    }

    @Test
    void pickingKeepsTypedVolumeAndPitch() {
        assertEquals("ui.button.click 0.5 1.5", SoundPicker.with("entity.cat.meow 0.5 1.5", "ui.button.click"));
        assertEquals("ui.button.click 0.5", SoundPicker.with("entity.cat.meow 0.5", "ui.button.click"));
        assertEquals("ui.button.click", SoundPicker.with("entity.cat.meow", "ui.button.click"));
        assertEquals("ui.button.click", SoundPicker.with("", "ui.button.click"));
        assertEquals("ui.button.click", SoundPicker.with(null, "ui.button.click"));
        assertEquals("ui.button.click", SoundPicker.with("none 0.5 1", "ui.button.click"));
    }

    @Test
    void theCurrentKeyIsFoundWithoutNamespace() {
        assertEquals("entity.cat.meow", SoundPicker.key("Minecraft:entity.cat.meow 1 1"));
        assertEquals("", SoundPicker.key("  "));
        assertEquals("", SoundPicker.key(null));
    }
}
