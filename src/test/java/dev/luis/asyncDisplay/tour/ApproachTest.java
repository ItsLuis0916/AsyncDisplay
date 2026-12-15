package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApproachTest {

    @Test
    void theClientOnlySeesItsOwnChunks() {
        assertFalse(Approach.far(100.0D, 10));
        assertTrue(Approach.far(150.0D, 10));
        assertTrue(Approach.far(20.0D, 1));
    }

    @Test
    void nearAndClearFliesFarOrBlockedCuts() {
        assertFalse(Approach.jump(30.0D, 80.0D, false));
        assertFalse(Approach.jump(80.0D, 80.0D, false));
        assertTrue(Approach.jump(80.1D, 80.0D, false));
        assertTrue(Approach.jump(5.0D, 80.0D, true));
        assertTrue(Approach.jump(Double.NaN, 80.0D, false));
    }
}
