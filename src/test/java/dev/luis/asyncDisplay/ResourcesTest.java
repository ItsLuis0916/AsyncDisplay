package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.hologram.HologramSpec;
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
        ConfigurationSection forms = load("gui/hologram.yml").getConfigurationSection("forms");
        YamlConfiguration messages = load("messages.yml");
        for (String name : forms.getKeys(false)) {
            ConfigurationSection form = forms.getConfigurationSection(name);
            for (Map<?, ?> link : form.getMapList("links")) {
                assertTrue(forms.isConfigurationSection(String.valueOf(link.get("form"))), name + " " + link);
            }
            if (form.isConfigurationSection("list")) {
                assertTrue(forms.isConfigurationSection(form.getString("list.item")), name);
                assertNotNull(form.get("list.new"), name);
            }
            for (String action : form.getStringList("actions")) {
                assertTrue(messages.isString("dialog.button." + action), action);
            }
        }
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
