package dev.luis.asyncDisplay.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlMergeTest {

    private static final String V1 = """
            title: Old title
            label: View distance
            hint: Old hint
            gone: removed later
            fields:
              - { key: a, default: 512 }
            """;

    private static final String V2 = """
            title: New title
            label: Seen from up to
            hint: New hint
            fresh: added
            fields:
              - { key: a, default: 128 }
            """;

    @Test
    void untouchedValuesFollowTheShippedFileAndOwnEditsStay(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("gui/hologram.yml");
        Path shipped = folder.resolve(".shipped/gui/hologram.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, V1.replace("Old hint", "My own hint"));

        assertEquals(0, YamlMerge.apply(file, new StringReader(V1), shipped));
        assertTrue(Files.exists(shipped));

        assertEquals(5, YamlMerge.apply(file, new StringReader(V2), shipped));
        YamlConfiguration live = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("New title", live.getString("title"));
        assertEquals("Seen from up to", live.getString("label"));
        assertEquals("My own hint", live.getString("hint"));
        assertEquals("added", live.getString("fresh"));
        assertNull(live.get("gone"));
        assertEquals(128, live.getMapList("fields").get(0).get("default"));

        String saved = Files.readString(file);
        assertEquals(0, YamlMerge.apply(file, new StringReader(V2), shipped));
        assertEquals(saved, Files.readString(file));
    }

    @Test
    void withoutAShippedCopyOnlyMissingKeysAreAdded(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("messages.yml");
        Path shipped = folder.resolve(".shipped/messages.yml");
        Files.writeString(file, V1);
        assertEquals(1, YamlMerge.apply(file, new StringReader(V2), shipped));
        YamlConfiguration live = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("Old title", live.getString("title"));
        assertEquals("removed later", live.getString("gone"));
        assertEquals("added", live.getString("fresh"));
        assertFalse(Files.readString(shipped).contains("Old title"));
    }

    @Test
    void aBrokenFileIsLeftAloneAndReportedWithItsLine(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("messages.yml");
        Path shipped = folder.resolve(".shipped/messages.yml");
        Files.writeString(file, V1);
        YamlMerge.apply(file, new StringReader(V1), shipped);
        String broken = V1.replace("hint: Old hint", "hint: \"My hint\n  - wrong: [list");
        Files.writeString(file, broken);
        String baseline = Files.readString(shipped);

        YamlMerge.Broken error = assertThrows(YamlMerge.Broken.class,
                () -> YamlMerge.apply(file, new StringReader(V2), shipped));
        assertTrue(error.line() > 0);
        assertFalse(error.problem().isEmpty());
        assertEquals(broken, Files.readString(file));
        assertEquals(baseline, Files.readString(shipped));

        Files.writeString(file, V1.replace("Old hint", "My hint"));
        YamlMerge.apply(file, new StringReader(V2), shipped);
        YamlConfiguration live = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("New title", live.getString("title"));
        assertEquals("My hint", live.getString("hint"));
    }

    @Test
    void aMergedFileKeepsTheOneLineRowsAndOwnComments(@TempDir Path folder) throws Exception {
        String v1 = """
                screens:
                  look:
                    title: "Look"
                    actions: [ emotenear ]
                    fields:
                      - { key: look.enabled, type: bool, label: "Looks at players", default: false }
                      - { key: look.radius, type: number, label: "Within", default: 6, range: [ 1, 64, 1 ] }
                    lines:
                      - "<gray>first line"
                      - "<gray>second line"
                """;
        String v2 = v1.replace("label: \"Within\"", "label: \"Up to\"").replace("title: \"Look\"", "title: \"Looking\"");
        Path file = folder.resolve("gui/hologram.yml");
        Path shipped = folder.resolve(".shipped/gui/hologram.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, v1);
        YamlMerge.apply(file, new StringReader(v1), shipped);
        Files.writeString(file, "# my notes\n" + v1.replace("first line", "my first line"));

        assertEquals(2, YamlMerge.apply(file, new StringReader(v2), shipped));
        String text = Files.readString(file);
        assertTrue(text.contains("# my notes"), text);
        assertTrue(text.contains("actions: [emotenear]"), text);
        assertTrue(text.contains("- {key: look.radius, type: number, label: Up to, default: 6, range: [1, 64, 1]}"), text);
        assertTrue(text.contains("- <gray>my first line"), text);
        assertEquals(11, text.lines().count(), text);
        YamlConfiguration live = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("Looking", live.getString("screens.look.title"));
        assertEquals("<gray>my first line", live.getStringList("screens.look.lines").get(0));
    }
}
