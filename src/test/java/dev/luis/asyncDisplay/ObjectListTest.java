package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.ObjectList;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObjectListTest {

    private static final Position VIEWER = new Position("world", 0, 64, 0, 0, 0);

    private static DisplayObject object(String name, ObjectType type, String world, double x, String yaml) {
        return new DisplayObject(name, name, type, new Position(world, x, 64, 0, 0, 0), yaml);
    }

    private static final List<DisplayObject> OBJECTS = List.of(
            object("c_far", ObjectType.HOLOGRAM, "world", 100, "text: ['<#00B0FF><b>Spawn</b> Shop']"),
            object("a_other", ObjectType.NPC, "nether", 1, "name: '&aBanker'"),
            object("b_near", ObjectType.MODEL, "world", 5, "model: chair"),
            object("d_frames", ObjectType.HOLOGRAM, "world", 20,
                    "animation: {frames: [{text: [Welcome]}, Goodbye]}"));

    private static List<String> names(ObjectList.View view, long... unused) {
        List<DisplayObject> scoped = ObjectList.scoped(OBJECTS, view, VIEWER, 48);
        Map<String, Long> changed = Map.of("c_far", 3L, "a_other", 1L, "b_near", 2L, "d_frames", 4L);
        return ObjectList.arrange(scoped, view, VIEWER, changed::get).stream().map(DisplayObject::name).toList();
    }

    private static ObjectList.View view() {
        return ObjectList.View.start(ObjectList.Sort.DISTANCE);
    }

    @Test
    void sortsByDistanceNameAndChange() {
        assertEquals(List.of("b_near", "d_frames", "c_far", "a_other"), names(view()));
        assertEquals(List.of("a_other", "b_near", "c_far", "d_frames"), names(view().nextSort()));
        assertEquals(List.of("d_frames", "c_far", "b_near", "a_other"), names(view().nextSort().nextSort()));
        assertEquals(view().sort(), view().nextSort().nextSort().nextSort().sort());
    }

    @Test
    void filtersByTypeWorldRadiusAndSearch() {
        assertEquals(List.of("d_frames", "c_far"), names(view().type(ObjectType.HOLOGRAM)));
        assertEquals(List.of("b_near", "d_frames", "c_far"), names(view().toggleWorld()));
        assertEquals(List.of("b_near", "d_frames"), names(view().toggleNearby()));
        assertEquals(List.of("c_far"), names(view().search("spawn shop")));
        assertEquals(List.of("a_other"), names(view().search("BANK")));
        assertEquals(List.of("d_frames"), names(view().search("goodbye")));
        assertEquals(List.of("d_frames"), names(view().search("welcome")));
        assertEquals(List.of("b_near"), names(view().search("b_ne")));
        assertEquals(List.of(), names(view().search("00b0ff")));
        assertEquals(List.of(), names(view().search("chair")));
        assertEquals(2, ObjectList.counts(ObjectList.scoped(OBJECTS, view(), VIEWER, 48)).get(ObjectType.HOLOGRAM));
    }

    @Test
    void slicesPagesAndClamps() {
        assertEquals(2, ObjectList.slice(OBJECTS, 0, 3).pages());
        assertEquals(1, ObjectList.slice(OBJECTS, 9, 3).page());
        assertEquals(1, ObjectList.slice(OBJECTS, 9, 3).entries().size());
        assertEquals(0, ObjectList.slice(OBJECTS, -1, 3).page());
        assertEquals(1, ObjectList.slice(List.of(), 4, 3).pages());
        assertEquals(0, view().page(3).search("x").page());
        assertEquals(3, view().page(3).search("").page());
    }

    @Test
    void readsListArguments() {
        assertEquals(new ObjectList.Query(null, "", 0), ObjectList.query(new String[0]));
        assertEquals(new ObjectList.Query(ObjectType.NPC, "", 1), ObjectList.query(new String[]{"npcs", "2"}));
        assertEquals(new ObjectList.Query(null, "spawn shop", 2),
                ObjectList.query(new String[]{"all", "spawn", "shop", "3"}));
        assertEquals(new ObjectList.Query(null, "demo", 0), ObjectList.query(new String[]{"demo"}));
        assertNull(ObjectList.type("demo"));
        assertEquals(ObjectType.HOLOGRAM, ObjectList.type("Holograms"));
    }

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                ObjectListTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    @Test
    void defaultPageFitsAndIconsAreUnique() throws Exception {
        YamlConfiguration config = load("config.yml");
        int columns = config.getInt("dialog.list.columns");
        int rows = 8 / columns + config.getInt("dialog.list.per-page") / columns + (5 + columns - 1) / columns;
        assertTrue(17 + 10 + 17 + 10 + 33 + 10 + rows * 22 <= 294);
        YamlConfiguration gui = load("gui/hologram.yml");
        Set<String> icons = new HashSet<>();
        for (String id : List.of("button.filterall", "button.filterholograms", "button.filternpcs",
                "button.filtermodels", "button.search", "button.sort", "button.world", "button.nearby",
                "button.previous", "button.next", "button.create", "button.wand", "button.editor")) {
            String icon = gui.getString("symbols." + id);
            assertNotNull(icon, id);
            assertTrue(icons.add(icon), id);
        }
    }
}
