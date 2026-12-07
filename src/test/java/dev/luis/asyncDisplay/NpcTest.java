package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.config.YamlMerge;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.object.Placement;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NpcTest {

    private static final String JAR = """
            # jar comment
            prefix: new
            dialog:
              button:
                save: Save
                trigger: Play
            forms:
              main:
                links:
                  - { form: a }
            """;

    @Test
    void mergeAddsMissingKeysAndKeepsValues(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("messages.yml");
        Files.writeString(file, """
                # my own comment
                prefix: mine # inline
                dialog:
                  button:
                    save: Speichern
                """);
        assertEquals(2, YamlMerge.apply(file, new StringReader(JAR)));
        YamlConfiguration merged = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("mine", merged.getString("prefix"));
        assertEquals("Speichern", merged.getString("dialog.button.save"));
        assertEquals("Play", merged.getString("dialog.button.trigger"));
        assertEquals(1, merged.getMapList("forms.main.links").size());
        assertTrue(Files.readString(file).contains("# my own comment"));
        String saved = Files.readString(file);
        assertEquals(0, YamlMerge.apply(file, new StringReader("# other\n" + JAR)));
        assertEquals(saved, Files.readString(file));
    }

    @Test
    void mergeLeavesBrokenAndRetypedFilesAlone(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("config.yml");
        Files.writeString(file, "prefix: [broken");
        assertThrows(YamlMerge.Broken.class, () -> YamlMerge.apply(file, new StringReader(JAR)));
        assertEquals("prefix: [broken", Files.readString(file));
        Files.writeString(file, "prefix: x\ndialog: off-on-purpose\nforms: {}\n");
        YamlMerge.apply(file, new StringReader(JAR));
        assertEquals("off-on-purpose", YamlConfiguration.loadConfiguration(file.toFile()).getString("dialog"));
    }

    @Test
    void noOptionListTurnsIntoABoolean() throws Exception {
        try (Reader reader = new InputStreamReader(
                NpcTest.class.getResourceAsStream("/gui/hologram.yml"), StandardCharsets.UTF_8)) {
            ConfigurationSection forms = YamlConfiguration.loadConfiguration(reader).getConfigurationSection("screens");
            for (String name : forms.getKeys(false)) {
                for (Map<?, ?> field : forms.getConfigurationSection(name).getMapList("fields")) {
                    if (!(field.get("options") instanceof List<?> options)) continue;
                    for (Object option : options) assertTrue(option instanceof String, name + " " + options);
                }
            }
        }
        assertEquals("OFF", Dialogs.option(false));
        assertEquals("ON", Dialogs.option(true));
    }

    @Test
    void pathInterpolatesPositionAndHeading() {
        List<WalkPath.Point> points = List.of(new WalkPath.Point(0, 64, 0, 1000), new WalkPath.Point(10, 64, 0, 0));
        WalkPath path = new WalkPath(points, 5.0D, WalkPath.Mode.LOOP, 33.0F);
        assertFalse(path.at(500).moving());
        assertEquals(0.0D, path.at(500).x());
        assertEquals(5.0D, path.at(2000).x(), 1.0E-9D);
        assertEquals(-90.0F, path.at(2000).yaw(), 1.0E-4F);
        assertEquals(5.0D, path.at(4000).x(), 1.0E-9D);
        assertEquals(90.0F, path.at(4000).yaw(), 1.0E-4F);
        assertEquals(path.at(2000).x(), path.at(2000 + 5000).x(), 1.0E-9D);
    }

    @Test
    void loopClosesAndBounceReturns() {
        List<WalkPath.Point> points = List.of(new WalkPath.Point(0, 0, 0, 0), new WalkPath.Point(10, 0, 0, 0),
                new WalkPath.Point(10, 0, 10, 0));
        WalkPath loop = new WalkPath(points, 10.0D, WalkPath.Mode.LOOP, 0.0F);
        WalkPath bounce = new WalkPath(points, 10.0D, WalkPath.Mode.BOUNCE, 0.0F);
        assertEquals(0.0F, loop.at(1500).yaw(), 1.0E-4F);
        assertEquals(7.5D, loop.at(2354).x(), 0.01D);
        assertEquals(5.0D, bounce.at(2500).z(), 1.0E-9D);
        assertEquals(10.0D, bounce.at(2500).x(), 1.0E-9D);
        assertEquals(180.0F, Math.abs(bounce.at(2500).yaw()), 1.0E-4F);
        assertEquals(5.0D, bounce.at(3500).x(), 1.0E-9D);
    }

    @Test
    void waypointsParseAndMoveWithTheObject() {
        assertNull(WalkPath.parse("1 2"));
        assertNull(WalkPath.parse("1 2 x"));
        assertNull(WalkPath.parse("1 2 3 -5"));
        assertEquals(new WalkPath.Point(1.5D, 2, 3, 250), WalkPath.parse(" 1.5 2 3 250 "));
        YamlConfiguration config = new YamlConfiguration();
        new Position("world", 0, 0, 0, 0, 0).write(config);
        config.set("path.points", List.of("1 64 1 0", "5 64 1 100"));
        Placement.move(config, new Position("world", 11, 70, 1, 0, 0));
        assertEquals(List.of("11.0 70.0 1.0 0", "15.0 70.0 1.0 100"), config.getStringList("path.points"));
    }

    @Test
    void skinSourcesAreRecognised() {
        assertEquals(SkinSource.Type.NONE, SkinSource.parse("").type());
        assertEquals(SkinSource.Type.NONE, SkinSource.parse("none").type());
        assertEquals(SkinSource.Type.VIEWER, SkinSource.parse("Viewer").type());
        assertEquals(new SkinSource(SkinSource.Type.NAME, "Notch"), SkinSource.parse("Notch"));
        assertEquals(new SkinSource(SkinSource.Type.NAME, "viewer"), SkinSource.parse("name:viewer"));
        assertEquals(SkinSource.Type.URL, SkinSource.parse("https://example.org/skin.png").type());
        assertEquals(SkinSource.Type.TEMPLATE, SkinSource.parse("%player%").type());
        assertNull(SkinSource.parse("https://"));
        assertNull(SkinSource.parse("not a name"));
        assertNull(SkinSource.parse("seventeen_letters_x"));
    }

    @Test
    void emotesRunForTheirDuration() {
        Emote.Timing timing = new Emote.Timing(20, 6, 60.0F);
        int swings = 0;
        long previous = -1;
        for (long tick = 0; tick < 20; tick++) {
            Emote.Frame frame = Emote.WAVE.frame(timing, previous, tick);
            assertFalse(frame.done());
            if (frame.swing()) swings++;
            previous = tick;
        }
        assertEquals(4, swings);
        assertTrue(Emote.WAVE.frame(timing, 19, 20).done());
        assertTrue(Emote.SWING.frame(timing, -1, 0).swing());
        assertFalse(Emote.SWING.frame(timing, 0, 7).swing());
        assertTrue(Emote.SIT.frame(timing, -1, 10).sit());
        assertFalse(Emote.SIT.frame(timing, 19, 25).sit());
        assertEquals(60.0F, Emote.LOOK_AROUND.frame(timing, 4, 5).yawOffset(), 1.0E-3F);
        assertEquals(-60.0F, Emote.LOOK_AROUND.frame(timing, 14, 15).yawOffset(), 1.0E-3F);
        assertEquals(Emote.LOOK_AROUND, Emote.parse("look-around"));
        assertNull(Emote.parse("NONE"));
    }
}
