package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.rig.RigSettings;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.sound.SoundGate;
import dev.luis.asyncDisplay.sound.SoundTrack;
import dev.luis.asyncDisplay.sound.Sounds;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundViewTest {

    private static YamlConfiguration bundled(String name) throws Exception {
        try (Reader reader = new InputStreamReader(SoundViewTest.class.getResourceAsStream("/" + name),
                StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    @Test
    void cuesParseClampAndSwitchOff() {
        SoundCue cue = SoundCue.parse("minecraft:item.book.page_turn 0,4 1.1");
        assertEquals(new SoundCue("minecraft:item.book.page_turn", 0.4F, 1.1F), cue);
        assertEquals(2.0F, SoundCue.parse("minecraft:ui.toast.in 1 9").pitch());
        assertEquals(0.0F, SoundCue.parse("minecraft:ui.toast.in -3").volume());
        assertNull(SoundCue.parse("none"));
        assertNull(SoundCue.parse(""));
        assertNull(SoundCue.parse("bad!key 1 1"));
        assertTrue(SoundCue.off("none"));
        assertFalse(SoundCue.off(null));
        assertEquals(0.3F, SoundCue.of(Map.of("sound", "minecraft:block.anvil.use", "volume", 0.3)).volume());
    }

    @Test
    void trackPlaysEachCueOnceAcrossSkippedTicks() {
        SoundTrack track = SoundTrack.read(List.of(
                Map.of("at", 10, "sound", "minecraft:entity.player.attack.nodamage"),
                Map.of("at", 18, "sound", "minecraft:entity.player.attack.nodamage"),
                Map.of("at", -2, "sound", "minecraft:ui.toast.in"),
                Map.of("at", 4, "sound", "none")));
        assertEquals(2, track.cues().size());
        assertEquals(0, track.due(-1, 9, 48, false).size());
        assertEquals(1, track.due(9, 11, 48, false).size());
        assertEquals(0, track.due(10, 12, 48, false).size());
        assertEquals(2, track.due(-1, 40, 48, false).size());
        assertEquals(0, track.due(40, 40, 48, false).size());
        SoundTrack loop = SoundTrack.read(List.of(Map.of("at", 0, "sound", "minecraft:block.note_block.hat")));
        assertEquals(1, loop.due(-1, 0, 20, true).size());
        assertEquals(1, loop.due(15, 25, 20, true).size());
        assertEquals(0, loop.due(21, 39, 20, true).size());
        assertTrue(SoundTrack.read(null).isEmpty());
    }

    @Test
    void gateLimitsEachPlayerAlone() {
        SoundGate gate = new SoundGate(60L, 3);
        UUID one = UUID.randomUUID();
        UUID two = UUID.randomUUID();
        assertTrue(gate.allow(one, 1000L));
        assertFalse(gate.allow(one, 1030L));
        assertTrue(gate.allow(two, 1030L));
        assertTrue(gate.allow(one, 1100L));
        assertTrue(gate.allow(one, 1200L));
        assertFalse(gate.allow(one, 1300L));
        assertTrue(gate.allow(one, 2001L));
        gate.forget(one);
        assertTrue(gate.allow(one, 2010L));
    }

    @Test
    void bundledSoundsCoverEveryTransitionAndStayQuiet() throws Exception {
        YamlConfiguration config = bundled("config.yml");
        ConfigurationSection section = config.getConfigurationSection("sounds");
        Sounds sounds = Sounds.testing(section);
        for (TransitionType type : TransitionType.values()) {
            if (type == TransitionType.NONE) continue;
            SoundCue cue = sounds.transition(type.name(), null);
            assertNotNull(cue, type.name());
            assertTrue(cue.key().startsWith("minecraft:") && cue.volume() <= 0.6F, type.name());
        }
        assertNull(sounds.transition("FLIP", "none"));
        assertEquals("minecraft:block.bell.use", sounds.transition("FLIP", "minecraft:block.bell.use 0.2").key());
        assertEquals(2, sounds.effect(Sounds.Effect.TYPEWRITER, null).every());
        assertNull(sounds.effect(Sounds.Effect.BLINK, null));
        assertNotNull(sounds.effect(Sounds.Effect.BLINK, "minecraft:block.note_block.hat 0.1"));
        assertNull(sounds.effect(Sounds.Effect.COUNTER, "none"));
        assertTrue(section.getDouble("radius") <= 24.0D);
        assertTrue(section.getInt("max-per-second") <= 10);

        YamlConfiguration emotes = bundled("rig/emotes.yml");
        Map<String, Integer> expected = Map.of("clap", 4, "hammer", 3, "jump", 2, "sweep", 4, "wave", 2);
        expected.forEach((clip, count) -> assertEquals(count,
                SoundTrack.read(emotes.getMapList("emotes." + clip + ".sounds")).cues().size(), clip));
        for (String clip : emotes.getConfigurationSection("emotes").getKeys(false)) {
            int length = emotes.getInt("emotes." + clip + ".length", 40);
            for (SoundTrack.Timed timed : SoundTrack.read(emotes.getMapList("emotes." + clip + ".sounds")).cues()) {
                assertTrue(timed.at() <= length && timed.cue().key().startsWith("minecraft:"), clip);
                assertTrue(timed.cue().volume() <= 0.6F, clip);
            }
        }
        YamlConfiguration templates = bundled("templates.yml");
        for (String template : List.of("pop-look", "glow-look", "shake-click", "bounce-click", "pulse-look")) {
            assertTrue(templates.getMapList("templates." + template + ".reactions").stream()
                    .anyMatch(reaction -> "SOUND".equals(reaction.get("effect"))), template);
        }
    }

    @Test
    void viewDistanceStaysAtTheChosenDefault() throws Exception {
        YamlConfiguration config = bundled("config.yml");
        assertEquals(512, config.getIntegerList("limits.style.view-distance").get(1));
        RigSettings rig = RigSettings.read(config, "textures.minecraft.net");
        assertEquals(128.0D, rig.viewRange() * 64.0D * 0.5D, 1.0E-6D);
        assertTrue(rig.far(30 * 30, false));
        assertEquals(32.0D, config.getDouble("render.animate-distance"));
        assertEquals(32.0D, dev.luis.asyncDisplay.life.LifeSettings.read(config).idleDistance());

        assertEquals(0, config.getInt("render.send-view-distance"));
        assertEquals(0, HologramEngine.sendChunks(0, 8));
        assertEquals(0, HologramEngine.sendChunks(8, 8));
        assertEquals(16, HologramEngine.sendChunks(16, 8));
        assertEquals(32, HologramEngine.sendChunks(64, 8));
    }
}
