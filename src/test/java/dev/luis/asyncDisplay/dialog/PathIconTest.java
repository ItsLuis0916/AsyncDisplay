package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathIconTest {

    private static final YamlConfiguration GUI = YamlConfiguration.loadConfiguration(new InputStreamReader(
            PathIconTest.class.getClassLoader().getResourceAsStream("gui/hologram.yml"), StandardCharsets.UTF_8));

    @Test
    void missingOrSectionIconsGiveNothing() {
        assertEquals("", Dialogs.symbol(GUI, ""));
        assertEquals("", Dialogs.symbol(GUI, null));
        assertEquals("", Dialogs.symbol(GUI, "button"));
        assertEquals("", Dialogs.symbol(GUI, "button.nothing-here"));
        assertTrue(Dialogs.symbol(GUI, "button.emotes").startsWith("<sprite:"));
    }

    @Test
    void everyPathStepHasAStringIcon() throws Exception {
        ConfigurationSection pages = GUI.getConfigurationSection("paths.pages");
        for (String page : pages.getKeys(false)) {
            String icon = Dialogs.symbol(GUI, "button." + pages.getString(page + ".icon", ""));
            assertTrue(icon.startsWith("<sprite:"), page + " " + icon);
        }
        for (String form : GUI.getConfigurationSection("screens").getKeys(false)) {
            assertFalse(Dialogs.symbol(GUI, "form." + form).contains("MemorySection"), form);
        }
        for (String id : List.of(Page.EMOTES, Page.EMOTE_GROUP, Page.COUNTDOWN, Page.COUNTDOWN_EDIT, Page.REACTION_ADD,
                Page.AUTO_HINT)) {
            assertTrue(pages.isConfigurationSection(id.substring(1)), id);
        }
        for (Field field : Page.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !(field.get(null) instanceof String id) || !id.startsWith("@")) continue;
            String key = id.substring(1);
            if (pages.isConfigurationSection(key)) assertFalse(pages.getString(key + ".icon", "").isBlank(), id);
        }
    }
}
