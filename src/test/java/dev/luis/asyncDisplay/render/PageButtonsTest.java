package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.interact.LookHint;
import dev.luis.asyncDisplay.life.PageBar;
import dev.luis.asyncDisplay.life.Pages;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageButtonsTest {

    private static final double PIXEL = 0.15D / 6.0D;
    private static final double LINE = 0.25D;
    private static final PageBar.Buttons BUTTONS = PageBar.style().buttons();

    private static PageButtons.Geometry at(double scale) {
        return PageButtons.Geometry.of(40.0D, 60.0D, 6.0D, scale, BUTTONS, PIXEL, LINE);
    }

    @Test
    void buttonsSitHalfARowBelowTheBarAroundTheSeparator() {
        PageButtons.Geometry one = at(1.0D);
        PageButtons.Geometry big = at(1.25D);
        assertEquals(BUTTONS.gap(), one.x() - 6.0D * PIXEL * one.size() / 2.0D, 1.0E-9);
        assertEquals(one.x() * 1.25D, big.x(), 1.0E-9);
        assertEquals(one.y() * 1.25D, big.y(), 1.0E-9);
        assertEquals(BUTTONS.size() * 1.25D, big.size(), 1.0E-9);
        double top = big.center(0) + big.halfHeight();
        assertEquals(-BUTTONS.below() * LINE * 1.25D, top, 1.0E-9);
        assertEquals(big.center(0) + 2 * LINE * 1.25D, big.center(2), 1.0E-9);
        assertEquals(0.0F, big.separator(0).x, 1.0E-6);
        assertEquals(big.center(0) - big.halfHeight(), big.separator(0).y, 1.0E-6);
    }

    @Test
    void geometryFollowsTheBoardsOwnButtons() throws Exception {
        YamlConfiguration file = new YamlConfiguration();
        file.loadFromString("page-bar: true\npage-bar-button:\n  size: 3.0\n  gap: 0.5\n  below: 1.0\n"
                + "pages:\n  - [ \"a\" ]\n  - [ \"b\" ]\n");
        PageBar.Buttons own = Pages.read(file).buttons();
        PageButtons.Geometry mine = PageButtons.Geometry.of(40.0D, 60.0D, 6.0D, 1.25D, own, PIXEL, LINE);
        PageButtons.Geometry global = at(1.25D);
        assertEquals(3.0D * 1.25D, mine.size(), 1.0E-9);
        assertEquals(0.5D * 1.25D, mine.x() - 6.0D * PIXEL * mine.size() / 2.0D, 1.0E-9);
        assertEquals(-1.0D * LINE * 1.25D, mine.center(0) + mine.halfHeight(), 1.0E-9);
        assertFalse(mine.equals(global));
        assertTrue(mine.outer() > global.outer());
    }

    @Test
    void translationCentersTheGlyphOnTheBarRowAndMirrors() {
        PageButtons.Geometry geometry = at(1.25D);
        Vector3f next = geometry.translation(1, 0, 1.0D);
        Vector3f previous = geometry.translation(-1, 0, 1.0D);
        assertEquals(geometry.x(), next.x, 1.0E-6);
        assertEquals(-geometry.x(), previous.x, 1.0E-6);
        assertEquals(geometry.center(0) - geometry.halfHeight(), next.y, 1.0E-6);
        Vector3f grown = geometry.translation(1, 0, BUTTONS.hoverScale());
        assertEquals(geometry.center(0), grown.y + geometry.halfHeight() * BUTTONS.hoverScale(), 1.0E-6);
    }

    @Test
    void hitPicksTheButtonUnderTheLookOnly() {
        PageButtons.Geometry geometry = at(1.25D);
        double y = geometry.center(0);
        assertEquals(1, geometry.hit(geometry.x(), y, 0, false, BUTTONS.padding()));
        assertEquals(-1, geometry.hit(-geometry.x(), y, 0, false, BUTTONS.padding()));
        assertEquals(0, geometry.hit(0.0D, y, 0, false, BUTTONS.padding()));
        assertEquals(0, geometry.hit(geometry.x(), y + 1.0D, 0, false, BUTTONS.padding()));
        assertEquals(1, geometry.hit(geometry.bedrockX(), LINE * 1.25D / 2.0D, 0, true, BUTTONS.padding()));
        assertEquals(0, geometry.hit(-geometry.x() * 0.1D, y, 0, false, 1.0D) == 1 ? 1 : 0);
        assertEquals(0, geometry.hit(geometry.x(), geometry.center(3), 0, false, BUTTONS.padding()));
        assertEquals(1, geometry.hit(geometry.x(), geometry.center(3), 3, false, BUTTONS.padding()));
        assertTrue(geometry.near(0.0D, y, 0, BUTTONS.padding()));
        assertTrue(geometry.near(-geometry.x(), y, 0, BUTTONS.padding()));
        assertTrue(geometry.near(0.0D, LINE * 1.25D / 2.0D, 0, BUTTONS.padding()));
        assertFalse(geometry.near(0.0D, LINE * 1.25D * 3.0D, 0, BUTTONS.padding()));
        assertFalse(geometry.near(geometry.outer() * 2.0D, y, 0, BUTTONS.padding()));
    }

    @Test
    void bedrockArrowsStayPutWhenTheTextIsScaled() {
        for (double scale : new double[]{0.5D, 1.0D, 4.0D}) {
            PageButtons.Geometry geometry = at(scale);
            assertEquals(at(1.0D).bedrockX(), geometry.bedrockX(), 1.0E-9);
            double up = LINE * scale / 2.0D;
            assertEquals(1, geometry.hit(27.0D * PIXEL, up, 0, true, BUTTONS.padding()));
            assertEquals(-1, geometry.hit(-27.0D * PIXEL, up, 0, true, BUTTONS.padding()));
        }
    }

    @Test
    void hintNamesTheNextAndPreviousPage() throws Exception {
        YamlConfiguration board = new YamlConfiguration();
        board.loadFromString("""
                page-bar: true
                pages:
                  - { text: [ "<gold>PvP" ], icon: "⚡", color: "#ff9f1a" }
                  - { text: [ "<red>Kills" ], icon: "🗡", color: "#fc0000", title: "Kills" }
                  - { text: [ "<gray>Deaths" ], icon: "☠", color: "#fc7100" }
                """);
        Pages pages = Pages.read(board);
        PageButtons.Hint next = PageButtons.hint("board", pages, 0, 1);
        PageButtons.Hint previous = PageButtons.hint("board", pages, 0, -1);
        assertEquals(1, next.page());
        assertEquals(2, previous.page());

        YamlConfiguration messages = new YamlConfiguration();
        messages.loadFromString(new String(PageButtonsTest.class.getResourceAsStream("/messages.yml").readAllBytes(),
                StandardCharsets.UTF_8));
        String hint = "<white>Use the <#FFF874>◀ ▶<white> arrows to switch pages";
        assertEquals(hint, messages.getString("look-hint." + LookHint.BAR_KIND));
        assertEquals(hint, LookHint.page(messages.getString(LookHint.pageKey(1, false)), next.color(), next.icon(),
                next.title(), next.page() + 1));
        assertEquals(hint, LookHint.page(messages.getString(LookHint.pageKey(-1, false)), previous.color(),
                previous.icon(), previous.title(), previous.page() + 1));
    }
}
