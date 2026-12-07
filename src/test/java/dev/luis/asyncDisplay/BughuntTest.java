package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.UndoStack;
import dev.luis.asyncDisplay.store.YamlPaths;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BughuntTest {

    private static DisplayObject object(String name, String... lines) throws InvalidConfigurationException {
        return DisplayObject.parse(name, String.join("\n", lines) + "\n");
    }

    private static DisplayObject hologram(String name, String to) throws InvalidConfigurationException {
        return to == null ? object(name, "type: HOLOGRAM", "content: TEXT")
                : object(name, "type: HOLOGRAM", "content: TEXT", "attach:", "  to: " + to);
    }

    @Test
    void attachLoopsAreFound() throws InvalidConfigurationException {
        Map<String, DisplayObject> store = new HashMap<>();
        store.put("a", hologram("a", null));
        store.put("b", hologram("b", "a"));
        store.put("c", hologram("c", "b"));
        store.put("npc", hologram("npc", null));

        assertTrue(Attach.loops("a", hologram("a", "a").config(), store::get));
        assertTrue(Attach.loops("a", hologram("a", "c").config(), store::get));
        assertTrue(Attach.loops("a", hologram("a", "B").config(), store::get));
        assertFalse(Attach.loops("a", hologram("a", "npc").config(), store::get));
        assertFalse(Attach.loops("a", hologram("a", "missing").config(), store::get));
        assertFalse(Attach.loops("a", hologram("a", null).config(), store::get));
    }

    @Test
    void attachWalkStopsOnForeignLoops() throws InvalidConfigurationException {
        Map<String, DisplayObject> store = new HashMap<>();
        store.put("x", hologram("x", "y"));
        store.put("y", hologram("y", "x"));
        assertFalse(Attach.loops("a", hologram("a", "x").config(), store::get));
    }

    @Test
    void deletedCarrierLeavesFollowersWhereTheyWereShown() throws InvalidConfigurationException {
        Map<String, DisplayObject> store = new HashMap<>();
        store.put("npc", object("npc", "type: NPC", "position: {world: world, x: 10.0, y: 64.0, z: 5.0}"));
        store.put("label", object("label", "type: HOLOGRAM", "content: TEXT", "text: [hi]",
                "position: {world: world, x: 0.0, y: 0.0, z: 0.0, yaw: 45.0}",
                "attach: {to: npc, offset: {y: 2.05}}", "group: shop"));
        store.put("sub", object("sub", "type: HOLOGRAM", "content: TEXT", "attach: {to: label, offset: {y: 1.0}}"));
        store.put("other", hologram("other", null));

        Map<String, String> freed = Attach.freed(store.values(), Set.of("npc"), store::get);
        assertEquals(Set.of("label"), freed.keySet());
        DisplayObject label = DisplayObject.parse("label", freed.get("label"));
        assertNull(Attach.read(label.config()));
        assertEquals(new Position("world", 10.0D, 66.05D, 5.0D, 45.0F, 0.0F), label.position());
        assertEquals("shop", label.config().getString("group"));
        assertEquals(List.of("hi"), label.config().getStringList("text"));

        assertEquals(Set.of("sub"), Attach.freed(store.values(), Set.of("npc", "label"), store::get).keySet());
        assertTrue(Attach.freed(store.values(), Set.of("other"), store::get).isEmpty());
    }

    @Test
    void undoOnlyTakesBackOwnSteps(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        String luis = "player-a";
        String other = "player-b";
        store.put(luis, "mine", "type: HOLOGRAM\n");
        store.put(UndoStack.CONSOLE, "console_made", "type: HOLOGRAM\n");
        store.put(UndoStack.API, "api_made", "type: HOLOGRAM\n");
        store.put(other, "theirs", "type: HOLOGRAM\n");

        assertEquals(1, store.undoSize(luis));
        ObjectStore.Undone undone = store.undo(luis);
        assertEquals("mine", undone.name());
        assertNull(store.get("mine"));
        assertNotNull(store.get("console_made"));
        assertNotNull(store.get("api_made"));
        assertNotNull(store.get("theirs"));
        assertNull(store.undo(luis));

        assertEquals("console_made", store.undo(UndoStack.CONSOLE).name());
        assertNotNull(store.get("api_made"));

        store.put(other, "theirs2", "type: HOLOGRAM\n");
        assertNull(store.redo(other));
        assertEquals("mine", store.redo(luis).name());
        assertNotNull(store.get("mine"));
    }

    @Test
    void undoKeepsWhatOthersChangedOnTheSameObject(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        store.put(UndoStack.CONSOLE, "sign", String.join("\n", "type: HOLOGRAM", "style:", "  scale: 1.0",
                "  view-distance: 64", ""));
        store.put("player-a", "sign", String.join("\n", "type: HOLOGRAM", "style:", "  scale: 1.7",
                "  view-distance: 64", ""));
        store.put(UndoStack.CONSOLE, "sign", String.join("\n", "type: HOLOGRAM", "style:", "  scale: 1.7",
                "  view-distance: 50", ""));

        assertEquals(ObjectStore.Result.OK, store.undo("player-a").result());
        assertEquals(1.0D, store.get("sign").config().getDouble("style.scale"));
        assertEquals(50, store.get("sign").config().getInt("style.view-distance"));

        assertEquals(ObjectStore.Result.OK, store.redo("player-a").result());
        assertEquals(1.7D, store.get("sign").config().getDouble("style.scale"));
        assertEquals(50, store.get("sign").config().getInt("style.view-distance"));

        store.put(UndoStack.CONSOLE, "sign", String.join("\n", "type: HOLOGRAM", "style:", "  scale: 3.0",
                "  view-distance: 50", ""));
        assertEquals(ObjectStore.Result.CONFLICT, store.undo("player-a").result());
        assertEquals(3.0D, store.get("sign").config().getDouble("style.scale"));
    }

    @Test
    void undoOfAnAddedKeyRemovesOnlyThatKey(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        store.put(UndoStack.CONSOLE, "sign", "type: HOLOGRAM\n");
        store.put("player-a", "sign", String.join("\n", "type: HOLOGRAM", "group: shop", ""));
        store.put(UndoStack.CONSOLE, "sign", String.join("\n", "type: HOLOGRAM", "group: shop", "text: [hi]", ""));
        assertEquals(ObjectStore.Result.OK, store.undo("player-a").result());
        assertNull(store.get("sign").config().getString("group"));
        assertEquals(List.of("hi"), store.get("sign").config().getStringList("text"));
    }

    @Test
    void historyKeepsTheSourceAcrossRestarts(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        Map<String, String> step = new LinkedHashMap<>();
        step.put("one", "type: HOLOGRAM\n");
        step.put("two", "type: HOLOGRAM\n");
        store.putAll("player-a", step);
        store.put(UndoStack.CONSOLE, "one", String.join("\n", "type: HOLOGRAM", "content: TEXT", ""));

        ObjectStore restarted = new ObjectStore(root, 50);
        restarted.scan();
        assertNull(restarted.undo("player-b"));
        ObjectStore.Undone group = restarted.undo("player-a");
        assertEquals(ObjectStore.Kind.IMPORT, group.kind());
        assertEquals(List.of("two"), group.removed());
        assertEquals(List.of("one"), group.kept());
    }

    @Test
    void oldEntriesWithoutSourceAreNobodysToUndo() {
        UndoStack stack = new UndoStack(5);
        stack.push(new UndoStack.Entry("legacy", null, "1"));
        stack.push(new UndoStack.Entry("own", null, "2").by("player-a"));
        assertEquals("own", stack.pop("player-a").name());
        assertNull(stack.pop("player-a"));
        assertNull(stack.pop(UndoStack.CONSOLE));
        assertEquals(1, stack.history().size());
    }

    @Test
    void limitCountsPerSource() {
        UndoStack stack = new UndoStack(2);
        stack.push(new UndoStack.Entry("keep", null, "1").by("quiet"));
        for (int i = 0; i < 5; i++) stack.push(new UndoStack.Entry("busy" + i, null, "1").by("busy"));
        assertEquals(1, stack.size("quiet"));
        assertEquals(2, stack.size("busy"));
        assertEquals("keep", stack.pop("quiet").name());
    }

    @Test
    void topLevelPagesIndexMakesAList() {
        YamlConfiguration config = new YamlConfiguration();
        assertTrue(YamlPaths.set(config, "pages.0", "<red>first"));
        assertEquals(List.of("<red>first"), config.getList("pages"));
        assertTrue(YamlPaths.set(config, "pages.1", "second"));
        assertEquals(List.of("<red>first", "second"), config.getList("pages"));
        assertFalse(YamlPaths.set(config, "pages.5", "gap"));
    }

    @Test
    void everyNumberedPathStartsAList() {
        YamlConfiguration config = new YamlConfiguration();
        assertTrue(YamlPaths.set(config, "animation.frames.0.text", "<white>First"));
        assertTrue(YamlPaths.set(config, "animation.frames.1.text", "<white>Second"));
        assertEquals(2, config.getMapList("animation.frames").size());
        assertTrue(YamlPaths.set(config, "reactions.0.trigger", "NEAR"));
        assertEquals(1, config.getMapList("reactions").size());
        assertTrue(YamlPaths.set(config, "path.points.0", "1 2 3"));
        assertEquals(List.of("1 2 3"), config.getStringList("path.points"));
        assertTrue(YamlPaths.set(config, "pages.0.0", "line"));
        assertEquals(List.of(List.of("line")), config.getList("pages"));
    }

    @Test
    void interactivePagesStayKeyed() {
        YamlConfiguration config = new YamlConfiguration();
        assertTrue(YamlPaths.set(config, "animation.interactive.pages.3", "frame"));
        assertTrue(config.isConfigurationSection("animation.interactive.pages"));
        assertEquals("frame", config.getString("animation.interactive.pages.3"));
    }
}
