package dev.luis.asyncDisplay.util;

import dev.luis.asyncDisplay.profile.ProfileText;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AmpersandCodeTest {

    private static final UnaryOperator<String> PREFIX = token -> switch (token) {
        case "%rank_prefix%" -> "&8[&c&lADMIN&8]";
        case "%rank_hex%" -> "&#FF0000hex &x&0&0&f&f&0&0x";
        case "%clan_the name%" -> "%rank_prefix%";
        default -> token;
    };

    private static String plain(String raw) {
        return PlainTextComponentSerializer.plainText().serialize(TextFormat.parse(raw));
    }

    private static String shown(String row) {
        return plain(Placeholders.inMiniMessage(row, PREFIX));
    }

    @Test
    void placeholderColorsAreNotShownRawInMiniMessage() {
        assertEquals("A [ADMIN] B", shown("<gradient:#ff0000:#0000ff>A %rank_prefix% B</gradient>"));
        assertEquals("hex x", shown("<gray>%rank_hex%"));
        assertEquals("A [ADMIN]", plain(ProfileText.line("<gray>A %rank_prefix%", "Luis", PREFIX, "-")));
    }

    @Test
    void typedAmpersandsStayText() {
        assertEquals("Q&A, R&D [ADMIN]", shown("<gray>Q&A, R&D %rank_prefix%"));
    }

    @Test
    void valuesAreResolvedOnceAndPercentSignsStay() {
        assertEquals("%rank_prefix%", shown("<gray>%clan_the name%"));
        assertEquals("100% of [ADMIN]", shown("<gray>100% of %rank_prefix%"));
        assertEquals("%unknown_one%", shown("<gray>%unknown_one%"));
    }

    @Test
    void severalValuesLandInTheirOwnPlace() {
        assertEquals("[ADMIN] and [ADMIN]!", shown("<gray>%rank_prefix% and %rank_prefix%!"));
        assertEquals("nothing here", shown("<gray>nothing here"));
    }

    @Test
    void legacyRowsKeepTheirCodes() {
        assertEquals("&cRED", TextFormat.placed("&7Rank", "&cRED"));
    }
}
