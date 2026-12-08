package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.animation.SlidePreset;
import dev.luis.asyncDisplay.dialog.Labels;
import dev.luis.asyncDisplay.dialog.ObjectList;
import dev.luis.asyncDisplay.dialog.StateLine;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.EmoteSupport;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuTest {

    private static final Pattern KEY = Pattern.compile("\"(dialog\\.[a-z0-9.-]*[a-z0-9])(\\.?)\"");
    private static final Pattern LABEL = Pattern.compile("label\\(\"([a-z-]+)\"\\)");

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                MenuTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static ObjectList.Slice slice(int entries, int page) {
        List<DisplayObject> objects = new ArrayList<>();
        for (int i = 0; i < entries; i++) {
            objects.add(new DisplayObject("o" + i, "o" + i, ObjectType.HOLOGRAM,
                    new Position("world", 0, 0, 0, 0, 0), ""));
        }
        return ObjectList.slice(objects, page, 12);
    }

    private static String plain(String raw) {
        return raw.replaceAll("(?<!\\\\)<[^<>]*>", "");
    }

    @Test
    void startPageHoldsFewButtonsInAFixedOrder() throws Exception {
        assertEquals(List.of("kinds", "search", "create", "mode", "editor"),
                ObjectList.HOME);
        YamlConfiguration messages = load("messages.yml");
        assertEquals("36 objects on this server",
                plain(messages.getString("dialog.home.count")).replace("{count}", "36"));
    }

    @Test
    void listShowsPagingOnlyWhenNeeded() {
        assertEquals(List.of("sort", "search"), ObjectList.controls(0, 1));
        assertEquals(List.of("next", "sort", "search"), ObjectList.controls(0, 3));
        assertEquals(List.of("previous", "next", "sort", "search"), ObjectList.controls(1, 3));
        assertEquals(List.of("previous", "sort", "search"), ObjectList.controls(2, 3));
    }

    @Test
    void listHeaderNamesFilterOrderAndPage() throws Exception {
        YamlConfiguration messages = load("messages.yml");
        ObjectList.View view = ObjectList.View.start(ObjectList.Sort.DISTANCE);
        assertEquals("Holograms · nearest first · page 1/3", plain(ObjectList.header(
                view.browse(ObjectType.HOLOGRAM, false, ""), slice(30, 0), messages::getString)));
        assertEquals("Search: xyz · this world · no matches · page 1/1", plain(ObjectList.header(
                view.world(true).browse(null, false, "xyz"), slice(0, 0), messages::getString)));
        assertEquals("Nearby", plain(ObjectList.filter(view.browse(null, true, ""), messages::getString)));
        assertEquals("All objects", plain(ObjectList.filter(view, messages::getString)));
        assertEquals("Image or QR code", plain(ObjectList.filter(view.kind("image"), messages::getString)));
        for (String kind : ObjectList.KINDS) assertTrue(messages.isString("dialog.content." + kind), kind);
        assertTrue(ObjectList.filter(view.search("<red>"), messages::getString).contains("\\<red>"));
    }

    @Test
    void browsingKeepsWorldAndSortAndStartsAtPageOne() {
        ObjectList.View view = ObjectList.View.start(ObjectList.Sort.NAME).world(true).page(2);
        ObjectList.View next = view.browse(ObjectType.NPC, false, "");
        assertEquals(new ObjectList.View(ObjectType.NPC, null, true, false, "", ObjectList.Sort.NAME, 0), next);
        assertEquals(view, view.world(true));
    }

    @Test
    void longNamesAreCutAtTheEnd() {
        assertEquals("short", ObjectList.shorten("short", 22));
        String cut = ObjectList.shorten("demo_s12_a_very_long_namensschild", 22);
        assertEquals(22, cut.length());
        assertEquals("demo_s12_a_very_long_\u2026", cut);
    }

    @Test
    void noDialogLabelIsARawMessageKey() throws Exception {
        YamlConfiguration messages = load("messages.yml");
        List<String> keys = new ArrayList<>();
        for (String file : List.of("dialog/Dialogs.java", "dialog/ObjectList.java")) {
            String source = Files.readString(Path.of("src/main/java/dev/luis/asyncDisplay", file));
            Matcher key = KEY.matcher(source);
            while (key.find()) {
                if (key.group(2).isEmpty() && !load("config.yml").contains(key.group(1))
                        && !key.group(1).equals("dialog.button.filter")) {
                    keys.add(key.group(1));
                }
            }
            Matcher label = LABEL.matcher(source);
            while (label.find()) keys.add("dialog.button." + label.group(1));
        }
        var screens = load("gui/hologram.yml").getConfigurationSection("screens");
        for (String name : screens.getKeys(false)) {
            for (String list : List.of("actions", "object-actions")) {
                screens.getStringList(name + "." + list).forEach(action -> keys.add("dialog.button." + action));
            }
        }
        for (ObjectType type : ObjectType.values()) {
            keys.add("dialog.button.filter" + type.name().toLowerCase(java.util.Locale.ROOT) + "s");
        }
        for (ObjectList.Sort sort : ObjectList.Sort.values()) {
            String id = sort.name().toLowerCase(java.util.Locale.ROOT);
            keys.add("dialog.list.sorts." + id);
            keys.add("dialog.browse.order." + id);
        }
        for (String id : ObjectList.controls(1, 3)) keys.add("dialog.button." + id);
        for (String content : List.of("text", "item", "block", "npc")) keys.add("dialog.content." + content);
        for (String id : List.of("move", "angle")) keys.add("dialog.editor." + id + "-value");
        assertTrue(keys.size() > 60, keys.toString());
        for (String key : keys) assertTrue(messages.isString(key), key);
    }

    private static final Pattern RAW = Pattern.compile(
            "minecraft:|\\.yml|\\b[a-z]+\\.[a-z-]+\\.[a-z]|\\b[a-z]+/[a-z]|\\b(?!NPC\\b|AARRGGBB\\b)[A-Z_]{3,}\\b");
    private static final Pattern STATE = Pattern.compile("\\{([A-Za-z0-9._-]+)([#*^]?)(?:\\|[^}]*)?}");

    @Test
    void everyOptionHasAReadableName() throws Exception {
        YamlConfiguration messages = load("messages.yml");
        ConfigurationSection screens = load("gui/hologram.yml").getConfigurationSection("screens");
        int checked = 0;
        for (String name : screens.getKeys(false)) {
            for (Map<?, ?> field : screens.getConfigurationSection(name).getMapList("fields")) {
                List<String> values = new ArrayList<>();
                if (field.get("options") instanceof List<?> options) {
                    options.forEach(option -> values.add(String.valueOf(option)));
                }
                if ("preset".equals(field.get("type"))) {
                    values.add("-");
                    for (SlidePreset preset : SlidePreset.values()) values.add(preset.name());
                }
                String key = String.valueOf(field.get("key"));
                for (String value : values) {
                    String id = value.equals("-") ? "keep" : value.toLowerCase(java.util.Locale.ROOT).replace('_', '-');
                    assertTrue(messages.isString("dialog.option." + key.replace('.', '-') + "." + id)
                            || messages.isString("dialog.option.common." + id), name + " " + key + " " + value);
                    String label = new Labels(messages).option(key, value);
                    assertFalse(label.equals(value) || label.contains("_") || RAW.matcher(label).find(), label);
                    checked++;
                }
            }
        }
        assertTrue(checked > 100, String.valueOf(checked));
    }

    @Test
    void noMenuTextShowsEnumRegistryOrPathValues() throws Exception {
        List<String> shown = new ArrayList<>();
        collect(load("messages.yml").getConfigurationSection("dialog"), shown);
        YamlConfiguration gui = load("gui/hologram.yml");
        for (String section : List.of("intros", "choices")) collect(gui.getConfigurationSection(section), shown);
        shown.add(gui.getString("colors.own"));
        gui.getMapList("colors.presets").forEach(preset -> shown.add(String.valueOf(preset.get("label"))));
        ConfigurationSection screens = gui.getConfigurationSection("screens");
        for (String name : screens.getKeys(false)) {
            ConfigurationSection screen = screens.getConfigurationSection(name);
            shown.add(screen.getString("title"));
            shown.addAll(screen.getStringList("state"));
            for (String list : List.of("fields", "links", "extra-links", "life-links")) {
                screen.getMapList(list).forEach(entry -> shown.add(String.valueOf(entry.get("label"))));
            }
        }
        for (String text : shown) {
            String visible = plain(text.replaceAll("\\{[^}]*}", ""));
            assertFalse(RAW.matcher(visible).find(), text);
        }
    }

    private static void collect(ConfigurationSection section, List<String> into) {
        for (Object value : section.getValues(true).values()) {
            if (value instanceof String text) into.add(text);
            if (value instanceof List<?> list) list.forEach(entry -> into.add(String.valueOf(entry)));
        }
    }

    @Test
    void stateLinesNameStoredValues() throws Exception {
        ConfigurationSection screens = load("gui/hologram.yml").getConfigurationSection("screens");
        List<String> named = new ArrayList<>(List.of("world", "item", "block", "key", "value"));
        for (String name : screens.getKeys(false)) {
            for (Map<?, ?> field : screens.getConfigurationSection(name).getMapList("fields")) {
                if ("option".equals(field.get("type"))) named.add(String.valueOf(field.get("key")));
            }
        }
        for (String name : screens.getKeys(false)) {
            for (String line : screens.getConfigurationSection(name).getStringList("state")) {
                Matcher matcher = STATE.matcher(line);
                while (matcher.find()) {
                    if (named.contains(matcher.group(1))) assertEquals("^", matcher.group(2), name + " " + line);
                }
            }
        }
        Labels labels = new Labels(load("messages.yml"));
        StateLine state = new StateLine("on", "off", "-", 32);
        Map<String, Object> values = Map.of("world", "world_nether", "item", "minecraft:diamond_sword[damage=1]",
                "bedrock.mode", false, "value", "look-around");
        assertEquals("Nether Diamond sword Nothing Look around Head first -",
                state.fill("{world^} {item^} {bedrock.mode^} {value^} {look.mode^|HEAD} {effect^}", values::get,
                        (key, value) -> labels.state(key, value, "world", 32)));
    }

    @Test
    void worldsAndIdsStayShort() throws Exception {
        Labels labels = new Labels(load("messages.yml"));
        assertEquals("Nether", labels.world("world_nether", "world", 10));
        assertEquals("The End", labels.world("world_the_end", "world", 10));
        assertEquals("farm Nether", labels.world("farm_nether", "world", 12));
        assertEquals("lobby", labels.world("lobby", "world", 10));
        assertEquals("a_very_lo…", labels.world("a_very_long_world", "world", 10));
        assertEquals("Zombie villager", Labels.readable("minecraft:zombie_villager"));
        assertEquals("minecraft:zombie_villager", Labels.entityId("Zombie villager"));
        assertEquals("minecraft:stone", Labels.fullId("stone"));
        assertEquals("pack:thing", Labels.fullId("pack:thing"));
        assertEquals("minecraft:stick[item_name='a:b']", Labels.fullId("stick[item_name='a:b']"));
    }

    @Test
    void rigOnlyEmotesNeedTheRig() throws Exception {
        try {
            Emote.register(EmoteLibrary.read(List.of(load("rig/emotes.yml"))).fallbacks());
            List<Emote> all = List.of(Emote.values());
            assertEquals(List.of(Emote.WAVE, Emote.SWING, Emote.SIT, Emote.LOOK_AROUND, Emote.NOD, Emote.SNEAK,
                            Emote.SHAKE),
                    EmoteSupport.playable(all, false));
            assertEquals(all, EmoteSupport.playable(all, true));
            for (String name : List.of("bow", "cheer", "clap", "point", "dance")) {
                assertTrue(Emote.parse(name).rigOnly(), name);
            }
        } finally {
            Emote.register(Map.of());
        }
        ConfigurationSection screens = load("gui/hologram.yml").getConfigurationSection("screens");
        assertTrue(screens.getMapList("npc.links").stream().anyMatch(link -> "npcemotes".equals(link.get("form"))));
    }

    @Test
    void emptyResultsSayWhyAndDropSorting() throws Exception {
        YamlConfiguration messages = load("messages.yml");
        ObjectList.View view = ObjectList.View.start(ObjectList.Sort.DISTANCE);
        assertEquals("No objects match xyz", plain(ObjectList.empty(view.search("xyz"), 48, messages::getString))
                .replace("<#00B0FF>", ""));
        assertEquals("Nothing within 48 m", plain(ObjectList.empty(view.browse(null, true, ""), 48,
                messages::getString)).replace("<#00B0FF>", ""));
        assertNull(ObjectList.empty(view, 48, messages::getString));
        assertEquals(List.of("search"), ObjectList.controls(0, 1, true));
        assertEquals(List.of("sort", "search"), ObjectList.controls(0, 1, false));
        assertEquals("<#00B0FF>AsyncDisplay", messages.getString("dialog.home.title"));
    }

    @Test
    void reopenedListKeepsItsPage() {
        ObjectList.View view = ObjectList.View.start(ObjectList.Sort.DISTANCE);
        ObjectList.View holograms = view.browse(ObjectType.HOLOGRAM, false, "").page(2);
        Map<String, Integer> pages = Map.of(holograms.key(), holograms.page());
        assertEquals(2, view.browse(ObjectType.HOLOGRAM, false, "").resume(pages).page());
        assertEquals(0, view.browse(ObjectType.NPC, false, "").resume(pages).page());
        assertEquals(0, view.browse(ObjectType.HOLOGRAM, false, "x").resume(pages).page());
    }

    @Test
    void noYamlKeyTurnsIntoABoolean() throws IOException {
        for (String name : List.of("messages.yml", "gui/hologram.yml", "config.yml", "rig/emotes.yml")) {
            try (InputStream stream = MenuTest.class.getResourceAsStream("/" + name)) {
                assertStringKeys(name, new Yaml().load(stream));
            }
        }
    }

    private static void assertStringKeys(String path, Object node) {
        if (node instanceof Map<?, ?> map) {
            map.forEach((key, value) -> {
                assertTrue(!(key instanceof Boolean), path + " has a boolean key");
                assertStringKeys(path + "." + key, value);
            });
        } else if (node instanceof List<?> list) {
            list.forEach(value -> assertStringKeys(path, value));
        }
    }

    @Test
    void emoteChoicesFollowTheRegistryIncludingOwnEmotes() throws Exception {
        YamlConfiguration own = new YamlConfiguration();
        own.loadFromString("emotes:\n  my-dance:\n    fallback: none\n");
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml"), own));
        try {
            Emote.register(library.fallbacks());
            List<Emote> all = List.of(Emote.values());
            List<String> idle = Emote.choices("NONE", all);
            assertEquals("NONE", idle.get(0));
            assertTrue(idle.containsAll(List.of("WAVE", "BOW", "MY_DANCE")), idle.toString());
            assertTrue(Emote.choices(null, all).containsAll(List.of("look-around", "my-dance")));
            assertEquals("My dance", Emote.parse("my-dance").title());

            YamlConfiguration gui = load("gui/hologram.yml");
            YamlConfiguration messages = load("messages.yml");
            for (Emote emote : all) {
                if (emote.key().equals("my-dance")) continue;
                assertNotNull(gui.getString("symbols.emote." + emote.key()), emote.key());
                assertNotNull(messages.getString("dialog.emote." + emote.key()), emote.key());
            }

            ValueCheck check = new ValueCheck(load("schema.yml"), null, raw -> true, raw -> true, raw -> true);
            for (String value : List.of("NONE", "my-dance", "MY_DANCE", "wave")) {
                assertNull(check.check(new YamlConfiguration(), idleEmote(value)), value);
            }
            assertEquals("invalid.option", check.check(new YamlConfiguration(), idleEmote("moonwalk")).message());
        } finally {
            Emote.register(Map.of());
        }
    }

    private static YamlConfiguration idleEmote(String value) {
        YamlConfiguration object = new YamlConfiguration();
        object.set("emote.idle", value);
        return object;
    }
}
