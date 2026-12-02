package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.YamlPaths;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FindingsTest {

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                FindingsTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static ValueCheck.Problem set(String key, Object value) throws Exception {
        ValueCheck check = new ValueCheck(load("schema.yml"), load("config.yml").getConfigurationSection("limits"),
                "minecraft:diamond"::equals, "minecraft:stone"::equals, "robot"::equals);
        YamlConfiguration after = new YamlConfiguration();
        YamlPaths.set(after, key, value);
        ValueCheck.Problem problem = check.check(new YamlConfiguration(), after);
        if (problem != null) assertTrue(load("messages.yml").isString(problem.message()), problem.message());
        return problem;
    }

    @Test
    void brokenFileIsLogged() throws Exception {
        List<String> lines = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                lines.add(record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        ObjectService.log(logger, load("messages.yml").getString("log.broken"), "zt1");
        assertEquals(List.of("zt1.yml is not readable. The file stays untouched."), lines);
    }

    @Test
    void numbersAreTypedAndRanged() throws Exception {
        assertEquals("invalid.number", set("style.scale", "abc").message());
        assertEquals("invalid.range", set("style.scale", 1000).message());
        assertEquals("invalid.int", set("style.opacity", 1.5D).message());
        assertNull(set("style.scale", 2));
    }

    @Test
    void blocksAreChecked() throws Exception {
        assertEquals("invalid.block", set("block", "minecraft:nope").message());
        assertNull(set("block", "minecraft:stone"));
    }

    @Test
    void itemsAreChecked() throws Exception {
        assertEquals("invalid.item", set("item", "minecraft:nope").message());
        assertNull(set("item", "minecraft:diamond"));
    }

    @Test
    void optionsNameTheValidValues() throws Exception {
        ValueCheck.Problem problem = set("style.billboard", "BOGUS");
        assertEquals("invalid.option", problem.message());
        assertEquals("CENTER, FIXED, VERTICAL, HORIZONTAL", problem.allowed());
        assertNull(set("style.billboard", "fixed"));
        assertNull(set("bedrock.mode", "OFF"));
        assertNull(set("animation.transition.easing", "ease-in"));
        assertEquals("invalid.bool", set("animation.repeat", "yes").message());
        assertEquals("invalid.model", set("model", "nope").message());
        assertEquals("invalid.key", set("style.sclae", 2).message());
        assertEquals("invalid.color", set("animation.bar.backdrop", "red").message());
    }

    @Test
    void everyFormFieldHasARule() throws Exception {
        var forms = load("gui/hologram.yml").getConfigurationSection("forms");
        Map<String, String> bases = Map.ofEntries(
                Map.entry("animation", "animation"), Map.entry("frame", "animation.frames.0"),
                Map.entry("transition", "animation"), Map.entry("bar", "animation.bar"),
                Map.entry("sound", "animation.sound"), Map.entry("interactive", "animation.interactive"),
                Map.entry("hover", "animation.interactive.hover"), Map.entry("switch", "animation.interactive.switch"),
                Map.entry("hoversound", "animation.interactive.hover.sound"),
                Map.entry("clicksound", "animation.interactive.click.sound"),
                Map.entry("line", "animation.interactive.pages.main.lines.0"));
        for (String name : forms.getKeys(false)) {
            for (Map<?, ?> field : forms.getConfigurationSection(name).getMapList("fields")) {
                if ("preset".equals(field.get("type"))) continue;
                String key = YamlPaths.join(bases.get(name), String.valueOf(field.get("key")));
                ValueCheck.Problem problem = set(key, "x");
                assertTrue(problem == null || !problem.message().equals("invalid.key"), key);
            }
        }
    }

    @Test
    void brokenFileGetsItsOwnMessage(@TempDir Path root) throws Exception {
        ObjectStore store = new ObjectStore(root, 5);
        Files.writeString(root.resolve("objects").resolve("zc2-2.yml"), "type: [broken");
        store.scan();
        assertTrue(store.broken("zc2-2"));
        assertEquals("store.damaged", ObjectService.conflictKey(store.broken("zc2-2")));
        assertNotNull(load("messages.yml").getString("store.damaged"));
    }
}
