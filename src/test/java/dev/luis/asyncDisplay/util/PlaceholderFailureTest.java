package dev.luis.asyncDisplay.util;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertNull;

class PlaceholderFailureTest {

    @Test
    void aThrowingExpansionDoesNotReachTheRenderer() throws ReflectiveOperationException {
        Field available = Placeholders.class.getDeclaredField("available");
        available.setAccessible(true);
        available.set(null, true);
        try {
            assertNull(Placeholders.offline(null, "%broken_value%"));
        } finally {
            available.set(null, false);
        }
    }
}
