package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.ObjectComponent;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourcesTest {

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                ResourcesTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    @Test
    void everyFormReferenceAndLabelExists() throws Exception {
        ConfigurationSection forms = load("gui/hologram.yml").getConfigurationSection("screens");
        YamlConfiguration messages = load("messages.yml");
        for (String name : forms.getKeys(false)) {
            ConfigurationSection form = forms.getConfigurationSection(name);
            for (Map<?, ?> link : java.util.stream.Stream.concat(form.getMapList("links").stream(),
                    form.getMapList("life-links").stream()).toList()) {
                assertTrue(forms.isConfigurationSection(String.valueOf(link.get("form"))), name + " " + link);
            }
            if (form.isConfigurationSection("list")) {
                assertTrue(forms.isConfigurationSection(form.getString("list.item")), name);
                assertNotNull(form.get("list.new"), name);
            }
            for (String action : java.util.stream.Stream.concat(form.getStringList("actions").stream(),
                    form.getStringList("object-actions").stream()).toList()) {
                assertTrue(messages.isString("dialog.button." + action), action);
            }
        }
    }

    @Test
    void everyFormAndButtonHasAnIconThatParses() throws Exception {
        YamlConfiguration gui = load("gui/hologram.yml");
        for (String form : gui.getConfigurationSection("screens").getKeys(false)) {
            assertIcon(gui, "symbols.form." + form);
        }
        for (String button : load("messages.yml").getConfigurationSection("dialog.button").getKeys(false)) {
            if (!button.equals("name") && !button.equals("type")) assertIcon(gui, "symbols.button." + button);
        }
        for (String type : List.of("text", "item", "block", "npc", "model")) {
            assertIcon(gui, "symbols.type." + type);
        }
    }

    private static void assertIcon(YamlConfiguration gui, String path) {
        String icon = gui.getString(path);
        assertNotNull(icon, path);
        assertTrue(TextFormat.parse(icon) instanceof ObjectComponent, path + " " + icon);
    }

    @Test
    void animationSectionIsReadLikeAsyncHoloAnim() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                content: TEXT
                text: [static]
                animation:
                  transition: {type: SLIDE, direction: LEFT}
                  bar: {mode: DOTS}
                  frames:
                    - text: [a, b]
                      duration-millis: 900
                    - single
                  interactive:
                    enabled: true
                    pages:
                      main:
                        lines:
                          - {text: go, click: page-next, static: true}
                """);
        HologramSpec spec = HologramSpec.read("x", yaml, 48.0F);
        assertTrue(spec.framed());
        assertTrue(spec.paged());
        assertEquals(2, spec.animation().frames().size());
        assertEquals(900L, spec.animation().frames().get(0).durationMillis());
        assertEquals("LEFT", spec.animation().transitionDirection().name());
        assertEquals("DOTS", spec.animation().bar().mode().name());
        assertEquals("page-next", spec.animation().interactive().page(0).lines().get(0).click());
        assertEquals(List.of("static"), spec.text());
    }
}
