package dev.luis.asyncDisplay.util;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConditionsTest {

    private static final Map<String, String> VALUES = Map.of("%vault_eco_balance%", "1,500.25",
            "%player_world%", "world_nether", "%rank%", "VIP");
    private static final UnaryOperator<String> RESOLVE = raw -> {
        String out = raw;
        for (Map.Entry<String, String> value : VALUES.entrySet()) out = out.replace(value.getKey(), value.getValue());
        return out;
    };
    private static final Predicate<String> PERMISSIONS = Set.of("asyncdisplay.vip")::contains;

    private static boolean check(String condition) {
        return Conditions.evaluate(condition, RESOLVE, PERMISSIONS);
    }

    @Test
    void permissionsAndNegation() {
        assertTrue(check("perm:asyncdisplay.vip"));
        assertFalse(check("perm:asyncdisplay.staff"));
        assertTrue(check("!perm:asyncdisplay.staff"));
        assertFalse(check("!perm:asyncdisplay.vip"));
    }

    @Test
    void placeholderComparisons() {
        assertTrue(check("%vault_eco_balance% >= 1000"));
        assertFalse(check("%vault_eco_balance% < 1000"));
        assertTrue(check("%vault_eco_balance% > 1500"));
        assertTrue(check("%rank% == vip"));
        assertTrue(check("%rank% != admin"));
        assertTrue(check("%player_world% contains nether"));
        assertFalse(check("%player_world% contains end"));
        assertFalse(check("%rank% > 3"));
        assertTrue(check("!%rank% == admin"));
    }

    @Test
    void linesWithoutAMatchAreLeftOut() {
        String text = "<gold>Hello\n[if: perm:asyncdisplay.vip] <aqua>VIP lounge\n[if: !perm:asyncdisplay.vip]<gray>Buy VIP";
        assertEquals("<gold>Hello\n<aqua>VIP lounge", Conditions.filter(text, ConditionsTest::check));
        assertEquals("plain", Conditions.filter("plain", raw -> false));
        assertTrue(Conditions.marked("[if: perm:x] a"));
        assertFalse(Placeholders.shares("[if: perm:x] %server_online%"));
        assertTrue(Placeholders.has("[if: perm:x] text"));
    }
}
