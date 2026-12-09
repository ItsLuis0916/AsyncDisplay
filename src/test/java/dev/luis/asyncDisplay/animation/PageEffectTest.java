package dev.luis.asyncDisplay.animation;

import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageEffectTest {

    private static final String PAGE = "<gold>Title\n<fx:typewriter:60><white>typed row";

    private static String plain(String mini) {
        return PlainTextComponentSerializer.plainText().serialize(TextFormat.parse(mini));
    }

    @Test
    void pageRowsTypeAndSettle() {
        assertTrue(TextEffect.moves(PAGE, null));
        assertFalse(TextEffect.moves("<gold>Title", null));
        String early = plain(TextEffect.animate(PAGE, null, 130L, true));
        assertTrue(early.startsWith("Title\nty") && !early.contains("typed row"), early);
        assertEquals("Title\ntyped row", plain(TextEffect.animate(PAGE, null, 5_000L, true)));
        assertEquals("Title\ntyped row", plain(TextEffect.animate(PAGE, null, 0L, false)));
        assertEquals("<gold>Title", TextEffect.animate("<gold>Title", null, 0L, true));
    }

    @Test
    void placeholdersStayWholeWhileTyping() {
        String page = "<fx:typewriter:60>Hi %stats_kills_100% ok";
        for (long elapsed = 0L; elapsed < 1_200L; elapsed += 60L) {
            String shown = plain(TextEffect.animate(page, null, elapsed, true));
            int first = shown.indexOf('%');
            assertTrue(first < 0 || shown.indexOf('%', first + 1) > first, shown);
        }
        assertEquals("Hi %stats_kills_100% ok", plain(TextEffect.animate(page, null, 5_000L, true)));
        assertEquals(5, TextEffect.glyphs("ab%x_1% c").size());
    }

    @Test
    void counterSkipsPlaceholderDigits() {
        String shown = plain(TextEffect.animate("<fx:counter>%stats_100% kills 40", null, 100L, true));
        assertTrue(shown.startsWith("%stats_100% kills "), shown);
    }
}
