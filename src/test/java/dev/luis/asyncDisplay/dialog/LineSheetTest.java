package dev.luis.asyncDisplay.dialog;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LineSheetTest {

    @Test
    void readsListsStringsAndSplitTokens() {
        assertEquals(List.of("a", "", "b"), LineSheet.read(List.of("a", "", "b"), ""));
        assertEquals(List.of("a", " ", "b"), LineSheet.read("a<newline> <newline>b", "<newline>"));
        assertEquals(List.of("one"), LineSheet.read("one", ""));
        assertEquals(List.of(), LineSheet.read(null, ""));
    }

    @Test
    void noticesLinesChangedWhileTheEditorWasOpen() {
        List<String> opened = LineSheet.read(List.of("a", "b"), "");
        assertFalse(LineSheet.changed(List.of("a", "b"), "", opened));
        assertTrue(LineSheet.changed(List.of("a", "console"), "", opened));
        assertTrue(LineSheet.changed(List.of("a"), "", opened));
        assertFalse(LineSheet.changed(null, "", List.of()));
    }

    @Test
    void addRemoveAndMoveKeepTheChosenLine() {
        List<String> lines = new ArrayList<>(List.of("a", "b", "c"));
        assertEquals(1, LineSheet.add(lines, 0));
        assertEquals(List.of("a", "", "b", "c"), lines);
        LineSheet.put(lines, 1, "new");
        assertEquals(0, LineSheet.move(lines, 1, -1));
        assertEquals(List.of("new", "a", "b", "c"), lines);
        assertEquals(0, LineSheet.move(lines, 0, -1));
        assertEquals(3, LineSheet.move(lines, 2, 5));
        assertEquals(List.of("new", "a", "c", "b"), lines);
        assertEquals(2, LineSheet.remove(lines, 3));
        assertEquals(2, LineSheet.clamp(lines, 9));
        assertEquals(List.of("new", "a", "c"), lines);
        List<String> empty = new ArrayList<>();
        assertEquals(0, LineSheet.remove(empty, 0));
        LineSheet.put(empty, 0, "");
        assertEquals(List.of(), empty);
        assertEquals(0, LineSheet.add(empty, 4));
        assertEquals(List.of(""), empty);
    }

    @Test
    void swatchesForNamesHexAndArgb() {
        assertEquals("#00bffc", ColorSwatch.of("#00BFFC").toLowerCase(java.util.Locale.ROOT));
        assertEquals("#55ffff", ColorSwatch.of("aqua").toLowerCase(java.util.Locale.ROOT));
        assertEquals("#000000", ColorSwatch.of("#80000000"));
        assertNull(ColorSwatch.of("transparent"));
        assertNull(ColorSwatch.of("custom"));
    }

    @Test
    void sheetTitlesStopAtTheFirstSentence() {
        assertEquals("One line per row", LineSheet.title("One line per row. Colours <#00BFFC> work"));
        assertEquals("Message, one line per row", LineSheet.title("Message, one line per row"));
    }

    @Test
    void theFirstPageKeepsTheTextThatWasShownBefore() throws Exception {
        org.bukkit.configuration.file.YamlConfiguration config = new org.bukkit.configuration.file.YamlConfiguration();
        config.loadFromString("text: [ \"<gold>Welcome\", \"line two\" ]" + System.lineSeparator() + "pages: []");
        assertEquals(1, LineSheet.seed(config, "pages", "text"));
        assertEquals(List.of(List.of("<gold>Welcome", "line two")), config.getList("pages"));
        org.bukkit.configuration.file.YamlConfiguration empty = new org.bukkit.configuration.file.YamlConfiguration();
        assertEquals(0, LineSheet.seed(empty, "pages", "text"));
        assertEquals(0, LineSheet.seed(config, "pages", ""));
    }
}
