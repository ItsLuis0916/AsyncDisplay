package dev.luis.asyncDisplay.editor;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StyleCopyTest {

    @Test
    void copiesTheChosenKeysAndKeepsTheRest() throws Exception {
        YamlConfiguration source = new YamlConfiguration();
        source.loadFromString("""
                style: {scale: 1.5, background: transparent}
                reactions:
                - {trigger: LOOK, effect: GLOW, color: '#00BFFC'}
                text: [source]
                """);
        YamlConfiguration target = new YamlConfiguration();
        target.loadFromString("""
                style: {scale: 1.0}
                glow: {enabled: true}
                text: [target]
                """);
        assertTrue(StyleCopy.apply(source, target, List.of("reactions", "style", "glow")));
        assertEquals(1.5D, target.getDouble("style.scale"));
        assertEquals("transparent", target.getString("style.background"));
        assertEquals("#00BFFC", target.getMapList("reactions").get(0).get("color"));
        assertNull(target.get("glow"));
        assertEquals(List.of("target"), target.getStringList("text"));
        assertFalse(StyleCopy.apply(source, target, List.of("reactions", "style", "glow")));

        source.set("reactions", null);
        assertTrue(StyleCopy.apply(source, target, List.of("reactions")));
        assertNull(target.get("reactions"));
    }
}
