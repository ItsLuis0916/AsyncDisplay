package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookBreakTest {

    @Test
    void turningWithTheAutomaticTurnNeverBreaks() {
        LookBreak look = new LookBreak(4.0D);
        for (int i = 0; i < 50; i++) assertFalse(look.update(90.0D, 0.0D, 3.0D, 0.0D));
        assertFalse(look.broken());
    }

    @Test
    void turningAgainstItBreaksOnceThresholdIsReached() {
        LookBreak look = new LookBreak(4.0D);
        assertFalse(look.update(90.0D, 0.0D, -1.5D, 0.0D));
        assertFalse(look.update(90.0D, 0.0D, -1.5D, 0.0D));
        assertTrue(look.update(90.0D, 0.0D, -1.5D, 0.0D));
        assertTrue(look.update(90.0D, 0.0D, 5.0D, 0.0D));
    }

    @Test
    void negativeAutomaticTurnBreaksOnPositiveMouse() {
        LookBreak look = new LookBreak(4.0D);
        assertTrue(look.update(-60.0D, 0.0D, 4.5D, 0.0D));
    }

    @Test
    void movingWithItCancelsEarlierAgainstMovement() {
        LookBreak look = new LookBreak(4.0D);
        assertFalse(look.update(90.0D, 0.0D, -3.0D, 0.0D));
        assertFalse(look.update(90.0D, 0.0D, 3.0D, 0.0D));
        assertFalse(look.update(90.0D, 0.0D, -3.0D, 0.0D));
    }

    @Test
    void pitchAgainstTheAutomaticPitchBreaksToo() {
        LookBreak look = new LookBreak(4.0D);
        assertTrue(look.update(0.0D, 20.0D, 0.0D, -4.0D));
    }

    @Test
    void anAxisWithoutAutomaticTurnBreaksOnNoticeableMovement() {
        LookBreak look = new LookBreak(4.0D);
        assertFalse(look.update(90.0D, 0.0D, 0.0D, 2.0D));
        assertTrue(look.update(90.0D, 0.0D, 0.0D, -2.5D));
    }

    @Test
    void resetStartsOver() {
        LookBreak look = new LookBreak(4.0D);
        assertTrue(look.update(90.0D, 0.0D, -9.0D, 0.0D));
        look.reset();
        assertFalse(look.broken());
        assertFalse(look.update(90.0D, 0.0D, -1.0D, 0.0D));
    }
}
