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
}
