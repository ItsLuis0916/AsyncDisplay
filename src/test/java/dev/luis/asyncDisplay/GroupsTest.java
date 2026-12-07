package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.Favorites;
import dev.luis.asyncDisplay.dialog.GroupChoice;
import dev.luis.asyncDisplay.dialog.ObjectList;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupsTest {

    private static final Position VIEWER = new Position("world", 0, 64, 0, 0, 0);

    private static DisplayObject object(String name, ObjectType type, String yaml) {
        return new DisplayObject(name, name, type, new Position("world", 0, 64, 0, 0, 0), yaml);
    }

    private static final List<DisplayObject> OBJECTS = List.of(
            object("npc_shop", ObjectType.NPC, "group: shop\nname: '&aTrader'"),
            object("hologram_shop", ObjectType.HOLOGRAM, "group: shop\nattach: {to: npc_shop}\ntext: [Buy here]"),
            object("label_shop", ObjectType.HOLOGRAM, "attach: {to: hologram_shop}\ntext: [Second line]"),
            object("chair", ObjectType.MODEL, "group: deco\nmodel: chair"),
            object("welcome", ObjectType.HOLOGRAM, "content: ITEM\ntext: [Welcome to the shop]"),
            object("sign", ObjectType.HOLOGRAM, "group: Old Spawn!\ntext: [Hi]"));

    private static List<String> search(String needle) {
        ObjectList.View view = ObjectList.View.start(ObjectList.Sort.NAME).search(needle);
        return ObjectList.arrange(ObjectList.scoped(OBJECTS, view, VIEWER, 48), view, VIEWER, name -> 0L)
                .stream().map(DisplayObject::name).toList();
    }

    @Test
    void cleansAndValidatesNames() {
        assertEquals("old-spawn", Groups.clean(" Old Spawn! "));
        assertEquals("", Groups.clean("none"));
        assertEquals("", Groups.clean(null));
        assertEquals(32, Groups.clean("a".repeat(40)).length());
        assertTrue(Groups.valid("shop_1"));
        assertFalse(Groups.valid("none"));
        assertFalse(Groups.valid("Shop"));
        assertFalse(Groups.valid(""));
        assertEquals(Set.of("deco", "old-spawn", "shop"), Groups.all(OBJECTS));
    }

    @Test
    void attachingAdoptsTheGroupOfTheTarget() throws Exception {
        Map<String, DisplayObject> byName = OBJECTS.stream()
                .collect(Collectors.toMap(DisplayObject::name, Function.identity()));
        YamlConfiguration before = new YamlConfiguration();
        YamlConfiguration after = new YamlConfiguration();
        after.loadFromString("attach: {to: NPC_SHOP}");
        assertEquals("shop", Groups.adopted(before, after, byName::get));
        assertNull(Groups.adopted(after, after, byName::get));
        after.set("attach.to", "welcome");
        assertNull(Groups.adopted(before, after, byName::get));
        after.set("attach.to", "chair");
        after.set("group", "deco");
        assertNull(Groups.adopted(before, after, byName::get));
        after.set("attach.to", "missing");
        assertNull(Groups.adopted(before, after, byName::get));
    }

    @Test
    void followersIncludeChainsButNotTheObjectItself() {
        assertEquals(List.of("hologram_shop", "label_shop"), Groups.followers(OBJECTS, "npc_shop"));
        assertEquals(List.of("label_shop"), Groups.followers(OBJECTS, "hologram_shop"));
        assertEquals(List.of(), Groups.followers(OBJECTS, "chair"));
        List<DisplayObject> loop = List.of(object("a", ObjectType.HOLOGRAM, "attach: {to: b}"),
                object("b", ObjectType.HOLOGRAM, "attach: {to: a}"));
        assertEquals(List.of("b"), Groups.followers(loop, "a"));
    }

    @Test
    void searchFindsNameGroupTypeAndText() {
        assertEquals(List.of("chair"), search("deco"));
        assertEquals(List.of("hologram_shop", "npc_shop"), search("group:shop"));
        assertEquals(List.of("label_shop", "welcome"), search("group:none"));
        assertEquals(List.of("chair"), search("type:model"));
        assertEquals(List.of("npc_shop"), search("npc trader"));
        assertEquals(List.of("welcome"), search("item"));
        assertEquals(List.of("welcome"), search("type:item"));
        assertEquals(List.of("hologram_shop"), search("buy group:shop"));
        assertEquals(List.of("sign"), search("group:old-spawn"));
        assertEquals(List.of(), search("type:npc deco"));
    }

    @Test
    void rowsGroupFavouritesFirstAndUngroupedLast() {
        List<DisplayObject> arranged = OBJECTS.stream()
                .sorted((a, b) -> a.name().compareTo(b.name())).toList();
        List<ObjectList.Row> rows = ObjectList.rows(arranged, Set.of("welcome"), Set.of(), false);
        assertEquals(List.of("*:1", "*/welcome", "deco:1", "old-spawn:1", "shop:2", ":2", "/label_shop", "/welcome"),
                rows.stream().map(GroupsTest::shown).toList());
        rows = ObjectList.rows(arranged, Set.of(), Set.of("shop", ""), false);
        assertEquals(List.of("deco:1", "old-spawn:1", "shop:2", "shop/hologram_shop", "shop/npc_shop", ":2"),
                rows.stream().map(GroupsTest::shown).toList());
        rows = ObjectList.rows(arranged, Set.of("welcome"), Set.of(), true);
        assertEquals("/welcome", shown(rows.get(0)));
        assertEquals(arranged.size(), rows.size());
        List<DisplayObject> loose = List.of(OBJECTS.get(4), OBJECTS.get(2));
        assertEquals(List.of("/welcome", "/label_shop"),
                ObjectList.rows(loose, Set.of(), Set.of(), false).stream().map(GroupsTest::shown).toList());
        assertEquals(3, ObjectList.slice(rows, 1, 3).entries().size());
    }

    private static String shown(ObjectList.Row row) {
        return row.header() ? row.group() + ":" + row.count() : row.group() + "/" + row.object().name();
    }

    @Test
    void groupChoiceKeepsTypedNamesFirst() {
        GroupChoice none = GroupChoice.of("");
        assertNull(none.changed(GroupChoice.NONE, ""));
        assertEquals("shop", none.changed("shop", ""));
        assertEquals("new-place", none.changed("shop", " New Place "));
        GroupChoice shop = GroupChoice.of("shop");
        assertNull(shop.changed("shop", "shop"));
        assertEquals("", shop.changed(GroupChoice.NONE, ""));
        assertEquals("deco", shop.changed("shop", "deco"));
        assertNull(shop.changed("shop", "!!"));
    }

    @Test
    void favouritesParseAsSortedSet() {
        assertEquals(Set.of(), Favorites.parse(null));
        assertEquals(List.of("a", "b"), List.copyOf(Favorites.parse("b, a,,a")));
    }

    @Test
    void groupStepUndoesAsOne(@TempDir Path root) throws Exception {
        ObjectStore store = new ObjectStore(root, 10);
        store.put("npc", "type: NPC\n");
        store.put("label", "type: HOLOGRAM\nattach: {to: npc}\n");
        Map<String, String> step = new LinkedHashMap<>();
        step.put("npc", "type: NPC\ngroup: shop\n");
        step.put("label", "type: HOLOGRAM\nattach: {to: npc}\ngroup: shop\n");
        assertEquals(ObjectStore.Result.OK, store.putAll(step));
        ObjectStore.Undone undone = store.undo();
        assertEquals(ObjectStore.Kind.GROUP, undone.kind());
        assertEquals(List.of("npc", "label"), undone.removed());
        assertEquals("", Groups.of(store.get("label").config()));
        assertEquals(ObjectStore.Kind.GROUP, store.redo().kind());
        assertEquals("shop", Groups.of(store.get("npc").config()));
    }
}
