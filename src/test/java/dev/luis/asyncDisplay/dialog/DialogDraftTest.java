package dev.luis.asyncDisplay.dialog;

import io.papermc.paper.dialog.DialogResponseView;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import dev.luis.asyncDisplay.store.YamlPaths;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DialogDraftTest {

    private static DialogResponseView view(Map<String, Object> answers) {
        return new DialogResponseView() {
            @Override
            public BinaryTagHolder payload() {
                return BinaryTagHolder.binaryTagHolder("{}");
            }

            @Override
            public String getText(String key) {
                return (String) answers.get(key);
            }

            @Override
            public Boolean getBoolean(String key) {
                return (Boolean) answers.get(key);
            }

            @Override
            public Float getFloat(String key) {
                return (Float) answers.get(key);
            }
        };
    }

    @Test
    void aReshownPageKnowsItsEntryMovedUnderTheTypedValues() {
        Dialogs.Shown shown = new Dialogs.Shown("shop", "reactions.1", Map.of("effect", "POP"));

        assertTrue(shown.stale("shop", "reactions.1", Map.of("effect", "GLOW")));
        assertTrue(shown.stale("shop", "reactions.1", null));
        assertFalse(shown.stale("shop", "reactions.1", Map.of("effect", "POP")));
        assertFalse(shown.stale("shop", "reactions.2", null));
        assertFalse(shown.stale("spawn", "reactions.1", null));
    }

    @Test
    void anUnsavedNewReactionDoesNotTakeTheSlotSomebodyElseFilled() throws InvalidConfigurationException {
        Dialogs.Fresh made = new Dialogs.Fresh("shop", "reactions.1", Map.of("effect", "POP"));
        YamlConfiguration free = new YamlConfiguration();
        free.loadFromString("reactions:\n- effect: GLOW\n");
        YamlConfiguration taken = new YamlConfiguration();
        taken.loadFromString("reactions:\n- effect: GLOW\n- effect: SPIN\n");

        assertFalse(Dialogs.overtaken(free, "reactions.1", made, null));
        assertTrue(Dialogs.overtaken(taken, "reactions.1", made, null));
    }

    @Test
    void draftKeepsEveryKindOfInput() {
        Slider slider = Slider.of(0.0D, 100.0D, 1.0D, 1.0D, null, 10.0D, 0.0D);
        List<Dialogs.Field> fields = List.of(
                new Dialogs.Field("f0", "width", "", "int", slider),
                new Dialogs.Field("f1", "color", "", "color", new ColorChoice("red", "")),
                new Dialogs.Field("f2", "range", "", "choice", "0"),
                new Dialogs.Field("f3", "count", "", "int", "1"),
                new Dialogs.Field("f4", "scale", "", "number", "1"));

        Map<String, Object> draft = Dialogs.draft(view(Map.of("f0", 42.0F, "f1", "custom", "f1c", "#112233",
                "f2", "16", "f3", "7", "f4", "2.5")), fields);

        assertEquals(Map.of("width", 42.0F, "color", new ColorChoice("custom", "#112233"), "range", "16",
                "count", "7", "scale", "2.5"), draft);
    }

    @Test
    void draftLeavesUntouchedFieldsOut() {
        Slider slider = Slider.of(0.0D, 100.0D, 1.0D, 1.0D, null, 10.0D, 0.0D);
        List<Dialogs.Field> fields = List.of(
                new Dialogs.Field("f0", "width", "", "int", slider),
                new Dialogs.Field("f1", "color", "", "color", new ColorChoice("red", "")),
                new Dialogs.Field("f2", "text", "", "text", "a"),
                new Dialogs.Field("f3", "glow", "", "bool", false));

        Map<String, Object> draft = Dialogs.draft(view(Map.of("f0", 10.0F, "f1", "red", "f1c", "", "f2", "a",
                "f3", false)), fields);

        assertEquals(Map.of(), draft);
    }

    @Test
    void listEntryThatMovedIsNoLongerTheShownOne() throws Exception {
        String yaml = "reactions:\n- trigger: LOOK\n  value: a\n- trigger: NEAR\n  value: b\n";
        YamlConfiguration shown = new YamlConfiguration();
        shown.loadFromString(yaml);
        Object item = YamlPaths.get(shown, "reactions.0");
        YamlConfiguration now = new YamlConfiguration();
        now.loadFromString(yaml);

        assertTrue(Dialogs.indexed("reactions.0"));
        assertFalse(Dialogs.indexed("menu.pages.main"));
        assertTrue(Dialogs.sameItem(now, "reactions.0", item));

        YamlPaths.set(now, "reactions.0", null);

        assertFalse(Dialogs.sameItem(now, "reactions.0", item));
    }

    @Test
    void menuPageNamedWithDigitsIsNotTakenAsMoved() throws InvalidConfigurationException {
        String yaml = "menu:\n  pages:\n    '1':\n      title: Shop\n      buttons:\n      - label: a\n";
        YamlConfiguration shown = new YamlConfiguration();
        shown.loadFromString(yaml);
        YamlConfiguration now = new YamlConfiguration();
        now.loadFromString(yaml);
        Object item = Dialogs.item(shown, "menu.pages.1");

        assertTrue(Dialogs.sameItem(now, "menu.pages.1", item));

        now.set("menu.pages.1.title", "Other");

        assertFalse(Dialogs.sameItem(now, "menu.pages.1", item));
    }

    @Test
    void newCountdownDoesNotOverwriteOneAddedMeanwhile() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("countdowns.timer1.time", "12:00");

        assertEquals("timer2", CountdownInsert.put(config, null, "timer", Map.of("time", "18:00")));
        assertEquals("12:00", config.getString("countdowns.timer1.time"));
    }
}
