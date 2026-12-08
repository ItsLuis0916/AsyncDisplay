package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.Versions;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorNavigationTest {

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                EditorNavigationTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    @Test
    void versionsNameTheTopLevelParts() {
        assertEquals(List.of("text", "animation", "style"),
                Versions.parts(List.of("text", "animation.text-effect", "animation.frames", "style.scale")));
        assertEquals(List.of(), Versions.parts(List.of()));
    }

    @Test
    void undoSaysWhatChanged(@TempDir Path root) throws Exception {
        ObjectStore store = new ObjectStore(root, 10);
        store.put("sign", "type: HOLOGRAM\ntext: [a]\nstyle: {scale: 1}\n");
        store.put("sign", "type: HOLOGRAM\ntext: [b]\nstyle: {scale: 2}\n");
        ObjectStore.Undone undone = store.undo();
        assertEquals(ObjectStore.Kind.CHANGE, undone.kind());
        assertEquals(List.of("text", "style"), undone.changed());
        assertEquals(List.of("text", "style"), store.redo().changed());
    }

    @Test
    void everyChangedPartAndMessageHasAText() throws Exception {
        YamlConfiguration messages = load("messages.yml");
        for (String part : List.of("text", "pages", "animation", "style", "position", "reactions", "attach",
                "glow", "skin", "name", "equipment", "path", "actions", "emote", "bedrock", "collision")) {
            assertTrue(messages.isString("dialog.changes." + part), part);
        }
        assertTrue(messages.getString("undo.change").contains("{what}"));
        assertTrue(messages.getString("redo.change").contains("{what}"));
        assertTrue(messages.getString("dialog.versions.entry").contains("{changes}"));
        assertTrue(messages.getString("editor.grab-keys").contains("<key:key.attack>"));
        assertTrue(messages.getString("editor.grab-keys").contains("<key:key.drop>"));
        for (String key : List.of("dialog.group.open-part", "dialog.selection.results-all", "dialog.status.saved-group",
                "dialog.button.favorite", "dialog.button.packs", "dialog.button.stats", "dialog.spawn")) {
            assertFalse(messages.contains(key), key);
        }
        assertFalse(load("config.yml").contains("editor.highlight.selection-color"));
        for (String target : List.of("to", "home", "list", "results", "search", "menu")) {
            assertTrue(messages.isString("dialog.back." + target), target);
        }
    }
}
