package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.hologram.AnimationReader;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.render.BedrockPop;
import dev.luis.asyncDisplay.render.PacketCounter;
import dev.luis.asyncDisplay.store.YamlPaths;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LastFindingsTest {

    private static YamlConfiguration resource(String name) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(LastFindingsTest.class.getResourceAsStream(name)), StandardCharsets.UTF_8));
    }

    private static YamlConfiguration reload(YamlConfiguration config) throws Exception {
        YamlConfiguration copy = new YamlConfiguration();
        copy.loadFromString(config.saveToString());
        return copy;
    }

    @Test
    void numberedPathsCreateAndExtendLists() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        assertTrue(YamlPaths.set(config, "animation.frames.0.text", "one"));
        assertTrue(YamlPaths.set(config, "animation.frames.1.text", "two"));
        YamlConfiguration saved = reload(config);
        assertInstanceOf(List.class, saved.get("animation.frames"));
        assertEquals(2, AnimationReader.read("a", saved.getConfigurationSection("animation")).frames().size());

        assertTrue(YamlPaths.set(saved, "animation.frames.1.text.1", "three"));
        assertEquals(List.of("two", "three"), YamlPaths.get(saved, "animation.frames.1.text"));
    }

    @Test
    void gapsAreRejectedAndRemovingNothingCreatesNothing() {
        YamlConfiguration config = new YamlConfiguration();
        assertFalse(YamlPaths.set(config, "animation.frames.2.text", "late"));
        assertFalse(YamlPaths.set(config, "animation.frames.-1.text", "early"));
        assertTrue(YamlPaths.set(config, "animation.frames.0.text", null));
        assertTrue(config.getKeys(false).isEmpty());
        assertTrue(YamlPaths.set(config, "animation.interactive.pages.1.lines.0.text", "page"));
        assertTrue(config.isConfigurationSection("animation.interactive.pages.1"));
        assertInstanceOf(List.class, config.get("animation.interactive.pages.1.lines"));
    }

    @Test
    void numberKeyedMapIsRepaired() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("animation.frames.0.text", "one");
        config.set("animation.frames.1.text", "two");
        assertEquals("hint.frames-not-list", AnimationReader.hint(ObjectType.HOLOGRAM, config));
        assertTrue(YamlPaths.set(config, "animation.frames.2.text", "three"));
        assertEquals(3, config.getList("animation.frames").size());
        assertNull(AnimationReader.hint(ObjectType.HOLOGRAM, config));
    }

    @Test
    void framesThatCannotPlayGetAHint() {
        YamlConfiguration config = new YamlConfiguration();
        assertNull(AnimationReader.hint(ObjectType.HOLOGRAM, config));
        config.set("animation.frames", List.of("a", "b"));
        assertNull(AnimationReader.hint(ObjectType.HOLOGRAM, config));
        assertEquals("hint.frames-unused", AnimationReader.hint(ObjectType.NPC, config));
        config.set("animation.enabled", false);
        assertEquals("hint.frames-disabled", AnimationReader.hint(ObjectType.HOLOGRAM, config));
        YamlConfiguration messages = resource("/messages.yml");
        for (String key : List.of("hint.frames-not-list", "hint.frames-disabled", "hint.frames-unused",
                "hint.frames-paged", "invalid.index")) {
            assertTrue(messages.isString(key), key);
        }
    }

    @Test
    void packetCounterKeepsTheLastBusyTick() {
        PacketCounter counter = new PacketCounter();
        counter.add(3L);
        counter.add(2L);
        assertEquals(5L, counter.pending());
        counter.roll();
        counter.roll();
        assertEquals(5, counter.last());
        assertEquals(0L, counter.pending());
        String line = resource("/messages.yml").getStringList("debug-packets").getFirst();
        assertTrue(line.contains("{holograms}") && line.contains("{npcs}") && line.contains("{reactions}"));
    }

    @Test
    void consoleWaitsForQueuedAnswers() {
        ObjectService service = new ObjectService(null, null, null, null);
        List<String> answers = new ArrayList<>();
        service.run(() -> {
            try {
                Thread.sleep(100L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            answers.add("saved");
        });
        service.await(5000L);
        assertEquals(List.of("saved"), answers);
        service.shutdown();
        service.await(5000L);
        assertTrue(resource("/config.yml").getLong("commands.console-wait-millis") > 0L);
    }

    @Test
    void bedrockPopRestylesEveryPart() {
        YamlConfiguration config = resource("/config.yml");
        BedrockPop tint = BedrockPop.read(config);
        assertEquals(BedrockPop.Mode.TINT, tint.mode());
        Component text = Component.text("a").append(Component.text("b").decoration(TextDecoration.BOLD, false));
        assertEquals(tint.color(), tint.apply(text).children().getFirst().color());
        config.set("life.bedrock.pop", "bold");
        assertEquals(TextDecoration.State.TRUE,
                BedrockPop.read(config).apply(text).children().getFirst().decoration(TextDecoration.BOLD));
        config.set("life.bedrock.pop", "none");
        assertEquals(text, BedrockPop.read(config).apply(text));
    }
}
