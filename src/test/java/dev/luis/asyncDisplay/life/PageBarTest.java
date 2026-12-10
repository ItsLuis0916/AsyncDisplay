package dev.luis.asyncDisplay.life;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageBarTest {

    private static final String SIX = """
            pages:
              - text: [ "<white>PvP", "{page-bar}" ]
                icon: "⚡"
                color: "#ff9f1a"
              - text: [ "<white>Kills", "{page-bar}" ]
                icon: "🗡"
                color: "#fc0000"
              - text: [ "<white>Deaths", "{page-bar}" ]
                icon: "☠"
                color: "#fc7100"
              - text: [ "<white>Totems", "{page-bar}" ]
                icon: "❤️"
                color: "#F5C542"
              - text: [ "<white>Netherite", "{page-bar}" ]
                icon: "◆"
                color: "#7CFC00"
              - text: [ "<white>Playtime", "{page-bar}" ]
                icon: "⌚"
                color: "#FFE23B"
            """;

    private static YamlConfiguration load(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return config;
    }

    @Test
    void windowWrapsAroundTheRing() {
        assertArrayEquals(new int[]{4, 5, 0, 1, 2}, PageBar.window(0, 6, 5));
        assertArrayEquals(new int[]{3, 4, 5, 0, 1}, PageBar.window(5, 6, 5));
        assertArrayEquals(new int[]{0, 1, 2, 3, 4}, PageBar.window(2, 6, 5));
    }

    @Test
    void fewPagesShowOnlyThePagesThatExist() {
        assertArrayEquals(new int[]{0}, PageBar.window(0, 1, 5));
        assertArrayEquals(new int[]{2, 0, 1}, PageBar.window(0, 3, 5));
        assertArrayEquals(new int[]{0, 1}, PageBar.window(0, 2, 5));
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5}, PageBar.window(2, 6, 9));
        assertEquals(3, PageBar.window(1, 9, 3).length);
    }

    @Test
    void currentSymbolSitsInTheMiddleInItsColorOthersGray() {
        List<String> icons = List.of("a", "b", "c", "d", "e", "f");
        List<String> colors = List.of("#111111", "#222222", "#333333", "#444444", "#555555", "#666666");
        String bar = PageBar.render(0, icons, colors, 5, false);
        assertEquals("<#808080>e</#808080> <#808080>f</#808080> <#111111>a</#111111> "
                + "<#808080>b</#808080> <#808080>c</#808080>", bar);
        assertFalse(bar.contains("◀") || bar.contains("▶"));
        assertTrue(PageBar.render(3, icons, colors, 5, false).contains("<#444444>d</#444444>"));
    }

    @Test
    void bedrockShowsNumbersAndPlainArrows() {
        List<String> icons = List.of("⚡", "🗡", "☠");
        List<String> colors = List.of("#111111", "#222222", "#333333");
        String bar = PageBar.render(0, icons, colors, 5, true);
        assertEquals("<#C8C8C8>\\<</#C8C8C8>  <#808080>3</#808080> <#111111>1</#111111> <#808080>2</#808080>  "
                + "<#C8C8C8>></#C8C8C8>", bar);
    }

    @Test
    void symbolKeepsOneSymbolWithItsVariationSelector() {
        assertEquals("❤️", PageBar.symbol("❤️ extra", "x"));
        assertEquals("🗡", PageBar.symbol("🗡abc", "x"));
        assertEquals("x", PageBar.symbol("  ", "x"));
        assertEquals("#FFE23B", PageBar.color("#ffe23b", "#FFFFFF"));
        assertEquals("#FF5555", PageBar.color("red", "#FFFFFF"));
        assertEquals("#FFFFFF", PageBar.color("nonsense", "#FFFFFF"));
    }

    @Test
    void pagesCarryTheBarPerPage() throws Exception {
        Pages pages = Pages.read(load(SIX));
        assertEquals(6, pages.size());
        assertTrue(pages.click());
        assertEquals(1, pages.barRow());
        assertTrue(pages.page(0).get(1).contains("<#FF9F1A>⚡</#FF9F1A>"));
        assertTrue(pages.page(1).get(1).contains("<#FC0000>🗡</#FC0000>"));
        assertFalse(pages.page(0).get(1).contains(PageBar.TOKEN));
        assertTrue(pages.page(0, true).get(1).contains("<#FF9F1A>1</#FF9F1A>"));
    }

    @Test
    void barKeyAppendsTheRowAndFalseRemovesIt() throws Exception {
        Pages added = Pages.read(load("page-bar: true\npages:\n  - [ \"a\" ]\n  - [ \"b\" ]\n"));
        assertEquals(2, added.page(0).size());
        assertEquals(1, added.barRow());
        Pages off = Pages.read(load("page-bar: false\npages:\n  - [ \"a\", \"{page-bar}\" ]\n  - [ \"b\" ]\n"));
        assertEquals(List.of("a"), off.page(0));
        assertEquals(-1, off.barRow());
        Pages plain = Pages.read(load("page-click: false\npages:\n  - [ \"a\" ]\n  - [ \"b\" ]\n"));
        assertFalse(plain.click());
        assertNotNull(plain.page(0));
        assertNull(Pages.read(load("text: [ \"a\" ]\n")));
    }

    @Test
    void buttonsWithoutOwnBlockTakeTheConfig() throws Exception {
        PageBar.configure(load("life:\n  page-bar:\n    button:\n      size: 3.0\n      hover-color: \"#123456\"\n"));
        try {
            Pages pages = Pages.read(load("page-bar: true\npages:\n  - [ \"a\" ]\n  - [ \"b\" ]\n"));
            assertEquals(PageBar.style().buttons(), pages.buttons());
            assertEquals(3.0D, pages.buttons().size());
            assertEquals("#123456", pages.buttons().hover());
        } finally {
            PageBar.configure(null);
        }
    }

    @Test
    void ownBlockOverridesOnlyItsKeys() throws Exception {
        PageBar.configure(load("life:\n  page-bar:\n    button:\n      size: 3.0\n      color: \"#111111\"\n"));
        try {
            Pages pages = Pages.read(load("""
                    page-bar: true
                    page-bar-button:
                      hover-color: "#00ff00"
                      separator-color: default
                      cooldown-millis: 200
                      gap: 9
                    pages:
                      - [ "a" ]
                      - [ "b", "{page-bar}" ]
                    """));
            PageBar.Buttons own = pages.buttons();
            PageBar.Buttons global = PageBar.style().buttons();
            assertEquals("#00FF00", own.hover());
            assertEquals(200L, own.cooldownMillis());
            assertEquals(4.0D, own.gap());
            assertEquals(3.0D, own.size());
            assertEquals("#111111", own.color());
            assertEquals(global.separatorColor(), own.separatorColor());
            assertEquals(global.separator(), own.separator());
            assertTrue(pages.page(1, true).getLast().contains("<#111111>\\<</#111111>"));
        } finally {
            PageBar.configure(null);
        }
    }

    @Test
    void symbolCountIsConfigurable() throws Exception {
        Pages three = Pages.read(load(SIX.replace("pages:", "page-bar-symbols: 3\npages:")));
        String bar = three.page(0).get(1);
        assertEquals(3, bar.split("</#808080>|</#FF9F1A>", -1).length - 1);
    }

    @Test
    void leaderboardKeepsAllRowsAndEndsWithTheBar() throws Exception {
        StringBuilder yaml = new StringBuilder("page-bar: true\npages:\n");
        for (String icon : List.of("⚡", "🗡")) {
            yaml.append("  - text:\n      - '&#ff9f1a").append(icon).append(" &lTOP&r'\n      - '&7sub'\n      - '&f'\n");
            for (int place = 1; place <= 10; place++) {
                yaml.append("      - '&#ff9f1a").append(place).append(" &fName").append(place).append(" &8∙ &#ff9f1a")
                        .append(place * 10).append("'\n");
            }
            yaml.append("    icon: ").append(icon).append("\n");
        }
        Pages pages = Pages.read(load(yaml.toString()));
        for (int page = 0; page < 2; page++) {
            List<String> rows = pages.page(page);
            assertEquals(14, rows.size());
            assertEquals(13, pages.barRow());
            assertEquals(0, pages.below(page));
            assertTrue(rows.get(12).contains("Name10"), rows.get(12));
            assertEquals(pages.bar(page), rows.get(13));
            assertEquals(14, pages.page(page, true).size());
            assertTrue(pages.page(page, true).get(13).contains("\\<"));
        }
    }

    @Test
    void barInTheMiddleCountsTheRowsBelowIt() throws Exception {
        Pages pages = Pages.read(load("pages:\n  - [ \"a\", \"{page-bar}\", \"b\", \"c\" ]\n  - [ \"{page-bar}\", \"d\" ]\n"));
        assertEquals(2, pages.below(0));
        assertEquals(1, pages.below(1));
        assertEquals(-1, Pages.read(load("pages:\n  - [ \"a\" ]\n")).below(0));
    }

    @Test
    void titleFallsBackToTheFirstRowWithoutFormattingOrIcon() throws Exception {
        Pages pages = Pages.read(load("""
                page-bar: true
                pages:
                  - text: [ '&#fc0000🗡 &lTOP KILLS&r &#fc0000🗡', 'x' ]
                    icon: 🗡
                  - text: [ '<gold>Deaths' ]
                    title: '<red>Most deaths'
                """));
        assertEquals("TOP KILLS", pages.title(0));
        assertEquals("<red>Most deaths", pages.title(1));
        assertEquals("🗡", pages.icon(0));
    }

    @Test
    void legacyLinesBecomeMiniMessageNextToTheBar() throws Exception {
        Pages pages = Pages.read(load("""
                page-bar: true
                pages:
                  - text: ['&#fc0000&lTOP KILLS', '&7most']
                    icon: 'x'
                  - text: ['&fTwo']
                """));
        String title = pages.page(0).get(0);
        assertFalse(title.contains("&"));
        assertTrue(title.toLowerCase().contains("#fc0000"), title);
        assertFalse(pages.page(0).get(1).contains("&"));
    }

    @Test
    void pageEffectValuesPickThePageAndTheSide() {
        assertEquals(1, Pages.target("next", 0, 3));
        assertEquals(0, Pages.target("", 2, 3));
        assertEquals(2, Pages.target("previous", 0, 3));
        assertEquals(0, Pages.target("FIRST", 2, 3));
        assertEquals(1, Pages.target("2", 0, 3));
        assertEquals(-1, Pages.target("4", 0, 3));
        assertEquals(-1, Pages.target("soon", 0, 3));
        assertEquals(1, Pages.side("2", 0, 1));
        assertEquals(-1, Pages.side("1", 1, 0));
        assertEquals(-1, Pages.side("previous", 0, 2));
        assertEquals(1, Pages.side("next", 2, 0));
    }
}
