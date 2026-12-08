package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.ObjectList;
import dev.luis.asyncDisplay.dialog.Tooltips;
import dev.luis.asyncDisplay.editor.EditorTool;
import dev.luis.asyncDisplay.editor.InventoryVault;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.UndoStack;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorModeTest {

    private static final int SIZE = 43;
    private static final UUID PLAYER = UUID.randomUUID();

    private static final class Fake implements InventoryVault.Carrier<String> {
        private List<String> slots = new ArrayList<>(Collections.nCopies(SIZE, null));
        private String cursor;
        private final List<String> dropped = new ArrayList<>();
        private int persisted;

        @Override
        public List<String> slots() {
            return new ArrayList<>(slots);
        }

        @Override
        public void slots(List<String> next) {
            slots = new ArrayList<>(next);
        }

        @Override
        public List<String> takeLoose() {
            List<String> loose = cursor == null ? List.of() : List.of(cursor);
            cursor = null;
            return new ArrayList<>(loose);
        }

        @Override
        public void give(String item) {
            int free = slots.indexOf(null);
            if (free < 0) dropped.add(item);
            else slots.set(free, item);
        }

        @Override
        public boolean tool(String item) {
            return item.startsWith("tool:");
        }

        @Override
        public void persist() {
            persisted++;
        }

        private void tools() {
            for (EditorTool tool : EditorTool.values()) slots.set(tool.slot(), "tool:" + tool.id());
        }

        private long amount(String item) {
            return slots.stream().filter(item::equals).count();
        }
    }

    private static InventoryVault<String> vault(Path folder) {
        return new InventoryVault<>(folder, item -> item.getBytes(StandardCharsets.UTF_8),
                bytes -> new String(bytes, StandardCharsets.UTF_8));
    }

    private static Fake filled() {
        Fake player = new Fake();
        player.slots.set(0, "diamond_sword[damage=3,custom_name='\"§bÄ <x>\"']\n\u0000end");
        player.slots.set(8, "stone x64");
        player.slots.set(35, "shulker_box[container=[{slot:0,item:{id:dirt}}]]");
        player.slots.set(36, "boots");
        player.slots.set(39, "helmet[enchantments={protection:4}]");
        player.slots.set(40, "shield");
        return player;
    }

    @Test
    void inventoryIsSavedClearedAndRestoredExactly(@TempDir Path root) throws IOException {
        InventoryVault<String> vault = vault(root.resolve("editor"));
        Fake player = filled();
        List<String> before = player.slots();

        vault.stash(PLAYER, player, true, false, 4);
        assertTrue(Files.isRegularFile(root.resolve("editor").resolve(PLAYER + ".yml")));
        assertTrue(player.slots.stream().allMatch(item -> item == null));
        assertEquals(SIZE, player.slots.size());

        player.tools();
        InventoryVault.Backup<String> backup = vault.restore(PLAYER, player, true);
        assertEquals(before, player.slots);
        assertTrue(backup.flight());
        assertFalse(backup.flying());
        assertEquals(4, backup.held());
        assertEquals(1, player.persisted);
        assertFalse(vault.has(PLAYER));
        assertNull(vault.restore(PLAYER, player, true));
    }

    @Test
    void cursorItemComesBack(@TempDir Path root) throws IOException {
        InventoryVault<String> vault = vault(root);
        Fake player = filled();
        player.cursor = "emerald x3";
        vault.stash(PLAYER, player, false, false, 0);
        assertNull(player.cursor);
        vault.restore(PLAYER, player, true);
        assertEquals(1, player.amount("emerald x3"));
    }

    @Test
    void crashWithToolsInThePlayerFileRestoresOnJoin(@TempDir Path root) throws IOException {
        Fake before = filled();
        List<String> expected = before.slots();
        vault(root).stash(PLAYER, before, false, false, 0);

        Fake rejoined = new Fake();
        rejoined.tools();
        rejoined.slots.set(20, "reward");
        InventoryVault<String> restarted = vault(root);
        assertTrue(restarted.has(PLAYER));
        restarted.restore(PLAYER, rejoined, false);
        assertEquals(expected.get(0), rejoined.slots.get(0));
        assertEquals(1, rejoined.amount("reward"));
        assertTrue(rejoined.slots.stream().noneMatch(item -> item != null && item.startsWith("tool:")));
        assertFalse(restarted.has(PLAYER));
    }

    @Test
    void crashBeforeThePlayerFileWasSavedDoesNotDuplicate(@TempDir Path root) throws IOException {
        vault(root).stash(PLAYER, filled(), false, false, 0);
        Fake rejoined = filled();
        vault(root).restore(PLAYER, rejoined, false);
        assertEquals(filled().slots(), rejoined.slots);
        assertTrue(rejoined.dropped.isEmpty());
    }

    @Test
    void itemsReceivedWhileEditingAreKept(@TempDir Path root) throws IOException {
        InventoryVault<String> vault = vault(root);
        Fake player = filled();
        vault.stash(PLAYER, player, false, false, 0);
        player.slots.set(0, "given");
        vault.restore(PLAYER, player, true);
        assertEquals(1, player.amount("given"));
        assertEquals(1, player.amount("stone x64"));
    }

    @Test
    void anExistingBackupIsNeverOverwritten(@TempDir Path root) throws IOException {
        InventoryVault<String> vault = vault(root);
        vault.stash(PLAYER, filled(), false, false, 0);
        Fake empty = new Fake();
        empty.slots.set(1, "keep");
        assertThrows(IOException.class, () -> vault.stash(PLAYER, empty, false, false, 0));
        assertEquals("keep", empty.slots.get(1));
        assertEquals("stone x64", vault.read(PLAYER).slots().get(8));
    }

    @Test
    void failedWriteLeavesTheInventoryAlone(@TempDir Path root) throws IOException {
        Path blocked = Files.writeString(root.resolve("editor"), "a file, not a folder");
        Fake player = filled();
        player.cursor = "emerald";
        assertThrows(IOException.class, () -> vault(blocked).stash(PLAYER, player, false, false, 0));
        assertEquals("stone x64", player.slots.get(8));
        assertEquals(1, player.amount("emerald"));
    }

    @Test
    void brokenBackupStaysAndNothingIsCleared(@TempDir Path root) throws IOException {
        Files.writeString(root.resolve(PLAYER + ".yml"), "size: 43\nslots:\n  '0': '!!!'\n");
        Fake player = filled();
        assertThrows(IOException.class, () -> vault(root).restore(PLAYER, player, false));
        assertEquals(filled().slots(), player.slots);
        assertTrue(vault(root).has(PLAYER));
    }

    @Test
    void toolsSitOnFixedSlotsWithConfigAndTexts() throws Exception {
        assertEquals(List.of("move", "rotate", "scale", "create", "edit", "delete", "undo", "grid", "exit"),
                java.util.Arrays.stream(EditorTool.values()).map(EditorTool::id).toList());
        assertEquals(8, EditorTool.EXIT.slot());
        YamlConfiguration config = load("config.yml");
        YamlConfiguration gui = load("gui/editor.yml");
        Set<Material> materials = new HashSet<>();
        for (EditorTool tool : EditorTool.values()) {
            Material material = Material.getMaterial(config.getString("editor.tools." + tool.id() + ".material", ""));
            assertNotNull(material, tool.id());
            assertTrue(materials.add(material), tool.id());
            assertTrue(config.isString("editor.tools." + tool.id() + ".model"), tool.id());
            assertTrue(gui.isString("tools." + tool.id() + ".name"), tool.id());
            assertFalse(gui.getStringList("tools." + tool.id() + ".lore").isEmpty(), tool.id());
            assertEquals(tool, EditorTool.parse(tool.id()));
        }
    }

    @Test
    void clicksDoWhatTheToolSays() {
        assertEquals(EditorTool.Action.GRAB_MOVE, EditorTool.MOVE.action(true, false, false));
        assertEquals(EditorTool.Action.CENTER, EditorTool.MOVE.action(true, true, false));
        assertEquals(EditorTool.Action.CENTER, EditorTool.MOVE.action(true, true, true));
        assertEquals(EditorTool.Action.PLACE, EditorTool.MOVE.action(false, false, true));
        assertEquals(EditorTool.Action.NONE, EditorTool.MOVE.action(true, false, true));
        assertEquals(EditorTool.Action.GRAB_ROTATE, EditorTool.ROTATE.action(true, false, false));
        assertEquals(EditorTool.Action.GRAB_SCALE, EditorTool.SCALE.action(true, false, false));
        assertEquals(EditorTool.Action.CREATE, EditorTool.CREATE.action(true, false, false));
        assertEquals(EditorTool.Action.CLONE, EditorTool.CREATE.action(true, true, false));
        assertEquals(EditorTool.Action.EDIT, EditorTool.EDIT.action(true, false, false));
        assertEquals(EditorTool.Action.DELETE, EditorTool.DELETE.action(true, false, false));
        assertEquals(EditorTool.Action.UNDO, EditorTool.UNDO.action(true, false, false));
        assertEquals(EditorTool.Action.REDO, EditorTool.UNDO.action(false, false, false));
        assertEquals(EditorTool.Action.SNAP, EditorTool.GRID.action(true, false, false));
        assertEquals(EditorTool.Action.SETTINGS, EditorTool.GRID.action(true, true, false));
        assertEquals(EditorTool.Action.EXIT, EditorTool.EXIT.action(false, false, true));
        assertEquals(EditorTool.Action.WAYPOINT, EditorTool.EDIT.action(false, false, false));
    }

    @Test
    void redoBringsBackWhatUndoTook(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 10);
        String first = "type: HOLOGRAM\ntext: [a]\n";
        String second = "type: HOLOGRAM\ntext: [b]\n";
        store.put("sign", first);
        store.put("sign", second);
        assertNull(store.redo());
        store.undo();
        store.undo();
        assertNull(store.get("sign"));

        ObjectStore restarted = new ObjectStore(root, 10);
        restarted.scan();
        assertEquals(ObjectStore.Kind.CREATE, restarted.redo().kind());
        assertEquals(first, restarted.get("sign").yaml());
        assertEquals(ObjectStore.Result.OK, restarted.redo().result());
        assertEquals(second, restarted.get("sign").yaml());
        assertNull(restarted.redo());

        restarted.delete("sign");
        restarted.undo();
        restarted.redo();
        assertNull(restarted.get("sign"));
    }

    @Test
    void aNewChangeDropsTheRedoList() {
        UndoStack stack = new UndoStack(5);
        stack.push(new UndoStack.Entry("a", null, "1"));
        stack.undone(stack.pop());
        stack.push(new UndoStack.Entry("b", null, "2"));
        assertNull(stack.popRedo());
    }

    @Test
    void tooltipsDropLinesWithoutAValueAndNeverRunTags() {
        List<String> template = List.of("<gray>Order of the list", "<white>Sorted: <#00B0FF>{sort}",
                "<white>Distance: {distance} m");
        assertEquals(List.of("<gray>Order of the list", "<white>Sorted: <#00B0FF>\\<red>$1"),
                Tooltips.lines(template, Map.of("sort", "<red>$1")));
        assertEquals("Order of the list\nSorted: Name", PlainTextComponentSerializer.plainText()
                .serialize(Tooltips.build(template, Map.of("sort", "Name", "distance", ""))));
        assertNull(Tooltips.build(List.of("{gone}"), Map.of()));
        assertNull(Tooltips.build(List.of(), Map.of()));
    }

    @Test
    void everyDialogButtonHasATooltipOfTwoOrThreeLines() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        Set<String> ids = new HashSet<>(List.of("button.filterholograms", "button.filternpcs",
                "button.filtermodels", "button.previous", "button.next", "button.up", "button.down", "link",
                "entry", "object", "template", "removetemplate"));
        String source = Files.readString(Path.of("src/main/java/dev/luis/asyncDisplay/dialog/Dialogs.java"));
        Matcher literal = Pattern.compile("tip\\(\"([a-z.]*[a-z])\"").matcher(source);
        while (literal.find()) ids.add(literal.group(1));
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        for (String name : screens.getKeys(false)) {
            for (String list : List.of("actions", "object-actions")) {
                screens.getStringList(name + "." + list).forEach(action -> ids.add("button." + action));
            }
            for (String list : List.of("links", "extra-links", "life-links")) {
                screens.getMapList(name + "." + list).forEach(link ->
                        assertTrue(gui.isString("tooltips.about." + link.get("form")), "about " + link.get("form")));
            }
        }
        assertTrue(ids.size() >= 45, ids.toString());
        for (String id : ids) {
            int lines = gui.getStringList("tooltips." + id).size();
            assertTrue(lines >= 2 && lines <= 3, id + " has " + lines);
        }
        for (String home : ObjectList.HOME) {
            assertTrue(source.contains("case \"" + home + "\"") || home.equals("editor") || home.equals("kinds"), home);
        }
    }

    @Test
    void fieldHintsBelongToRealFields() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        Set<String> keys = new HashSet<>();
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        for (String name : screens.getKeys(false)) {
            screens.getConfigurationSection(name).getMapList("fields")
                    .forEach(field -> keys.add(String.valueOf(field.get("key")).replace('.', '-')));
        }
        for (String hint : gui.getConfigurationSection("tooltips.fields").getKeys(false)) {
            assertTrue(keys.contains(hint), hint);
        }
    }

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                EditorModeTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }
}
