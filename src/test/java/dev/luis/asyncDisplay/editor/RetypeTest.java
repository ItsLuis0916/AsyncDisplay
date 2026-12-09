package dev.luis.asyncDisplay.editor;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetypeTest {

    private static YamlConfiguration defaults() throws IOException {
        try (InputStream in = RetypeTest.class.getResourceAsStream("/config.yml")) {
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void textBecomesItemWithItsDefaultItemAndKeepsStyleAndText() throws IOException {
        YamlConfiguration config = new YamlConfiguration();
        config.set("content", "TEXT");
        config.set("text", java.util.List.of("hello"));
        config.set("style.scale", 2.0D);
        Retype.apply(config, defaults().getConfigurationSection("defaults"), "item");
        assertEquals("ITEM", config.getString("content"));
        assertEquals("minecraft:diamond", config.getString("item"));
        assertEquals(2.0D, config.getDouble("style.scale"));
        assertEquals(java.util.List.of("hello"), config.getStringList("text"));
    }

    @Test
    void anItemAlreadyThereIsNotOverwritten() throws IOException {
        YamlConfiguration config = new YamlConfiguration();
        config.set("item", "minecraft:apple");
        Retype.apply(config, defaults().getConfigurationSection("defaults"), "ITEM");
        assertEquals("minecraft:apple", config.getString("item"));
    }

    @Test
    void emptyTextGetsTheDefaultLines() throws IOException {
        YamlConfiguration config = new YamlConfiguration();
        config.set("text", java.util.List.of());
        Retype.apply(config, defaults().getConfigurationSection("defaults"), "TEXT");
        assertFalse(config.getStringList("text").isEmpty());
    }

    @Test
    void imageGetsASourceAndSize() throws IOException {
        YamlConfiguration config = new YamlConfiguration();
        Retype.apply(config, defaults().getConfigurationSection("defaults"), "IMAGE");
        assertEquals("QR", config.getString("image.source"));
        assertEquals(1, config.getInt("image.width"));
        assertFalse(config.contains("style"));
    }

    @Test
    void withoutDefaultsOnlyTheContentChanges() {
        YamlConfiguration config = new YamlConfiguration();
        Retype.apply(config, null, "block");
        assertEquals("BLOCK", config.getString("content"));
        assertTrue(Retype.CONTENTS.contains("BLOCK"));
    }
}
