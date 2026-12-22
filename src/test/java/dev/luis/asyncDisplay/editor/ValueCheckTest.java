package dev.luis.asyncDisplay.editor;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ValueCheckTest {

    private static ValueCheck check() throws Exception {
        try (InputStreamReader reader = new InputStreamReader(
                ValueCheckTest.class.getClassLoader().getResourceAsStream("schema.yml"), StandardCharsets.UTF_8)) {
            return new ValueCheck(YamlConfiguration.loadConfiguration(reader), null,
                    raw -> true, raw -> true, raw -> true);
        }
    }

    private static ValueCheck.Problem set(String path, String value) throws Exception {
        YamlConfiguration after = new YamlConfiguration();
        after.set(path, value);
        return check().check(new YamlConfiguration(), after);
    }

    @Test
    void colourKeysRefuseWordsThatShowNothing() throws Exception {
        for (String path : new String[]{"menu.hover.color", "menu.hover.glow", "page-bar-button.color",
                "page-bar-button.hover-color", "page-bar-button.separator-color", "pages.0.color"}) {
            ValueCheck.Problem problem = set(path, "banana");
            assertNotNull(problem, path);
            assertEquals("invalid.tint", problem.message(), path);
            assertNull(set(path, "aqua"), path);
            assertNull(set(path, "#00BFFC"), path);
            assertNull(set(path, ""), path);
        }
        assertNull(set("page-bar-button.color", "default"));
        assertNull(set("menu.hover.glow", "off"));
        assertNull(set("menu.hover.color", "<gold>"));
        assertNotNull(set("menu.hover.glow", "<gold>"));
    }

    @Test
    void oldValuesStayUntilTheyAreChanged() throws Exception {
        YamlConfiguration before = new YamlConfiguration();
        before.set("menu.hover.color", "banana");
        YamlConfiguration after = new YamlConfiguration();
        after.set("menu.hover.color", "banana");
        after.set("menu.spacing", 2);

        assertNull(check().check(before, after));
    }
}
