package dev.luis.asyncDisplay.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingularTest {

    @Test
    void oneObjectUsesTheSingularText() throws Exception {
        YamlConfiguration yaml;
        try (Reader reader = new InputStreamReader(getClass().getResourceAsStream("/messages.yml"),
                StandardCharsets.UTF_8)) {
            yaml = YamlConfiguration.loadConfiguration(reader);
        }
        Messages messages = Messages.of(yaml);
        assertEquals("selection.added-one", messages.single("selection.added", "count", "1"));
        assertEquals("selection.added", messages.single("selection.added", "count", "2"));
        assertEquals("selection.cleared", messages.single("selection.cleared", "count", "1"));
        for (String key : yaml.getKeys(true)) {
            if (key.endsWith("-one") && !key.endsWith("lines-one")) {
                assertTrue(yaml.contains(key.substring(0, key.length() - 4)), key);
            }
        }
    }
}
