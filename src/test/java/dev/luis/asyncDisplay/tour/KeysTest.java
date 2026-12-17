package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeysTest {

    @Test
    void forwardIsTheFastKey() {
        Keys keys = new Keys();
        assertEquals(0, keys.update(true, false, 20));
        assertTrue(keys.fast());
        keys.update(false, false, 30);
        assertFalse(keys.fast());
    }

    @Test
    void spaceExitsOnceOnPress() {
        Keys keys = new Keys();
        assertEquals(Keys.EXIT, keys.update(false, true, 1000));
        assertEquals(0, keys.update(false, true, 1100));
        assertEquals(0, keys.update(false, false, 1200));
        assertEquals(Keys.EXIT, keys.update(false, true, 1300));
    }
}
