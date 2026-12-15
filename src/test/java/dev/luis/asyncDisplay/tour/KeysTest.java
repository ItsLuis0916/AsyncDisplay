package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeysTest {

    @Test
    void firesOnTheRisingEdgeOnly() {
        Keys keys = new Keys(250, 600);
        assertEquals(Keys.NEXT, keys.update(false, false, true, false, false, 1000));
        assertEquals(0, keys.update(false, false, true, false, false, 1050));
        assertEquals(0, keys.update(false, false, false, false, false, 1100));
        assertEquals(Keys.NEXT, keys.update(false, false, true, false, false, 1400));
    }

    @Test
    void debouncesQuickTaps() {
        Keys keys = new Keys(250, 600);
        assertEquals(Keys.NEXT, keys.update(false, false, true, false, false, 1000));
        keys.update(false, false, false, false, false, 1050);
        assertEquals(0, keys.update(false, false, true, false, false, 1100));
        keys.update(false, false, false, false, false, 1150);
        assertEquals(Keys.NEXT, keys.update(false, false, true, false, false, 1300));
    }

    @Test
    void mapsEachKey() {
        Keys keys = new Keys(0, 600);
        assertEquals(Keys.PREVIOUS, keys.update(false, true, false, false, false, 0));
        assertEquals(Keys.PAUSE, keys.update(false, false, false, true, false, 10));
        assertEquals(0, keys.update(true, false, false, false, false, 20));
        assertTrue(keys.fast());
        keys.update(false, false, false, false, false, 30);
        assertFalse(keys.fast());
    }

    @Test
    void shiftNeedsTheFullHoldAndFiresOnce() {
        Keys keys = new Keys(0, 600);
        assertEquals(0, keys.update(false, false, false, false, true, 1000));
        assertEquals(0.5D, keys.exitProgress(1300), 1.0E-9D);
        assertEquals(0, keys.update(false, false, false, false, true, 1599));
        assertEquals(Keys.EXIT, keys.update(false, false, false, false, true, 1600));
        assertEquals(0, keys.update(false, false, false, false, true, 1900));
        assertEquals(1.0D, keys.exitProgress(5000));
    }

    @Test
    void releasingShiftResetsTheProgress() {
        Keys keys = new Keys(0, 600);
        keys.update(false, false, false, false, true, 0);
        keys.update(false, false, false, false, false, 400);
        assertEquals(0.0D, keys.exitProgress(500));
        keys.update(false, false, false, false, true, 500);
        assertEquals(0, keys.update(false, false, false, false, true, 1000));
        assertEquals(Keys.EXIT, keys.update(false, false, false, false, true, 1100));
    }
}
