package dev.luis.asyncDisplay.command;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CommandValueTest {

    @Test
    void lineKeysKeepTheTypedText() {
        assertEquals(List.of("007"), DisplayCommand.stored("007", true));
        assertEquals(List.of("1.50"), DisplayCommand.stored("1.50", true));
        assertEquals(List.of("a", "b"), DisplayCommand.stored("[a, b]", true));
        assertEquals(7, DisplayCommand.stored("7", false));
        assertNull(DisplayCommand.stored(null, true));
    }

    @Test
    void waypointsBelowOneRemoveNothing() {
        assertNull(DisplayCommand.waypoint(0.0D));
        assertNull(DisplayCommand.waypoint(-3.0D));
        assertEquals(-1, DisplayCommand.waypoint(null));
        assertEquals(1, DisplayCommand.waypoint(2.0D));
    }
}
