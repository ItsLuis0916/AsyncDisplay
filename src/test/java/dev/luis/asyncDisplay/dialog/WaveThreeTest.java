package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.object.Placement;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaveThreeTest {

    @Test
    void newObjectsStopInFrontOfWalls() {
        assertEquals(3.0D, Placement.clear(3.0D, null, 0.6D));
        assertEquals(3.0D, Placement.clear(3.0D, 3.0D, 0.6D));
        assertEquals(1.4D, Placement.clear(3.0D, 2.0D, 0.6D), 1.0E-9D);
        assertEquals(0.0D, Placement.clear(3.0D, 0.3D, 0.6D));
    }

    @Test
    void textFieldsOnlyShowForText() {
        Map<String, Object> background = Map.of("key", "style.background", "content", List.of("TEXT"));
        Map<String, Object> scale = Map.of("key", "style.scale");
        assertTrue(FieldFilter.shows(background, "TEXT"));
        assertFalse(FieldFilter.shows(background, "BLOCK"));
        assertFalse(FieldFilter.shows(background, "ITEM"));
        assertTrue(FieldFilter.shows(scale, "BLOCK"));
    }
}
