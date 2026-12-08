package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmotePickerTest {

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                EmotePickerTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    @Test
    void everyEmoteSitsInExactlyOneNamedGroupWithIconAndSentence() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        Emote.register(library.fallbacks(), library.loops());
        try {
            YamlConfiguration gui = load("gui/hologram.yml");
            YamlConfiguration messages = load("messages.yml");
            List<Map<?, ?>> spec = gui.getMapList("emote-groups");
            List<Emote> all = List.of(Emote.values());
            List<EmotePicker.Group> groups = EmotePicker.groups(spec, all);
            assertEquals(List.of("gestures", "dances", "sitting", "tools", "posture"),
                    groups.stream().map(EmotePicker.Group::key).toList());
            List<Emote> seen = new ArrayList<>();
            for (EmotePicker.Group group : groups) {
                assertTrue(gui.isString("symbols.emotegroup." + group.key()), group.key());
                for (Emote emote : group.emotes()) {
                    assertFalse(seen.contains(emote), emote.key());
                    seen.add(emote);
                    assertTrue(messages.isString("dialog.emote-about." + emote.key()), emote.key());
                    assertTrue(gui.isString("symbols.emote." + emote.key()), emote.key());
                }
            }
            assertEquals(all.size(), seen.size());
            assertTrue(gui.isString("symbols.emotegroup." + EmotePicker.OTHER));
        } finally {
            Emote.register(Map.of());
        }
    }

    @Test
    void modesHideLoopsOrRigOnlyAndUnknownEmotesGoToOther() throws Exception {
        Emote.register(Map.of("wiggle", "wave", "spin", "none"), java.util.Set.of("spin"));
        try {
            List<Map<?, ?>> spec = load("gui/hologram.yml").getMapList("emote-groups");
            List<Emote> all = List.of(Emote.values());
            List<Emote> reaction = EmotePicker.shown(EmotePicker.Mode.REACTION, all, true);
            assertTrue(reaction.contains(Emote.parse("wiggle")));
            assertFalse(reaction.contains(Emote.parse("spin")));
            assertTrue(EmotePicker.shown(EmotePicker.Mode.IDLE, all, true).contains(Emote.parse("spin")));
            assertFalse(EmotePicker.shown(EmotePicker.Mode.IDLE, all, false).contains(Emote.parse("wiggle")));

            List<EmotePicker.Group> groups = EmotePicker.groups(spec, reaction);
            EmotePicker.Group other = groups.getLast();
            assertEquals(EmotePicker.OTHER, other.key());
            assertEquals(List.of(Emote.parse("wiggle")), other.emotes());
            assertEquals(groups.size() - 1, EmotePicker.index(groups, Emote.parse("wiggle")));
            assertEquals(0, EmotePicker.index(groups, null));

            assertEquals(EmotePicker.Mode.IDLE, EmotePicker.mode(Map.of("emotes", true, "default", "NONE")));
            assertEquals(EmotePicker.Mode.REACTION, EmotePicker.mode(Map.of("emotes", true)));
            assertEquals(EmotePicker.Mode.CLIP, EmotePicker.mode(Map.of("clips", true, "default", "breathe")));
        } finally {
            Emote.register(Map.of());
        }
    }

    @Test
    void emotesLiveOnOnePage() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        for (String screen : List.of("npcbehaviour", "npcrig")) {
            for (Map<?, ?> field : gui.getMapList("screens." + screen + ".fields")) {
                assertFalse(String.valueOf(field.get("key")).matches("emote[.]idle|rig[.]idle"), screen);
            }
        }
        assertFalse(gui.getStringList("reaction-page.effects").contains("EMOTE"));
        assertTrue(gui.getMapList("screens.npc.life-links").stream().anyMatch(link -> "emotes".equals(link.get("form"))));
        assertTrue(gui.isString("symbols.button.rigon"));
    }
}
