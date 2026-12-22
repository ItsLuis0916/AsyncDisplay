package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.profile.ProfileFlow;
import dev.luis.asyncDisplay.profile.ProfileLayout;
import dev.luis.asyncDisplay.profile.ProfileSettings;
import dev.luis.asyncDisplay.profile.ProfileText;
import dev.luis.asyncDisplay.profile.RowGeometry;
import dev.luis.asyncDisplay.profile.RowTargets;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileTest {

    private static final long LEG = 400L;
    private static final long TIMEOUT = 30_000L;

    @Test
    void emptyTagDoesNotTurnAmpersandCodesIntoText() {
        assertEquals("§#8BF808$ §8- <dark_gray>-",
                ProfileText.line("&#8BF808$ &8- %missing%", "A", token -> null, "<dark_gray>-"));
        assertEquals("&7value", ProfileText.line("&7%a%", "A", token -> "value", "<dark_gray>-"));
    }

    @Test
    void rowTargetsUseOneBasedLinesAndIgnoreBlanks() {
        RowTargets rows = RowTargets.read(Map.of(4, "%top_1%", "5", " %top_2% ", 0, "x", 7, "", -1, "y", "text", "z"));
        assertEquals("%top_1%", rows.at(3));
        assertEquals("%top_2%", rows.at(4));
        assertNull(rows.at(6));
        assertEquals(2, rows.rows().size());
        assertTrue(RowTargets.read(null).isEmpty());
        assertTrue(RowTargets.read("nope").isEmpty());
    }

    @Test
    void pagesCarryTheirOwnRowTargets() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("pages", List.of(
                Map.of("text", List.of("a", "b", "c"), "profile", Map.of(2, "%one%", 3, "%two%")),
                Map.of("text", List.of("d")),
                "plain line"));
        Pages pages = Pages.read(config);
        assertTrue(pages.hasTargets());
        assertEquals("%one%", pages.targets(0).at(1));
        assertEquals("%two%", pages.targets(0).at(2));
        assertTrue(pages.targets(1).isEmpty());
        assertTrue(pages.targets(2).isEmpty());
        assertEquals("%one%", pages.targets(3).at(1));
        assertFalse(pages.plain());
    }

    @Test
    void aPlainTextHologramBecomesOnePageWhenRowsAreClickable() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("text", List.of("title", "1. %name_1%"));
        assertNull(Pages.single(config));
        config.set("profile.2", "%name_1%");
        Pages pages = Pages.single(config);
        assertEquals(1, pages.size());
        assertEquals(List.of("title", "1. %name_1%"), pages.page(0));
        assertEquals("%name_1%", pages.targets(0).at(1));
        assertTrue(pages.plain());
        assertTrue(pages.click());
        assertEquals(-1, pages.barRow());
    }

    @Test
    void rowGeometryFindsTheLineUnderTheCrosshair() {
        double line = 0.25D;
        double center = 0.125D;
        double scale = 1.25D;
        int rows = 16;
        for (int row = 0; row < rows; row++) {
            double up = RowGeometry.centerY(row, rows, line, center, scale);
            assertEquals(row, RowGeometry.row(0.0D, up, rows, line, center, scale, 3.0D));
        }
        assertEquals(-1, RowGeometry.row(0.0D, -1.0D, rows, line, center, scale, 3.0D));
        assertEquals(-1, RowGeometry.row(0.0D, 99.0D, rows, line, center, scale, 3.0D));
        assertEquals(-1, RowGeometry.row(4.0D * scale, RowGeometry.centerY(5, rows, line, center, scale), rows, line,
                center, scale, 3.0D));
        assertEquals(-1, RowGeometry.row(0.0D, 0.0D, 0, line, center, scale, 3.0D));
    }

    @Test
    void profileLinesFillPlaceholdersForTheProfilePlayer() {
        List<String> out = ProfileText.lines(List.of("{name}", "Money %money% | Kills %kills% | %gone% | %blank%"),
                "Notch", token -> switch (token) {
                    case "%money%" -> "1.2M";
                    case "%kills%" -> "7";
                    case "%gone%" -> "%gone%";
                    case "%blank%" -> " ";
                    default -> null;
                }, "-");
        assertEquals("Notch", out.get(0));
        assertEquals("Money 1.2M | Kills 7 | - | -", out.get(1));
        assertEquals("-", ProfileText.line("%boom%", "x", token -> {
            throw new IllegalStateException();
        }, "-"));
        assertEquals("-", ProfileText.line("%x%", "x", token -> "null", "-"));
    }

    @Test
    void onlyRealNamesOpenAProfile() {
        List<String> unusable = List.of("-", "none");
        assertTrue(ProfileText.usable("Notch", unusable));
        assertTrue(ProfileText.usable(" aw_Tester_1 ", unusable));
        assertFalse(ProfileText.usable("", unusable));
        assertFalse(ProfileText.usable(null, unusable));
        assertFalse(ProfileText.usable("-", unusable));
        assertFalse(ProfileText.usable("None", unusable));
        assertFalse(ProfileText.usable("%top_1%", unusable));
        assertFalse(ProfileText.usable("seventeen_letters_x", unusable));
    }

    @Test
    void profileOpensAndGoesBackThroughEveryLeg() {
        ProfileFlow flow = new ProfileFlow("board", "Notch", 3, 0L, LEG);
        assertEquals(ProfileFlow.Phase.LIST_OUT, flow.advance(LEG - 1, false, true, true, TIMEOUT));
        assertEquals(ProfileFlow.Phase.PROFILE_IN, flow.advance(LEG, true, true, true, TIMEOUT));
        assertEquals(ProfileFlow.Phase.PROFILE_IN, flow.advance(2 * LEG - 1, true, true, true, TIMEOUT));
        assertEquals(ProfileFlow.Phase.OPEN, flow.advance(2 * LEG, true, true, true, TIMEOUT));
        assertEquals(3, flow.page());
        assertTrue(flow.back(2 * LEG + 10));
        assertEquals(ProfileFlow.Phase.PROFILE_OUT, flow.phase());
        assertFalse(flow.back(2 * LEG + 20));
        assertEquals(ProfileFlow.Phase.PROFILE_OUT, flow.advance(3 * LEG + 9, true, true, true, TIMEOUT));
        assertEquals(ProfileFlow.Phase.DONE, flow.advance(3 * LEG + 10, true, true, true, TIMEOUT));
    }

    @Test
    void theListStaysHiddenFromTheEndOfItsFlipUntilItComesBack() {
        ProfileFlow flow = new ProfileFlow("board", "Notch", 0, 0L, LEG);
        assertFalse(flow.hidesList());
        flow.advance(LEG, true, true, true, TIMEOUT);
        assertTrue(flow.hidesList());
        flow.advance(2 * LEG, true, false, true, TIMEOUT);
        assertTrue(flow.hidesList());
        flow.back(2 * LEG + 1);
        assertTrue(flow.hidesList());
        flow.advance(3 * LEG + 1, true, true, true, TIMEOUT);
        assertFalse(flow.hidesList());
    }

    @Test
    void profileWaitsForItsLinesButNotForever() {
        ProfileFlow waiting = new ProfileFlow("board", "Notch", 0, 0L, LEG);
        assertEquals(ProfileFlow.Phase.LIST_OUT, waiting.advance(2000L, false, true, true, TIMEOUT));
        assertEquals(ProfileFlow.Phase.PROFILE_IN, waiting.advance(2600L, false, true, true, TIMEOUT));
    }

    @Test
    void backDuringTheOpeningFlipIsRememberedUntilItIsOpen() {
        ProfileFlow flow = new ProfileFlow("board", "Notch", 0, 0L, LEG);
        flow.advance(LEG, true, true, true, TIMEOUT);
        assertTrue(flow.back(LEG + 5));
        assertEquals(ProfileFlow.Phase.PROFILE_IN, flow.phase());
        assertEquals(ProfileFlow.Phase.PROFILE_OUT, flow.advance(2 * LEG, true, true, true, TIMEOUT));
    }

    @Test
    void profileClosesWithoutALookOrWhenTheViewerWalksAway() {
        ProfileFlow idle = open();
        assertEquals(ProfileFlow.Phase.OPEN, idle.advance(2 * LEG + TIMEOUT - 1, true, false, true, TIMEOUT));
        assertEquals(ProfileFlow.Phase.PROFILE_OUT, idle.advance(2 * LEG + TIMEOUT, true, false, true, TIMEOUT));

        ProfileFlow watched = open();
        long now = 2 * LEG;
        for (int i = 0; i < 5; i++) {
            now += TIMEOUT - 1;
            assertEquals(ProfileFlow.Phase.OPEN, watched.advance(now, true, true, true, TIMEOUT));
        }

        ProfileFlow gone = open();
        assertEquals(ProfileFlow.Phase.PROFILE_OUT, gone.advance(2 * LEG + 1, true, true, false, TIMEOUT));

        ProfileFlow forever = open();
        assertEquals(ProfileFlow.Phase.OPEN, forever.advance(2 * LEG + 10 * TIMEOUT, true, false, true, 0L));
    }

    private static ProfileFlow open() {
        ProfileFlow flow = new ProfileFlow("board", "Notch", 0, 0L, LEG);
        flow.advance(LEG, true, true, true, TIMEOUT);
        flow.advance(2 * LEG, true, true, true, TIMEOUT);
        assertEquals(ProfileFlow.Phase.OPEN, flow.phase());
        return flow;
    }

    @Test
    void skinSourcesKnowMineSkinAndUrlPrefixes() {
        assertEquals(new SkinSource(SkinSource.Type.MINESKIN, "0f3c2d7a-1b2c-4d5e-8f90-123456789abc"),
                SkinSource.parse("mineskin:0F3C2D7A-1B2C-4D5E-8F90-123456789ABC"));
        assertEquals(SkinSource.Type.MINESKIN, SkinSource.parse("MineSkin: abcdef123456").type());
        assertNull(SkinSource.parse("mineskin:"));
        assertNull(SkinSource.parse("mineskin:short"));
        assertNull(SkinSource.parse("mineskin:has space in it"));
        assertEquals(new SkinSource(SkinSource.Type.URL, "https://example.org/elf.png"),
                SkinSource.parse("url:https://example.org/elf.png"));
        assertEquals(SkinSource.Type.URL, SkinSource.parse("URL: http://example.org/a.png").type());
        assertNull(SkinSource.parse("url:ftp://example.org/a.png"));
        assertNull(SkinSource.parse("url:"));
        SkinSource stored = SkinSource.parse("mineskin:abcdef123456");
        assertTrue(stored.loadable());
        assertTrue(stored.needsKey());
        assertEquals("mineskin:abcdef123456", stored.key());
        assertEquals("url:https://example.org/a.png", SkinSource.parse("url:https://example.org/a.png").key());
        assertFalse(SkinSource.parse("Notch").needsKey());
        assertTrue(SkinSource.parse("Notch").loadable());
        assertFalse(SkinSource.parse("viewer").loadable());
    }

    @Test
    void profileSettingsFallBackToDefaults() {
        ProfileSettings settings = ProfileSettings.read(new YamlConfiguration());
        assertTrue(settings.enabled());
        assertEquals(List.of("<white>{name}"), settings.lines());
        assertEquals(ProfileLayout.Mode.SIDE, settings.layout());
        assertEquals(1.3D, settings.npcScale());
        assertEquals(1.3D, settings.textScale());
        assertEquals("#FFF874", settings.hoverColor());
        YamlConfiguration custom = new YamlConfiguration();
        custom.set("profile.timeout-seconds", 5);
        custom.set("profile.lines", List.of("a", "b"));
        ProfileSettings read = ProfileSettings.read(custom);
        assertEquals(5000L, read.timeoutMillis());
        assertEquals(List.of("a", "b"), read.lines());
    }

    private static ProfileLayout layout(ProfileLayout.Mode mode, double listTop) {
        return ProfileLayout.of(mode, 10, 120.0D, 30.0D, 0.025D, 0.25D, 1.25D, 1.3D, 1.0D, 0.35D, 0.15D, 0.15D,
                -1.4D, listTop);
    }

    @Test
    void sideLayoutCentresNpcAndCardAsOneGroup() {
        ProfileLayout side = layout(ProfileLayout.Mode.SIDE, 5.0D);
        assertEquals(1.625D, side.cardScale(), 1.0E-9D);
        assertEquals(120.0D * 0.025D * 1.625D, side.cardWidth(), 1.0E-9D);
        double left = side.npcAcross() - 0.5D;
        double right = side.cardAcross() + side.cardWidth() / 2.0D;
        assertEquals(-left, right, 1.0E-9D);
        assertEquals(0.35D, side.cardAcross() - side.cardWidth() / 2.0D - (side.npcAcross() + 0.5D), 1.0E-9D);
        assertEquals(-1.25D, side.cardBottom(), 1.0E-9D);
        assertEquals(side.cardAcross() - side.cardWidth() / 2.0D, side.backLeft(), 1.0E-9D);
        assertTrue(side.cardBottom() + side.cardHeight() <= 5.0D);
    }

    @Test
    void stackedLayoutPutsTheCardAboveTheNpc() {
        ProfileLayout stacked = layout(ProfileLayout.Mode.STACKED, 6.0D);
        assertEquals(0.0D, stacked.npcAcross(), 1.0E-9D);
        assertEquals(0.0D, stacked.cardAcross(), 1.0E-9D);
        assertEquals(-1.4D + 1.8D + 0.15D, stacked.cardBottom(), 1.0E-9D);
        assertEquals(-stacked.backWidth() / 2.0D, stacked.backLeft(), 1.0E-9D);
    }

    @Test
    void theCardShrinksToStayUnderTheListTopButNeverBelowTheBoardSize() {
        ProfileLayout tight = layout(ProfileLayout.Mode.SIDE, 2.5D);
        assertEquals(1.5D, tight.cardScale(), 1.0E-9D);
        assertEquals(2.5D, tight.cardBottom() + tight.cardHeight(), 1.0E-9D);
        assertEquals(1.25D, layout(ProfileLayout.Mode.SIDE, 0.0D).cardScale(), 1.0E-9D);
    }

    @Test
    void theMorphIsOneShortMoveAndBackIsItsMirror() {
        dev.luis.asyncDisplay.profile.Morph morph = dev.luis.asyncDisplay.profile.Morph.read(null);
        int total = morph.total(9, 7);
        assertEquals(17, total);
        assertEquals(0, morph.title().delay());
        assertTrue(morph.unfold(0).delay() < morph.collapse(9).end());
        assertTrue(morph.npc().delay() < morph.unfold(6).end());
        dev.luis.asyncDisplay.profile.Morph.Cue last = morph.unfold(6);
        assertEquals(0, last.reversed(total).delay());
        assertEquals(total - last.delay(), last.reversed(total).end());
        assertEquals(total - morph.title().end(), morph.title().reversed(total).delay());
    }

    @Test
    void theProfileNpcPicksFromAWeightedEmoteList() {
        dev.luis.asyncDisplay.npc.IdlePool pool = dev.luis.asyncDisplay.npc.IdlePool.of(List.of("wave:3", "nod", "nope"));
        assertEquals("WAVE", pool.pick(0.5D).name());
        assertEquals("NOD", pool.pick(0.9D).name());
        assertNull(dev.luis.asyncDisplay.npc.IdlePool.of(List.of()));
    }

    @Test
    void onlyTheBackLineIsTheBackButton() {
        ProfileLayout side = layout(ProfileLayout.Mode.SIDE, 5.0D);
        double start = side.backLeft() - side.cardAcross();
        assertTrue(side.onBack(start + side.backWidth() / 2.0D, side.lineHeight() / 2.0D, 0.08D));
        assertFalse(side.onBack(start + side.backWidth() + 0.5D, side.lineHeight() / 2.0D, 0.08D));
        assertFalse(side.onBack(start + side.backWidth() / 2.0D, side.lineHeight() * 2.0D, 0.08D));
        assertFalse(side.onBack(start - 0.5D, side.lineHeight() / 2.0D, 0.08D));
    }
}
