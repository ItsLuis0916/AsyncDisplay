package dev.luis.asyncDisplay.object;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class FreeSpotTest {

    private static Position at(double x, double y, double z) {
        return new Position("world", x, y, z, 0.0F, 0.0F);
    }

    @Test
    void anEmptySpotStaysWhereItIs() {
        Position wanted = at(0.0D, 64.0D, 0.0D);
        assertEquals(wanted, Placement.free(wanted, List.of(at(5.0D, 64.0D, 0.0D), at(0.0D, 70.0D, 0.0D),
                new Position("nether", 0.0D, 64.0D, 0.0D, 0.0F, 0.0F)), 0.8D, 1.5D, 1.2D, 8));
    }

    @Test
    void aTakenSpotMovesSidewaysUntilFree() {
        Position wanted = at(0.0D, 64.0D, 0.0D);
        Position first = Placement.free(wanted, List.of(wanted), 0.8D, 1.5D, 1.2D, 8);
        assertEquals(1.2D, first.x(), 1.0E-9D);
        assertEquals(0.0D, first.z(), 1.0E-9D);
        Position second = Placement.free(wanted, List.of(wanted, first), 0.8D, 1.5D, 1.2D, 8);
        assertEquals(-1.2D, second.x(), 1.0E-9D);
        Position third = Placement.free(wanted, List.of(wanted, first, second), 0.8D, 1.5D, 1.2D, 8);
        assertNotEquals(wanted, third);
        assertEquals(2.4D, third.x(), 1.0E-9D);
    }

    @Test
    void sidewaysFollowsTheFacing() {
        Position facingEast = new Position("world", 0.0D, 64.0D, 0.0D, -90.0F, 0.0F);
        Position moved = Placement.free(facingEast, List.of(facingEast), 0.8D, 1.5D, 1.2D, 8);
        assertEquals(0.0D, moved.x(), 1.0E-9D);
        assertEquals(1.2D, Math.abs(moved.z()), 1.0E-9D);
    }

    @Test
    void noFreeSpotKeepsTheWish() {
        Position wanted = at(0.0D, 64.0D, 0.0D);
        assertEquals(wanted, Placement.free(wanted, List.of(wanted), 50.0D, 1.5D, 1.2D, 3));
    }
}
