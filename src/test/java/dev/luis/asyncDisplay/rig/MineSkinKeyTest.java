package dev.luis.asyncDisplay.rig;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineSkinKeyTest {

    private static final String KEY = "test-key-0123456789abcdef";

    private static YamlConfiguration write(Path folder, String text) throws Exception {
        Files.writeString(folder.resolve("config.yml"), text, StandardCharsets.UTF_8);
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(text);
        return config;
    }

    private static String config(String extra) {
        return """
                # top comment
                npc:
                  rig:
                    # the key lives in its own file
                %s    mineskin-url: "https://api.mineskin.org/v2/generate"
                    visibility: unlisted
                render:
                  view-distance: 128
                """.formatted(extra);
    }

    @Test
    void anOldKeyInTheConfigMovesIntoTheFileAndLeavesTheConfig() throws Exception {
        Path folder = Files.createTempDirectory("mineskin");
        YamlConfiguration config = write(folder, config("    mineskin-key: \"" + KEY + "\"\n"));

        assertEquals(KEY, MineSkinKey.load(folder, config));
        assertEquals(KEY, Files.readString(folder.resolve("mineskin.key")).trim());
        String after = Files.readString(folder.resolve("config.yml"));
        assertFalse(after.contains("mineskin-key"), after);
        assertFalse(after.contains(KEY), after);
        assertTrue(after.contains("# the key lives in its own file"), after);
        assertTrue(after.contains("visibility: unlisted"), after);
        YamlConfiguration reread = new YamlConfiguration();
        reread.loadFromString(after);
        assertEquals("unlisted", reread.getString("npc.rig.visibility"));
        assertEquals(128, reread.getInt("render.view-distance"));

        assertEquals(KEY, MineSkinKey.load(folder, reread));
        assertEquals(after, Files.readString(folder.resolve("config.yml")));
    }

    @Test
    void anExistingKeyFileWinsAndAnAbsolutePathIsUsedAsIs(@TempDir Path elsewhere) throws Exception {
        Path folder = Files.createTempDirectory("mineskin");
        Path file = elsewhere.resolve("secret").resolve("mineskin.key");
        Files.createDirectories(file.getParent());
        Files.writeString(file, KEY + "\n");
        String path = file.toString().replace('\\', '/');
        YamlConfiguration config = write(folder, config("    mineskin-key-file: \"" + path + "\"\n"
                + "    mineskin-key: other-key\n"));

        assertEquals(file, MineSkinKey.file(folder, config));
        assertEquals(KEY, MineSkinKey.load(folder, config));
        assertEquals(KEY, Files.readString(file).trim());
        assertFalse(Files.exists(folder.resolve("mineskin.key")));
        String after = Files.readString(folder.resolve("config.yml"));
        assertFalse(after.contains("other-key"), after);
        assertTrue(after.contains("mineskin-key-file"), after);
    }

    @Test
    void withoutAnyKeyNothingIsWrittenAndTheKeyIsEmpty() throws Exception {
        Path folder = Files.createTempDirectory("mineskin");
        String text = config("    mineskin-key: \"\"\n");
        YamlConfiguration config = write(folder, text);

        assertEquals("", MineSkinKey.load(folder, config));
        assertFalse(Files.exists(folder.resolve("mineskin.key")));
        assertFalse(Files.readString(folder.resolve("config.yml")).contains("mineskin-key:"));
        assertEquals(folder.resolve("keys").resolve("rig.key"),
                MineSkinKey.file(folder, write(folder, config("    mineskin-key-file: keys/rig.key\n"))));
    }
}
