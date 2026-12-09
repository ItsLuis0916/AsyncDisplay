package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.dialog.ColorChoice;
import dev.luis.asyncDisplay.dialog.FieldFilter;
import dev.luis.asyncDisplay.dialog.Page;
import dev.luis.asyncDisplay.dialog.Replies;
import dev.luis.asyncDisplay.dialog.Slider;
import dev.luis.asyncDisplay.dialog.StateLine;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DialogLayoutTest {

    private static final List<String> ROOTS = List.of("main", "npc", "model", "menu");
    private static final List<String> SCROLLING = List.of("style", "npcequipment", "pagebutton");
    private static final int VISIBLE = 720 / 2 - 33 - 33;
    private static final int GAP = 10;
    private static final int WIDGET = 20;
    private static final int CHECKBOX = 17;
    private static final int LABEL = 9 + 4;
    private static final List<Set<String>> SAME_MEANING = List.of(
            Set.of("type.text", "form.main"), Set.of("form.text", "form.linetext"),
            Set.of("type.npc", "form.npc"), Set.of("type.image", "form.image"), Set.of("type.model", "form.model"),
            Set.of("type.menu", "form.menu"), Set.of("form.pages", "form.menupages"), Set.of("form.page", "form.menupage"),
            Set.of("form.style", "form.modelstyle", "form.menustyle", "form.npcstyle"), Set.of("form.position", "form.barplace", "form.lineplace"),
            Set.of("form.animation", "form.modelanimation"), Set.of("form.npcactions", "form.interactive"),
            Set.of("form.hover", "form.linehover", "form.menuhover"), Set.of("form.timing", "form.reactiontiming"),
            Set.of("trigger.LOOK", "emote.look-around"), Set.of("button.create", "button.add", "button.addpoint"),
            Set.of("button.remove", "button.removepoint"), Set.of("button.play", "button.trigger"), Set.of("button.fromhand", "button.copyequipment"),
            Set.of("form.templates", "button.templates", "button.template"),
            Set.of("form.savetemplate", "button.savetemplate"), Set.of("button.save", "button.useemote", "button.attachsave"), Set.of("button.undo", "button.undodelete"),
            Set.of("form.attach", "button.partner", "form.menuattach"), Set.of("form.reactions", "button.reactionsat"),
            Set.of("form.npcrig", "button.rigon"), Set.of("form.npcemotes", "button.emotes"),
            Set.of("form.more", "form.npcmore", "form.modelmore", "form.menumore"));
    private static final List<String> UNBOUNDED = List.of("position.x", "position.y", "position.z");
    private static final Pattern SPRITE = Pattern.compile("<sprite:(items|blocks):((?:item|block)/[a-z0-9_]+)>");
    private static final Pattern HEAD = Pattern.compile("<head:([a-z0-9_/]+)>");

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                DialogLayoutTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    static Map<String, String> bases(ConfigurationSection screens) {
        Map<String, String> bases = new LinkedHashMap<>();
        for (String root : ROOTS) visit(screens, root, "", bases);
        return bases;
    }

    private static void visit(ConfigurationSection screens, String name, String base, Map<String, String> bases) {
        if (bases.putIfAbsent(name, base) != null) return;
        ConfigurationSection screen = screens.getConfigurationSection(name);
        List<Map<?, ?>> links = new ArrayList<>(screen.getMapList("links"));
        links.addAll(screen.getMapList("extra-links"));
        links.addAll(screen.getMapList("life-links"));
        for (Map<?, ?> link : links) {
            visit(screens, String.valueOf(link.get("form")),
                    join(base, link.get("path") == null ? "" : String.valueOf(link.get("path"))), bases);
        }
        if (screen.isConfigurationSection("list")) {
            String path = join(base, screen.getString("list.path"));
            visit(screens, screen.getString("list.item"),
                    join(path, screen.getBoolean("list.map") ? "main" : "0"), bases);
        }
    }

    private static String join(String base, String key) {
        if (base == null || base.isEmpty()) return key;
        return key.isEmpty() ? base : base + "." + key;
    }

    @Test
    void pageButtonsHaveOneScreenUnderPagesOnlyWithTheBar() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        YamlConfiguration config = load("config.yml");
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        List<String> owners = new ArrayList<>();
        for (String name : screens.getKeys(false)) {
            for (Map<?, ?> link : screens.getMapList(name + ".links")) {
                if (!"pagebutton".equals(link.get("form"))) continue;
                owners.add(name);
                assertEquals(Boolean.TRUE, link.get("bar"));
            }
        }
        assertEquals(List.of("textpages"), owners);
        List<String> keys = new ArrayList<>();
        for (Map<?, ?> field : screens.getMapList("pagebutton.fields")) {
            String key = String.valueOf(field.get("key"));
            keys.add(key.substring(key.indexOf('.') + 1));
            assertTrue(key.startsWith("page-bar-button."), key);
            if (field.get("standard-from") instanceof String from) {
                assertTrue(config.get(from) instanceof Number, from);
                assertEquals(((Number) field.get("default")).doubleValue(), config.getDouble(from), 1.0E-9D, from);
            }
            if ("color".equals(field.get("type"))) {
                assertTrue(gui.getMapList("colors.presets-" + field.get("presets")).stream()
                        .anyMatch(preset -> "default".equals(preset.get("value"))), key);
            }
        }
        assertEquals(List.of("size", "below", "gap", "color", "hover-color", "hover-scale", "separator",
                "separator-color", "cooldown-millis"), keys);
    }

    @Test
    void everyScreenCanBeReached() throws Exception {
        ConfigurationSection screens = load("gui/hologram.yml").getConfigurationSection("screens");
        assertEquals(screens.getKeys(false), bases(screens).keySet().stream().collect(
                java.util.stream.Collectors.toSet()));
    }

    @Test
    void noScreenHasMoreInputsThanConfigured() throws Exception {
        int max = load("config.yml").getInt("dialog.max-inputs");
        assertTrue(max > 0);
        ConfigurationSection screens = load("gui/hologram.yml").getConfigurationSection("screens");
        for (String name : screens.getKeys(false)) {
            List<Map<?, ?>> fields = screens.getConfigurationSection(name).getMapList("fields");
            Set<Object> effects = new HashSet<>();
            fields.forEach(field -> {
                if (field.get("effects") instanceof List<?> list) effects.addAll(list);
            });
            if (effects.isEmpty()) effects.add("");
            for (Object effect : effects) {
                int inputs = 0;
                for (Map<?, ?> field : fields) {
                    if (field.get("effects") instanceof List<?> list && !list.contains(effect)) continue;
                    inputs += "color".equals(field.get("type")) ? 2 : 1;
                }
                assertTrue(inputs <= max, name + " " + effect + " has " + inputs);
            }
        }
    }

    @Test
    void saveStaysVisibleWithoutScrollingAt720pGuiScaleTwo() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        int multiline = load("config.yml").getInt("dialog.multiline-height");
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        Set<String> items = new HashSet<>();
        for (String name : screens.getKeys(false)) {
            if (screens.isConfigurationSection(name + ".list")) items.add(screens.getString(name + ".list.item"));
        }
        for (String name : screens.getKeys(false)) {
            ConfigurationSection screen = screens.getConfigurationSection(name);
            List<Map<?, ?>> fields = screen.getMapList("fields");
            if (fields.isEmpty()) continue;
            int buttons = 1 + screen.getMapList("links").size() + screen.getMapList("extra-links").size()
                    + screen.getMapList("life-links").size() + screen.getStringList("actions").size()
                    + screen.getStringList("object-actions").size()
                    + (screen.isConfigurationSection("list") ? 1 : 0) + (items.contains(name) ? 1 : 0);
            Set<String> triggers = new HashSet<>(Set.of(""));
            Set<String> effects = new HashSet<>(Set.of(""));
            Set<String> kinds = new HashSet<>();
            Set<String> actions = new HashSet<>();
            for (Map<?, ?> field : fields) {
                if (field.get("triggers") instanceof List<?> list) list.forEach(entry -> triggers.add(String.valueOf(entry)));
                if (field.get("effects") instanceof List<?> list) list.forEach(entry -> effects.add(String.valueOf(entry)));
                if (field.get("kinds") instanceof List<?> list) list.forEach(entry -> kinds.add(String.valueOf(entry)));
                if (field.get("actions") instanceof List<?> list) list.forEach(entry -> actions.add(String.valueOf(entry)));
            }
            if (kinds.isEmpty()) kinds.add("");
            if (actions.isEmpty()) actions.add("");
            for (String combo : combos(triggers, effects, kinds, actions)) {
                String[] parts = combo.split("/", -1);
                String shown = name + (combo.equals("///") ? "" : " " + combo);
                int height = message(1) + GAP + Math.max(16, message(screen.getStringList("state").size()));
                int inputs = 0;
                for (Map<?, ?> field : fields) {
                    if (!FieldFilter.fits(field, parts[0], parts[1], parts[2], parts[3])) continue;
                    for (int input : heights(field, multiline)) {
                        height += GAP + input;
                        inputs++;
                    }
                }
                if (!Page.pinsSave(inputs, buttons)) {
                    assertTrue(height + GAP + WIDGET <= VISIBLE, shown + " hides Save at " + (height + GAP + WIDGET));
                } else if (!SCROLLING.contains(name)) {
                    assertTrue(height <= VISIBLE, shown + " needs scrolling at " + height);
                }
                if (SCROLLING.contains(name)) assertTrue(Page.pinsSave(inputs, buttons), shown + " must pin Save");
            }
        }
    }

    private static List<String> combos(Set<String> triggers, Set<String> effects, Set<String> kinds,
                                       Set<String> actions) {
        List<String> all = new ArrayList<>();
        for (String trigger : triggers) {
            for (String effect : effects) {
                for (String kind : kinds) {
                    for (String action : actions) all.add(trigger + "/" + effect + "/" + kind + "/" + action);
                }
            }
        }
        return all;
    }

    private static int message(int lines) {
        return lines == 0 ? 0 : lines * 9 + 8;
    }

    private static List<Integer> heights(Map<?, ?> field, int multiline) {
        return switch (String.valueOf(field.get("type"))) {
            case "bool" -> List.of(CHECKBOX);
            case "color", "group" -> List.of(WIDGET, LABEL + WIDGET);
            case "option", "preset" -> List.of(WIDGET);
            case "lines" -> List.of(LABEL + (field.get("height") instanceof Number set ? set.intValue() : multiline));
            default -> List.of(field.get("range") == null ? LABEL + WIDGET : WIDGET);
        };
    }

    @Test
    void oneIconAlwaysMeansTheSameThing() throws Exception {
        ConfigurationSection symbols = load("gui/hologram.yml").getConfigurationSection("symbols");
        Map<String, Set<String>> uses = new LinkedHashMap<>();
        for (String group : List.of("form", "trigger", "button", "emote", "emotegroup", "soundgroup", "type")) {
            ConfigurationSection section = symbols.getConfigurationSection(group);
            for (String key : section.getKeys(false)) {
                uses.computeIfAbsent(section.getString(key), icon -> new HashSet<>()).add(group + "." + key);
            }
        }
        uses.forEach((icon, ids) -> assertTrue(
                ids.size() == 1 || SAME_MEANING.stream().anyMatch(group -> group.containsAll(ids)), icon + " " + ids));
    }

    @Test
    void everyNumberWithARangeIsASliderInsideTheLimits() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        YamlConfiguration config = load("config.yml");
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        Map<String, String> bases = bases(screens);
        for (String name : screens.getKeys(false)) {
            for (Map<?, ?> field : screens.getConfigurationSection(name).getMapList("fields")) {
                String type = String.valueOf(field.get("type"));
                if (!type.equals("number") && !type.equals("int")) continue;
                String key = join(bases.get(name), String.valueOf(field.get("key")));
                if (UNBOUNDED.contains(key)) continue;
                assertTrue(field.get("range") instanceof List<?> range && range.size() == 3, key);
                List<?> range = (List<?>) field.get("range");
                double min = ((Number) range.get(0)).doubleValue();
                double top = ((Number) range.get(1)).doubleValue();
                double step = ((Number) range.get(2)).doubleValue();
                assertTrue(min < top && step > 0, key);
                assertTrue(gui.isConfigurationSection("units." + field.get("unit")), key);
                double factor = gui.getDouble("units." + field.get("unit") + ".factor", 1.0D);
                if (field.get("default") instanceof Number fallback) {
                    double shown = fallback.doubleValue() * factor;
                    assertTrue(shown >= min - 1.0E-6D && shown <= top + 1.0E-6D, key + " default");
                }
                List<Double> limit = config.getDoubleList("limits." + key);
                if (limit.size() != 2) continue;
                if (field.get("empty") == null) assertTrue(min / factor >= limit.get(0) - 1.0E-9D, key + " min");
                assertTrue(top / factor <= limit.get(1) + 1.0E-9D, key + " max");
            }
        }
    }

    @Test
    void iconsAreUniqueInEveryDialog() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        Map<String, Boolean> items = new HashMap<>();
        for (String name : screens.getKeys(false)) {
            ConfigurationSection list = screens.getConfigurationSection(name + ".list");
            if (list != null) items.put(list.getString("item"), list.getBoolean("map"));
        }
        for (String name : screens.getKeys(false)) {
            ConfigurationSection screen = screens.getConfigurationSection(name);
            boolean root = ROOTS.contains(name);
            List<String> titles = name.equals("main") ? List.of("type.text", "type.item", "type.block")
                    : List.of(root ? "type." + name : "form." + name);
            for (String title : titles) {
                List<String> shown = new ArrayList<>();
                shown.add(title);
                String content = title.substring(title.indexOf('.') + 1).toUpperCase(java.util.Locale.ROOT);
                List<Map<?, ?>> links = new ArrayList<>(screen.getMapList("links"));
                links.addAll(screen.getMapList("extra-links"));
                links.addAll(screen.getMapList("life-links"));
                for (Map<?, ?> link : links) {
                    if (link.get("when") instanceof List<?> when && !when.contains(content)) continue;
                    shown.add("form." + link.get("form"));
                }
                if (!screen.getMapList("fields").isEmpty()) shown.add("button.save");
                for (String action : screen.getStringList("actions")) shown.add("button." + action);
                for (String action : screen.getStringList("object-actions")) shown.add("button." + action);
                if (screen.isConfigurationSection("list")) {
                    shown.add("form." + screen.getString("list.item"));
                    shown.add("button.add");
                }
                if (items.containsKey(name)) {
                    if (!items.get(name)) shown.addAll(List.of("button.up", "button.down"));
                    shown.add("button.remove");
                }
                if (root) {
                    assertUnique(gui, name, with(shown, "button.objects", "button.close"));
                    assertUnique(gui, name, with(shown, "button.back"));
                } else {
                    assertUnique(gui, name, with(shown, "button.back"));
                }
            }
        }
        assertUnique(gui, "home", List.of("button.filterholograms", "button.filternpcs", "button.filtermodels",
                "button.nearby", "button.search", "button.create", "button.mode", "button.editor", "button.close"));
        assertUnique(gui, "list", List.of("button.previous", "button.next", "button.sort", "button.back"));
        assertUnique(gui, "search", List.of("button.search", "button.back"));
        assertUnique(gui, "create", List.of("button.create", "button.objects", "button.close"));
        assertUnique(gui, "editor", List.of("button.editor", "button.save", "button.back"));
        assertUnique(gui, "delete", List.of("type.text", "button.delete", "button.back"));
    }

    private static List<String> with(List<String> base, String... more) {
        List<String> all = new ArrayList<>(base);
        all.addAll(List.of(more));
        return all;
    }

    private static void assertUnique(YamlConfiguration gui, String dialog, List<String> ids) {
        Map<String, String> seen = new HashMap<>();
        for (String id : ids) {
            String icon = gui.getString("symbols." + id);
            assertNotNull(icon, dialog + " " + id);
            String other = seen.put(icon, id);
            assertNull(other, dialog + ": " + id + " and " + other + " share " + icon);
        }
    }

    @Test
    void everyIconExistsInTheClient() throws Exception {
        String configured = System.getProperty("client.jar");
        Path jar = configured != null ? Path.of(configured) : Path.of(String.valueOf(System.getenv("APPDATA")),
                "ModrinthApp", "meta", "versions", "26.2-0.20.1", "26.2-0.20.1.jar");
        assumeTrue(Files.isRegularFile(jar));
        String gui = load("gui/hologram.yml").saveToString();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            int found = 0;
            Matcher sprite = SPRITE.matcher(gui);
            while (sprite.find()) {
                assertEquals(sprite.group(1), sprite.group(2).substring(0, sprite.group(2).indexOf('/')) + "s",
                        sprite.group());
                assertNotNull(zip.getEntry("assets/minecraft/textures/" + sprite.group(2) + ".png"), sprite.group());
                found++;
            }
            Matcher head = HEAD.matcher(gui);
            while (head.find()) {
                assertNotNull(zip.getEntry("assets/minecraft/textures/" + head.group(1) + ".png"), head.group());
                found++;
            }
            assertTrue(found > 90);
        }
    }

    @Test
    void escGoesFromSubpageToFormToObjectToList() {
        Page list = Page.list(0);
        Page object = Page.push(list, Page.of("a", "main"));
        Page style = Page.push(object, Page.of("a", "style"));
        Page background = Page.push(style, Page.of("a", "stylebackground"));
        assertEquals(style, background.parent());
        assertEquals(object, background.parent().parent());
        assertEquals(list, background.parent().parent().parent());
        assertNull(background.parent().parent().parent().parent());
        assertEquals(background, Page.push(background, Page.of("a", "stylebackground")));
    }

    @Test
    void sliderKeepsUntouchedValuesAndScalesThem() {
        Slider percent = Slider.of(5, 1000, 5, 100, null, 1.0D, 1.0D);
        assertEquals(100.0F, percent.initial());
        assertTrue(percent.unchanged(100.0F));
        assertEquals(1.5D, percent.stored(150.0F));
        Slider wide = Slider.of(5, 1000, 5, 100, null, 40.0D, 1.0D);
        assertEquals(4000.0F, wide.end());
        Slider odd = Slider.of(0, 200, 1, 100, null, 0.28D, 0.0D);
        assertEquals(28.0F, odd.initial());
        assertEquals(0.29D, odd.stored(29.0F));
        Slider automatic = Slider.of(0, 800, 5, 100, 0.0D, null, 0.0D);
        assertEquals(0.0F, automatic.initial());
        assertNull(automatic.stored(0.0F));
        assertEquals(0.6D, automatic.stored(60.0F));
        Slider same = Slider.of(-5, 500, 5, 100, -0.05D, null, 0.0D);
        assertNull(same.stored(same.initial()));
        assertEquals(0.0D, same.stored(0.0F));
    }

    @Test
    void colourPresetsAndOwnValue() {
        List<String> presets = List.of("transparent", "default", "#80000000", "custom");
        ColorChoice preset = ColorChoice.of("#80000000", presets);
        assertNull(preset.changed("#80000000", ""));
        assertEquals("default", preset.changed("default", ""));
        assertEquals("#40FF0000", preset.changed("#80000000", "#40FF0000"));
        assertNull(preset.changed("custom", " "));
        ColorChoice own = ColorChoice.of("#123456", presets);
        assertEquals("custom", own.choice());
        assertNull(own.changed("custom", "#123456"));
        assertEquals("transparent", own.changed("transparent", "#123456"));
    }

    @Test
    void stateLineShowsValuesWithoutRunningTags() {
        StateLine state = new StateLine("on", "off", "-", 10);
        Map<String, Object> values = Map.of("a", 1.23456D, "b", true, "c", List.of("x", "y"),
                "d", "<red>hi", "e", "minecraft:stone");
        assertEquals("1.23 on 2 \\<red>hi stone - 48",
                state.fill("{a} {b} {c#} {d} {e} {f} {g|48}", values::get));
        assertEquals("1 block wide, 3 blocks high, 1 block, 2 blocks", state.fill(
                "{w|1} {w~|block|blocks} wide, {h} {h~|block|blocks} high, {z} {z~|block|blocks}, {y} {y~|block|blocks}",
                Map.of("h", 3, "z", 1.0D, "y", 2)::get));
        assertEquals("abcdefghij…", state.fill("{a}", key -> "abcdefghijklmnop"));
        assertEquals("…_block.hat", state.fill("{a}", key -> "minecraft:block.note_block.hat"));
        assertEquals("<red>hi<reset> <st>x<reset>", state.fill("{d*} {g*|<st>x}", values::get));
    }

    @Test
    void dialogRepliesStayOutOfTheChat() {
        List<Object> chat = new ArrayList<>();
        CommandSender player = (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, args) -> {
                    if (method.getName().equals("sendMessage")) chat.add(args[0]);
                    return method.getName().equals("getName") ? "Luis" : null;
                });
        Replies replies = new Replies(player);
        replies.sender().sendMessage(Component.text("DISPLAY > Size is not a number."));
        assertEquals("Size is not a number.", replies.last("DISPLAY > "));
        assertEquals("Luis", replies.sender().getName());
        assertTrue(chat.isEmpty());
        assertEquals("a b", Messages.fill("a {x}", "x", "b"));
    }
}
