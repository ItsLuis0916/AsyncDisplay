package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.GroupChoice;
import dev.luis.asyncDisplay.editor.EditorTool;
import dev.luis.asyncDisplay.editor.Selection;
import dev.luis.asyncDisplay.editor.Together;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiEditTest {

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(text);
        return config;
    }

    private static DisplayObject object(String name, ObjectType type, String text) {
        return new DisplayObject(name, name, type, new Position("world", 0, 0, 0, 0, 0), text);
    }

    @Test
    void commonValuesShowDifferencesAndDefaults() throws Exception {
        YamlConfiguration a = yaml("style: {view-distance: 64}\nreactions: [{range: 6}, {range: 6}]");
        YamlConfiguration b = yaml("style: {view-distance: 64.0}\nreactions: [{range: 8}]");
        YamlConfiguration c = yaml("glow: {color: AQUA}");
        assertEquals(new Together.Common(64, false), Together.common(List.of(a, b), "style.view-distance", 512));
        assertTrue(Together.common(List.of(a, b, c), "style.view-distance", 512).mixed());
        assertTrue(Together.common(List.of(a, b), "reactions.*.range", 6).mixed());
        assertFalse(Together.common(List.of(a), "reactions.*.range", 6).mixed());
        assertFalse(Together.common(List.of(c, yaml("glow: {color: aqua}")), "glow.color", "white").mixed());
        assertEquals(new Together.Common(false, false),
                Together.common(List.of(c, yaml("")), "glow.enabled", false));
    }

    @Test
    void fieldsShowWhenOneObjectHasThemAndApplyOnlyThere() {
        Map<String, Object> glow = Map.of("key", "glow.enabled", "types", List.of("NPC"));
        Map<String, Object> range = Map.of("key", "reactions.*.range");
        DisplayObject npc = object("npc", ObjectType.NPC, "reactions: [{range: 4}]");
        DisplayObject label = object("label", ObjectType.HOLOGRAM, "text: [hi]");
        assertTrue(Together.fits(glow, List.of(npc, label)));
        assertFalse(Together.fits(glow, List.of(label)));
        assertTrue(Together.fits(range, List.of(npc, label)));
        assertFalse(Together.applies(range, label));
        assertFalse(Together.applies(glow, label));
        assertTrue(Together.applies(glow, npc));
        assertFalse(Together.fits(Map.of("key", "group"), List.of()));
    }

    @Test
    void movesAreRelativeToTheViewerSnappedToTheGrid() {
        assertArrayEquals(new double[] { -1, 0, 2 }, Together.relative(0.0F, 1, 0, 2));
        assertArrayEquals(new double[] { -2, 3, -1 }, Together.relative(95.0F, 1, 3, 2));
        assertArrayEquals(new double[] { 1, 0, -2 }, Together.relative(180.0F, 1, 0, 2));
        assertArrayEquals(new double[] { 2, 0, 1 }, Together.relative(-80.0F, 1, 0, 2));
    }

    @Test
    void applyWritesEveryReactionAndRemovesWithNull() throws Exception {
        YamlConfiguration config = yaml("reactions: [{range: 6, effect: POP}, {range: 9}]\nstyle: {scale: 2}");
        Together.apply(config, "reactions.*.range", 12.0D);
        assertEquals(List.of(12.0D, 12.0D), Together.values(config, "reactions.*.range", null));
        Together.apply(config, "style.scale", null);
        assertNull(config.get("style.scale"));
        Together.apply(config, "group", "shop");
        assertEquals("shop", config.getString("group"));
    }

    @Test
    void shiftMovesFreeObjectsPathsAndLooseAttachments() throws Exception {
        YamlConfiguration npc = yaml("position: {world: world, x: 1, y: 2, z: 3, yaw: 90, pitch: 0}\n"
                + "path: {points: ['1 2 3 0', '5 2 3 1000']}");
        assertTrue(Together.shift(npc, 1, -0.5, 2));
        assertEquals(2.0D, npc.getDouble("position.x"));
        assertEquals(1.5D, npc.getDouble("position.y"));
        assertEquals(90.0D, npc.getDouble("position.yaw"));
        assertTrue(npc.getStringList("path.points").get(1).startsWith("6"));
        YamlConfiguration riding = yaml("attach: {to: npc, offset: {y: 2.05}}\nposition: {x: 4}");
        assertTrue(Together.attached(riding));
        assertFalse(Together.shift(riding, 1, 1, 0));
        assertEquals(0.0D, riding.getDouble("attach.offset.x"));
        assertEquals(2.05D, riding.getDouble("attach.offset.y"));
        assertEquals(4.0D, riding.getDouble("position.x"));
        assertFalse(Together.shift(npc, 0, 0, 0));
    }

    @Test
    void selectionTogglesAndForgetsDeletedObjects() {
        Selection selection = new Selection();
        UUID player = UUID.randomUUID();
        assertTrue(selection.toggle(player, "a"));
        selection.add(player, List.of("b", "c"));
        assertFalse(selection.toggle(player, "a"));
        assertEquals(Set.of("b", "c"), selection.of(player, name -> true));
        assertEquals(Set.of("c"), selection.of(player, name -> !name.equals("b")));
        selection.remove(player, List.of("c"));
        assertTrue(selection.of(player, name -> true).isEmpty());
        assertTrue(selection.all().isEmpty());
    }

    @Test
    void editToolSneakSelects() {
        assertEquals(EditorTool.Action.SELECT, EditorTool.EDIT.action(true, true, false));
        assertEquals(EditorTool.Action.SELECTION, EditorTool.EDIT.action(false, true, false));
        assertEquals(EditorTool.Action.EDIT, EditorTool.EDIT.action(true, false, false));
        assertEquals(EditorTool.Action.WAYPOINT, EditorTool.EDIT.action(false, false, false));
        assertEquals(EditorTool.Action.WAYPOINT, EditorTool.MOVE.action(false, true, false));
    }

    @Test
    void mixedGroupStaysUntilSomethingIsPicked() {
        GroupChoice mixed = new GroupChoice(GroupChoice.MIXED);
        assertNull(mixed.changed(GroupChoice.MIXED, ""));
        assertEquals("", mixed.changed(GroupChoice.NONE, ""));
        assertEquals("shop", mixed.changed(GroupChoice.MIXED, "Shop"));
    }

    @Test
    void deletingSeveralIsOneUndoStep(@TempDir Path root) throws Exception {
        ObjectStore store = new ObjectStore(root, 10);
        store.put("a", "type: HOLOGRAM\n");
        store.put("b", "type: NPC\n");
        Map<String, String> gone = new LinkedHashMap<>();
        gone.put("a", null);
        gone.put("b", null);
        assertEquals(ObjectStore.Result.OK, store.putAll(gone));
        assertNull(store.get("a"));
        assertFalse(Files.exists(root.resolve("objects/b.yml")));
        ObjectStore.Undone undone = store.undo();
        assertEquals(ObjectStore.Kind.GROUP, undone.kind());
        assertEquals(List.of("a", "b"), undone.removed());
        assertEquals(ObjectType.NPC, store.get("b").type());
    }
}
