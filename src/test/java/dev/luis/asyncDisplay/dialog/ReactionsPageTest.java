package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactionsPageTest {

    private static YamlConfiguration resource(String path) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                ReactionsPageTest.class.getClassLoader().getResourceAsStream(path), StandardCharsets.UTF_8));
    }

    private static final ConfigurationSection LAYOUT = resource("gui/hologram.yml").getConfigurationSection("reaction-page");
    private static final Labels LABELS = new Labels(resource("messages.yml"));

    @Test
    void reactionsLandUnderTheirTriggerWithReadableNames() {
        List<Map<?, ?>> reactions = List.of(
                Map.of("trigger", "LOOK", "effect", "GLOW", "color", "blue"),
                Map.of("trigger", "CLICK", "effect", "COMMAND", "value", "shop"),
                Map.of("trigger", "LOOK", "effect", "SOUND", "value", "minecraft:block.note_block.bell 0.8 1.4"),
                Map.of("trigger", "right-click", "effect", "MESSAGE", "value", List.of("<white>Hi <b>there", "two")),
                Map.of("trigger", "IDLE", "effect", "POP", "scale", 1.1D),
                Map.of("trigger", "LOOK_AWAY", "effect", "ACTIONBAR", "value", ""));
        List<ReactionsPage.Section> sections = ReactionsPage.sections(LAYOUT);
        assertEquals(List.of("look", "near", "leave", "click", "always"),
                sections.stream().map(ReactionsPage.Section::key).toList());
        Map<ReactionsPage.Section, List<ReactionsPage.Item>> grouped =
                ReactionsPage.group(sections, reactions, java.util.Set.of(), LAYOUT, LABELS);
        List<ReactionsPage.Item> look = grouped.get(sections.get(0));
        assertEquals(List.of(0, 2, 5), look.stream().map(ReactionsPage.Item::index).toList());
        assertEquals("Glow blue", look.get(0).name());
        assertEquals("Sound: bell", look.get(1).name());
        assertEquals("Looks away: Actionbar: off", look.get(2).name());
        assertTrue(grouped.get(sections.get(1)).isEmpty());
        List<ReactionsPage.Item> click = grouped.get(sections.get(3));
        assertEquals("Command: /shop", click.get(0).name());
        assertEquals("Right click: Message: Hi there", click.get(1).name());
        assertEquals("Pop 110%", grouped.get(sections.get(4)).getFirst().name());
    }

    @Test
    void automaticHintShowsForClickableObjectsUntilAnActionbarExists() {
        List<Map<?, ?>> clicks = List.of(Map.of("trigger", "RIGHT_CLICK", "effect", "MESSAGE", "value", "Hi"));
        assertTrue(ReactionsPage.automatic(clicks, false));
        assertTrue(ReactionsPage.automatic(List.of(), true));
        assertFalse(ReactionsPage.automatic(List.of(Map.of("trigger", "LOOK", "effect", "GLOW")), false));
        Map<String, Object> off = ReactionsPage.actionbar("");
        assertEquals(Map.of("trigger", "LOOK", "effect", "ACTIONBAR", "value", ""), off);
        List<Map<?, ?>> silenced = List.of(clicks.getFirst(), off);
        assertFalse(ReactionsPage.automatic(silenced, false));
        assertEquals("Actionbar: off", ReactionsPage.name(off, LAYOUT, LABELS));
        assertEquals("Actionbar: Right click to talk",
                ReactionsPage.name(ReactionsPage.actionbar("<white>Right click to talk"), LAYOUT, LABELS));
    }

    @Test
    void countdownTokensReadAsAWord() {
        assertEquals("Bossbar: Sale ends in (countdown)", ReactionsPage.name(Map.of("trigger", "NEAR", "effect", "BOSSBAR",
                "value", "<red>Sale ends in %countdown_shop_timer1%"), LAYOUT, LABELS));
    }

    @Test
    void emptyValuesDoNotLeaveDanglingMarks() {
        assertEquals("Command", ReactionsPage.name(Map.of("trigger", "CLICK", "effect", "COMMAND"), LAYOUT, LABELS));
        assertEquals("Pop", ReactionsPage.name(Map.of("trigger", "LOOK", "effect", "POP"), LAYOUT, LABELS));
    }

    @Test
    void addButtonsFindTheirSection() {
        List<ReactionsPage.Section> sections = ReactionsPage.sections(LAYOUT);
        assertEquals("click", ReactionsPage.of(sections, "CLICK").key());
        assertEquals("always", ReactionsPage.of(sections, "IDLE").key());
        assertTrue(LAYOUT.getStringList("effects").containsAll(List.of("ACTIONBAR", "TITLE", "BOSSBAR", "POPUP")));
    }
}
