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
    void aMistypedFancyFlagNeverImports() {
        assertEquals(false, DisplayCommand.dryRun(new String[]{"import", "fancy"}));
        assertEquals(true, DisplayCommand.dryRun(new String[]{"import", "fancy", "--DRY"}));
        assertNull(DisplayCommand.dryRun(new String[]{"import", "fancy", "--bogus"}));
        assertNull(DisplayCommand.dryRun(new String[]{"import", "fancy", "dry"}));
        assertNull(DisplayCommand.dryRun(new String[]{"import", "fancy", "--dry", "x"}));
    }

    @Test
    void numbersOutsideTheMeasuringRangeAreNotCalledNonNumbers() {
        assertEquals("object.bad-number", DisplayCommand.secondsProblem(null, 600));
        assertEquals("perf-range", DisplayCommand.secondsProblem(-1.0D, 600));
        assertEquals("perf-range", DisplayCommand.secondsProblem(601.0D, 600));
        assertNull(DisplayCommand.secondsProblem(1.0D, 600));
    }

    @Test
    void waypointsBelowOneRemoveNothing() {
        assertNull(DisplayCommand.waypoint(0.0D));
        assertNull(DisplayCommand.waypoint(-3.0D));
        assertEquals(-1, DisplayCommand.waypoint(null));
        assertEquals(1, DisplayCommand.waypoint(2.0D));
    }
}
