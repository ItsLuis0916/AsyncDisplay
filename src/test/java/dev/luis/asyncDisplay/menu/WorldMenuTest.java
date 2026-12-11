package dev.luis.asyncDisplay.menu;

import com.github.retrooper.packetevents.util.Vector3f;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldMenuTest {

    private static final double TEXT_CENTER = 0.125D;
    private static final double EPSILON = 1.0E-4D;

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                WorldMenuTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static MenuSpec spec(String yaml) throws Exception {
        YamlConfiguration object = new YamlConfiguration();
        object.loadFromString(yaml);
        return MenuSpec.read(object, load("config.yml").getConfigurationSection("menus"));
    }

    private static MenuSpec.MenuButton text(String text) {
        return new MenuSpec.MenuButton(MenuSpec.Kind.TEXT, "", "", text, "", MenuSpec.Action.NONE, "",
                List.of(), "");
    }

    private static MenuSpec.MenuButton item(String label) {
        return new MenuSpec.MenuButton(MenuSpec.Kind.ITEM, "minecraft:diamond", "", label, "",
                MenuSpec.Action.NONE, "", List.of(), "");
    }

    @Test
    void specReadsPagesButtonsAndFallsBackToTheServerDefaults() throws Exception {
        MenuSpec spec = spec("""
                menu:
                  columns: 2
                  start: Missing
                  pages:
                    Main:
                      title: "<gold>Shop"
                      buttons:
                        - { kind: item, item: diamond, label: "Gems", action: page, value: Gems, if: "perm:a" }
                        - { kind: BLOCK, block: stone, action: command, value: "/spawn", also: [ "sound: x", " " ] }
                        - { text: "Plain" }
                        - { kind: TEXT, label: "Label wins", text: "old" }
                    gems:
                      buttons: []
                """);
        assertEquals(2, spec.columns());
        assertEquals(MenuSpec.Layout.GRID, spec.layout());
        assertEquals("main", spec.start());
        assertEquals(List.of("main", "gems"), List.copyOf(spec.pages().keySet()));
        MenuSpec.MenuPage main = spec.page("MAIN");
        assertNotNull(main);
        assertEquals("<gold>Shop", main.title());
        MenuSpec.MenuButton gems = main.buttons().get(0);
        assertEquals(MenuSpec.Kind.ITEM, gems.kind());
        assertEquals(MenuSpec.Action.PAGE, gems.action());
        assertEquals("gems", gems.value());
        assertTrue(gems.conditional());
        MenuSpec.MenuButton spawn = main.buttons().get(1);
        assertEquals("command:/spawn", spawn.command());
        assertEquals(List.of("sound: x"), spawn.also());
        MenuSpec.MenuButton plain = main.buttons().get(2);
        assertEquals(MenuSpec.Kind.TEXT, plain.kind());
        assertEquals(MenuSpec.Action.NONE, plain.action());
        assertFalse(plain.clickable());
        assertEquals("Plain", plain.label());
        assertEquals("Label wins", main.buttons().get(3).label());
        assertEquals("", plain.command());
        assertEquals(1.15D, spec.hoverScale(), EPSILON);
        assertEquals("#FFDF25", spec.hoverGlow());
        assertTrue(spec.autoBack());
    }

    @Test
    void noneTurnsGlowColourAndSoundsOffAndAnEmptyBackTextHidesBack() throws Exception {
        MenuSpec spec = spec("""
                menu:
                  hover: { glow: none, color: "OFF" }
                  sounds: { hover: none }
                  back: { text: "" }
                  pages: { main: { buttons: [] } }
                """);
        assertEquals("", spec.hoverGlow());
        assertEquals("", spec.hoverColor());
        assertEquals("", spec.hoverSound());
        assertFalse(spec.autoBack());
        assertFalse(spec.empty());
        assertTrue(spec("menu: {}").empty());
    }

    @Test
    void actionParsingIsForgivingAndOnlyRealActionsRun() {
        assertEquals(MenuSpec.Action.TELEPORT, MenuSpec.Action.parse(" teleport "));
        assertEquals(MenuSpec.Action.NONE, MenuSpec.Action.parse("nope"));
        assertEquals(MenuSpec.Action.NONE, MenuSpec.Action.parse(null));
        assertFalse(MenuSpec.Action.PAGE.runs());
        assertFalse(MenuSpec.Action.BACK.runs());
        assertTrue(MenuSpec.Action.GIVE.runs());
    }

    @Test
    void tintKeepsBoldButReplacesEveryColour() {
        assertEquals("<#FFDF25><b>Shop</b> now", MenuSpec.tint("<gradient:#00B0FF:#B24BF3><b>Shop</b></gradient> <gray>now", "#FFDF25"));
        assertEquals("<gold>Shop", MenuSpec.tint("&aShop", "gold"));
        assertEquals("<aqua>x", MenuSpec.tint("x", "<aqua>"));
        assertEquals("<gold><white><sprite:items:item/book></white><gold> Rules", MenuSpec.tint("<sprite:items:item/book> <white>Rules", "gold"));
        assertEquals("<gold><white><head:Steve></white><gold> me", MenuSpec.tint("<head:Steve> me", "gold"));
        assertEquals("<red>x", MenuSpec.tint("<red>x", ""));
    }

    @Test
    void gridCentresRowsAndTheShortLastRow() throws Exception {
        MenuSpec spec = spec("menu: { columns: 3, spacing: 1.0, row-spacing: 1.0, pages: { main: { buttons: [] } } }");
        List<MenuSpec.MenuButton> buttons = List.of(text("a"), text("b"), text("c"), text("d"), text("e"));
        MenuLayout.Result layout = MenuLayout.of(spec, "", buttons, false, TEXT_CENTER);
        assertEquals(5, layout.cells().size());
        assertEquals(1.0D, layout.top(), EPSILON);
        assertEquals(-1.0D, layout.bottom(), EPSILON);
        assertEquals(1.5D, layout.halfWidth(), EPSILON);
        assertEquals(-1.0D, layout.cells().get(0).x(), EPSILON);
        assertEquals(0.5D, layout.cells().get(0).y(), EPSILON);
        assertEquals(1.0D, layout.cells().get(2).x(), EPSILON);
        assertEquals(-0.5D, layout.cells().get(3).x(), EPSILON);
        assertEquals(0.5D, layout.cells().get(4).x(), EPSILON);
        assertEquals(-0.5D, layout.cells().get(4).y(), EPSILON);
        assertEquals(4, MenuLayout.hit(layout.cells(), 0.6D, -0.4D));
        assertEquals(0, MenuLayout.hit(layout.cells(), -1.2D, 0.7D));
        assertEquals(-1, MenuLayout.hit(layout.cells(), 0.0D, 3.0D));
        assertEquals(-1, MenuLayout.hit(layout.cells(), -1.2D, -0.5D));
    }

    @Test
    void titleAndBackGetTheirOwnRowsAndTextIsCentredOnItsRow() throws Exception {
        MenuSpec spec = spec("menu: { columns: 2, spacing: 1.0, row-spacing: 1.0, title-size: 1.0, pages: { main: { buttons: [] } } }");
        List<MenuSpec.MenuButton> buttons = new ArrayList<>(List.of(item("Gems"), item("")));
        buttons.add(MenuSpec.MenuButton.back("Back"));
        MenuLayout.Result layout = MenuLayout.of(spec, "Title", buttons.subList(0, 2), true, TEXT_CENTER);
        double title = 2.0D * TEXT_CENTER + 0.08D;
        double back = 0.55D;
        double height = title + 1.0D + back;
        assertEquals(height / 2.0D, layout.top(), EPSILON);
        MenuLayout.Element head = layout.elements().get(0);
        assertEquals(MenuLayout.Part.TITLE, head.part());
        assertEquals(layout.top() - title / 2.0D - TEXT_CENTER, head.y(), EPSILON);
        assertEquals(3, layout.cells().size());
        MenuLayout.Cell backCell = layout.cells().get(2);
        assertEquals(2, backCell.slot());
        assertEquals(layout.bottom() + back / 2.0D, backCell.y(), EPSILON);
        long labels = layout.elements().stream().filter(e -> e.part() == MenuLayout.Part.LABEL).count();
        assertEquals(1, labels);
        MenuLayout.Element lonely = layout.elements().stream()
                .filter(e -> e.slot() == 1 && e.part() == MenuLayout.Part.ICON).findFirst().orElseThrow();
        assertEquals(layout.cells().get(1).y(), lonely.y(), EPSILON);
        assertEquals(2, MenuLayout.rows("a<newline>b"));
        assertEquals(1, MenuLayout.rows(""));
    }

    @Test
    void listPutsIconsLeftAndUsesTheWholeWidthForClicks() throws Exception {
        MenuSpec spec = spec("menu: { layout: LIST, list-width: 2.0, list-row-height: 0.5, icon-size: 0.4, pages: { main: { buttons: [] } } }");
        MenuLayout.Result layout = MenuLayout.of(spec, "", List.of(item("One"), text("Two")), false, TEXT_CENTER);
        assertEquals(1.0D, layout.halfWidth(), EPSILON);
        MenuLayout.Element icon = layout.elements().get(0);
        assertEquals(MenuLayout.Part.ICON, icon.part());
        assertEquals(-1.0D + 0.4D * 0.6D, icon.x(), EPSILON);
        assertEquals(1, MenuLayout.hit(layout.cells(), 0.95D, -0.3D));
        assertEquals(0, MenuLayout.hit(layout.cells(), -0.95D, 0.3D));
    }

    @Test
    void blockPoseCentresTheTurnedCubeAndFoldSquashesToTheMiddleLine() {
        MenuFold.Pose block = MenuFold.block(0.5D, 1.0D, 0.0D, 0.4D);
        Vector3f middle = MenuFold.rotate(MenuFold.ISOMETRIC, new Vector3f(0.5F, 0.5F, 0.5F));
        assertEquals(0.5D, block.translation().x + middle.x * 0.4D, EPSILON);
        assertEquals(1.0D, block.translation().y + middle.y * 0.4D, EPSILON);
        assertEquals(0.0D, block.translation().z + middle.z * 0.4D, EPSILON);
        Vector3f unit = MenuFold.rotate(MenuFold.ISOMETRIC, new Vector3f(1.0F, 0.0F, 0.0F));
        assertEquals(1.0D, Math.sqrt(unit.x * unit.x + unit.y * unit.y + unit.z * unit.z), EPSILON);

        MenuFold.Pose rest = new MenuFold.Pose(new Vector3f(0.2F, 0.6F, 0.0F), new Vector3f(1.0F, 1.0F, 1.0F));
        MenuFold.Pose closed = MenuFold.fold(rest, 0.0D, 0.0D);
        assertEquals(0.6D * MenuFold.FLAT, closed.translation().y, EPSILON);
        assertEquals(MenuFold.FLAT, closed.scale().y, EPSILON);
        assertEquals(1.0D, closed.scale().x, EPSILON);
        MenuFold.Pose half = MenuFold.fold(rest, 0.0D, 0.5D);
        assertEquals(0.3D, half.translation().y, EPSILON);
        MenuFold.Pose open = MenuFold.fold(rest, 0.0D, 1.0D);
        assertEquals(0.6D, open.translation().y, EPSILON);

        MenuFold.Pose grown = MenuFold.grow(rest, 0.0D, 0.5D, 2.0D);
        assertEquals(0.4D, grown.translation().x, EPSILON);
        assertEquals(0.7D, grown.translation().y, EPSILON);
        assertEquals(2.0D, grown.scale().z, EPSILON);
    }

    @Test
    void navigatorKeepsHistoryGoesBackAndRepairsRemovedPages() throws Exception {
        MenuSpec spec = spec("menu: { pages: { main: { buttons: [] }, shop: { buttons: [] }, gems: { buttons: [] } } }");
        MenuNavigator navigator = new MenuNavigator("main");
        assertFalse(navigator.canBack());
        assertFalse(navigator.open("main", spec));
        assertFalse(navigator.open("nowhere", spec));
        assertTrue(navigator.open("SHOP", spec));
        assertTrue(navigator.open("gems", spec));
        assertEquals("gems", navigator.page());
        assertTrue(navigator.back());
        assertEquals("shop", navigator.page());
        assertTrue(navigator.back());
        assertFalse(navigator.back());
        assertEquals("main", navigator.page());

        for (int i = 0; i < MenuNavigator.DEPTH + 5; i++) navigator.open(i % 2 == 0 ? "shop" : "gems", spec);
        int steps = 0;
        while (navigator.back()) steps++;
        assertEquals(MenuNavigator.DEPTH, steps);

        navigator.open("gems", spec);
        MenuSpec smaller = spec("menu: { pages: { main: { buttons: [] } } }");
        assertTrue(navigator.validate(smaller));
        assertEquals("main", navigator.page());
        assertFalse(navigator.canBack());
    }

    @Test
    void placeInFrontFacesThePlayer() {
        MenuPlace south = MenuPlace.facing(0.0D, 0.0D, 0.0D, 10.0D, 1.5D);
        assertEquals(0.0D, south.x(), EPSILON);
        assertEquals(1.5D, south.z(), EPSILON);
        assertEquals(0.0F, south.yaw(), EPSILON);
        MenuPlace east = MenuPlace.facing(0.0D, 0.0D, 4.0D, 0.0D, 1.0D);
        assertEquals(1.0D, east.x(), EPSILON);
        assertEquals(270.0F, east.yaw(), EPSILON);
        MenuPlace north = MenuPlace.facing(5.0D, 5.0D, 5.0D, -5.0D, 2.0D);
        assertEquals(-2.0D, north.z(), EPSILON);
        assertEquals(180.0F, north.yaw(), EPSILON);
        MenuPlace same = MenuPlace.facing(1.0D, 1.0D, 1.0D, 1.0D, 1.0D);
        assertEquals(1.0D, same.z(), EPSILON);
    }

    @Test
    void shippedStarterMenuIsValidAndUsesOnlyLibrarySymbols() throws Exception {
        YamlConfiguration config = load("config.yml");
        YamlConfiguration object = new YamlConfiguration();
        ConfigurationSection defaults = config.getConfigurationSection("defaults.menu");
        assertNotNull(defaults);
        for (Map.Entry<String, Object> entry : defaults.getValues(true).entrySet()) {
            if (!(entry.getValue() instanceof ConfigurationSection)) object.set(entry.getKey(), entry.getValue());
        }
        MenuSpec spec = MenuSpec.read(object, config.getConfigurationSection("menus"));
        assertEquals(List.of("main", "shop"), List.copyOf(spec.pages().keySet()));
        assertEquals("main", spec.start());
        for (MenuSpec.MenuPage page : spec.pages().values()) {
            for (MenuSpec.MenuButton button : page.buttons()) {
                if (button.action() == MenuSpec.Action.PAGE) assertTrue(spec.has(button.value()), button.value());
                assertTrue(button.clickable());
            }
        }
        Set<String> library = new HashSet<>();
        for (Map<?, ?> symbol : load("gui/symbols.yml").getMapList("symbols")) library.add(String.valueOf(symbol.get("symbol")));
        List<String> texts = new ArrayList<>();
        texts.add(config.getString("menus.back.text"));
        for (MenuSpec.MenuPage page : spec.pages().values()) {
            texts.add(page.title());
            page.buttons().forEach(button -> {
                texts.add(button.label());
                texts.add(button.value());
            });
        }
        for (String text : texts) {
            text.codePoints().filter(point -> point > 0x2000).forEach(point ->
                    assertTrue(library.contains(new String(Character.toChars(point))), text));
        }
    }

    @Test
    void editorFormsOnlyFilterOnKnownKindsAndActionsAndSchemaKnowsThem() throws Exception {
        YamlConfiguration forms = load("gui/hologram.yml");
        ConfigurationSection button = forms.getConfigurationSection("screens.menubutton");
        assertNotNull(button);
        Set<String> kinds = new HashSet<>();
        for (MenuSpec.Kind kind : MenuSpec.Kind.values()) kinds.add(kind.name());
        Set<String> actions = new HashSet<>();
        for (MenuSpec.Action action : MenuSpec.Action.values()) actions.add(action.name());
        for (Map<?, ?> field : button.getMapList("fields")) {
            if (field.get("kinds") instanceof List<?> list) list.forEach(kind -> assertTrue(kinds.contains(kind)));
            if (field.get("actions") instanceof List<?> list) list.forEach(action -> assertTrue(actions.contains(action)));
            if (field.get("options") instanceof List<?> list && "action".equals(field.get("key"))) {
                assertEquals(actions, new HashSet<>(list.stream().map(String::valueOf).toList()));
            }
        }
        for (String screen : List.of("menu", "menupages", "menupage", "menubutton", "menubuttonmore", "menulayout",
                "menusizes", "menuhover", "menustyle", "menulook", "menusounds", "menuattach")) {
            assertNotNull(forms.getConfigurationSection("screens." + screen), screen);
            assertNotNull(forms.getString("symbols.form." + screen), screen);
            for (Map<?, ?> link : forms.getMapList("screens." + screen + ".links")) {
                assertNotNull(forms.getConfigurationSection("screens." + link.get("form")), String.valueOf(link.get("form")));
            }
        }
        YamlConfiguration schema = load("schema.yml");
        boolean action = false;
        for (Map<?, ?> option : schema.getMapList("options")) {
            if (!((List<?>) option.get("keys")).contains("menu.pages.*.buttons.*.action")) continue;
            action = true;
            assertEquals(actions, new HashSet<>(((List<?>) option.get("values")).stream().map(String::valueOf).toList()));
        }
        assertTrue(action);
        YamlConfiguration messages = load("messages.yml");
        for (MenuSpec.Action each : MenuSpec.Action.values()) {
            assertNotNull(messages.getString("dialog.option.action." + each.name().toLowerCase()), each.name());
        }
    }
}
