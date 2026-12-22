package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.UndoStack;
import dev.luis.asyncDisplay.store.YamlPaths;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoreTest {

    @TempDir
    Path root;

    private static String yaml(String line) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", "fixed-id");
        config.set("type", "HOLOGRAM");
        config.set("content", "TEXT");
        new Position("world", 1.5D, 64.0D, -3.25D, 90.0F, 0.0F).write(config);
        config.set("text", List.of(line, "<gray>zweite Zeile ✔"));
        config.set("future.reaction", "kept");
        return config.saveToString();
    }

    @Test
    void objectRoundTrip() throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        assertEquals(ObjectStore.Result.OK, store.put("spawn", yaml("<red>Hallo")));

        ObjectStore reopened = new ObjectStore(root, 50);
        reopened.scan();
        DisplayObject object = reopened.get("spawn");
        assertNotNull(object);
        assertEquals("fixed-id", object.id());
        assertEquals(new Position("world", 1.5D, 64.0D, -3.25D, 90.0F, 0.0F), object.position());
        assertEquals(List.of("<red>Hallo", "<gray>zweite Zeile ✔"), object.config().getStringList("text"));
        assertEquals("kept", object.config().getString("future.reaction"));
    }

    @Test
    void oldGroupKeysLoadAndStay() throws IOException {
        Files.createDirectories(root.resolve("objects"));
        Files.writeString(root.resolve("objects/old.yml"), yaml("hi") + "group: shop\n");
        ObjectStore store = new ObjectStore(root, 50);
        store.scan();
        DisplayObject object = store.get("old");
        assertNotNull(object);
        assertEquals("shop", object.config().getString("group"));
        YamlConfiguration changed = object.config();
        changed.set("text", List.of("new"));
        assertEquals(ObjectStore.Result.OK, store.put("old", changed.saveToString()));
        assertEquals("shop", store.get("old").config().getString("group"));
    }

    @Test
    void aRaisedUndoLimitAppliesWithoutARestart() throws IOException {
        ObjectStore store = new ObjectStore(root, 1);
        store.undoLimit(3);
        store.put("a", yaml("one"));
        store.put("a", yaml("two"));
        store.put("a", yaml("three"));
        for (int i = 0; i < 3; i++) assertNotNull(store.undo(UndoStack.API));
        assertNull(store.get("a"));
    }

    @Test
    void undoRestoresChangesAndDeletes() throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        store.put("a", yaml("one"));
        store.put("a", yaml("two"));
        assertEquals(ObjectStore.Result.OK, store.delete("a"));
        assertNull(store.get("a"));
        try (Stream<Path> trashed = Files.walk(root.resolve("trash"))) {
            assertTrue(trashed.anyMatch(path -> path.endsWith("a.yml")));
        }

        ObjectStore restarted = new ObjectStore(root, 50);
        restarted.scan();
        assertEquals(ObjectStore.Result.OK, restarted.undo().result());
        assertEquals(yaml("two"), restarted.get("a").yaml());
        assertEquals(ObjectStore.Result.OK, restarted.undo().result());
        assertEquals(yaml("one"), restarted.get("a").yaml());
        assertEquals(ObjectStore.Result.OK, restarted.undo().result());
        assertNull(restarted.get("a"));
        assertNull(restarted.undo());
    }

    @Test
    void undoStackKeepsOnlyTheLimit() {
        UndoStack stack = new UndoStack(3);
        for (int i = 0; i < 5; i++) stack.push(new UndoStack.Entry("n" + i, null, "x"));
        UndoStack loaded = new UndoStack(3);
        loaded.load(stack.serialize());
        assertEquals(3, loaded.size());
        assertEquals("n4", loaded.pop().name());
        assertEquals("n3", loaded.pop().name());
        assertEquals("n2", loaded.pop().name());
        assertNull(loaded.pop());
    }

    @Test
    void ownWritesAreIgnoredForeignWritesAreLoadedAndNeverOverwritten() throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        Path file = root.resolve("objects").resolve("a.yml");
        store.put("a", yaml("one"));
        assertTrue(store.scan().isEmpty());

        String hand = yaml("edited by hand, longer than before");
        Files.writeString(file, hand);
        assertEquals(ObjectStore.Result.CONFLICT, store.put("a", yaml("plugin")));
        assertEquals(ObjectStore.Result.CONFLICT, store.delete("a"));
        assertEquals(hand, Files.readString(file));

        assertEquals(List.of(new ObjectStore.Change("a", false)), store.scan());
        assertEquals(hand, store.get("a").yaml());
        assertEquals(ObjectStore.Result.CONFLICT, store.undo().result());
        assertEquals(hand, Files.readString(file));

        Files.writeString(file, "type: [broken");
        assertEquals(List.of(new ObjectStore.Change("a", true)), store.scan());
        assertEquals(ObjectStore.Result.CONFLICT, store.put("a", yaml("plugin")));

        Files.delete(file);
        assertEquals(List.of(new ObjectStore.Change("a", false)), store.scan());
        assertNull(store.get("a"));

        Files.writeString(file, yaml("created outside"));
        assertEquals(List.of(new ObjectStore.Change("a", false)), store.scan());
        assertNotNull(store.get("a"));
    }

    @Test
    void pathsReachIntoLists() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("animation:\n  frames:\n  - hello\n  - [a, b]\n  pages:\n    main:\n      lines:\n      - text: x\n");

        assertEquals("hello", YamlPaths.get(config, "animation.frames.0.text"));
        assertTrue(YamlPaths.set(config, "animation.frames.0.duration-millis", 100L));
        assertEquals("hello", YamlPaths.get(config, "animation.frames.0.text"));
        assertTrue(YamlPaths.set(config, "animation.frames.1.duration-millis", 200L));
        assertEquals(List.of("a", "b"), YamlPaths.get(config, "animation.frames.1.text"));
        assertTrue(YamlPaths.set(config, "animation.pages.main.lines.0.click", "page-next"));
        assertEquals("page-next", YamlPaths.get(config, "animation.pages.main.lines.0.click"));
        assertTrue(YamlPaths.set(config, "animation.frames.0", null));
        assertEquals(200L, ((Number) YamlPaths.get(config, "animation.frames.0.duration-millis")).longValue());
    }
}
