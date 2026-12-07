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
}
