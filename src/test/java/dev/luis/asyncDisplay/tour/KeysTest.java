package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeysTest {

    @Test
    void forwardIsTheFastKey() {
        Keys keys = new Keys(600);
        assertEquals(0, keys.update(true, false, 20));
        assertTrue(keys.fast());
        keys.update(false, false, 30);
        assertFalse(keys.fast());
    }

    @Test
    void shiftNeedsTheFullHoldAndFiresOnce() {
        Keys keys = new Keys(600);
        assertEquals(0, keys.update(false, true, 1000));
        assertEquals(0.5D, keys.exitProgress(1300), 1.0E-9D);
        assertEquals(0, keys.update(false, true, 1599));
        assertEquals(Keys.EXIT, keys.update(false, true, 1600));
        assertEquals(0, keys.update(false, true, 1900));
        assertEquals(1.0D, keys.exitProgress(5000));
    }

    @Test
    void releasingShiftResetsTheProgress() {
        Keys keys = new Keys(600);
        keys.update(false, true, 0);
        keys.update(false, false, 400);
        assertEquals(0.0D, keys.exitProgress(500));
        keys.update(false, true, 500);
        assertEquals(0, keys.update(false, true, 1000));
        assertEquals(Keys.EXIT, keys.update(false, true, 1100));
    }
}
