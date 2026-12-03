package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.ObjectList;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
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
        assertEquals(List.of("holograms", "npcs", "models", "nearby", "search", "create", "wand", "editor"),
                ObjectList.HOME);
        YamlConfiguration messages = load("messages.yml");
        assertEquals("36 objects on this server",
                plain(messages.getString("dialog.home.count")).replace("{count}", "36"));
    }

    @Test
    void listShowsPagingOnlyWhenNeeded() {
        assertEquals(List.of("sort"), ObjectList.controls(0, 1));
        assertEquals(List.of("next", "sort"), ObjectList.controls(0, 3));
        assertEquals(List.of("previous", "next", "sort"), ObjectList.controls(1, 3));
        assertEquals(List.of("previous", "sort"), ObjectList.controls(2, 3));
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
        assertTrue(ObjectList.filter(view.search("<red>"), messages::getString).contains("\\<red>"));
    }

    @Test
    void browsingKeepsWorldAndSortAndStartsAtPageOne() {
        ObjectList.View view = ObjectList.View.start(ObjectList.Sort.NAME).world(true).page(2);
        ObjectList.View next = view.browse(ObjectType.NPC, false, "");
        assertEquals(new ObjectList.View(ObjectType.NPC, true, false, "", ObjectList.Sort.NAME, 0), next);
        assertEquals(view, view.world(true));
    }

    @Test
    void longNamesKeepStartAndEnd() {
        assertEquals("short", ObjectList.shorten("short", 22));
        String cut = ObjectList.shorten("demo_s12_a_very_long_namensschild", 22);
        assertEquals(22, cut.length());
        assertTrue(cut.startsWith("demo_s12") && cut.endsWith("schild") && cut.contains("…"), cut);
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
