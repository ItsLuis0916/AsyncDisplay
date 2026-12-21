package dev.luis.asyncDisplay.dialog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InputRoomTest {

    @Test
    void aStoredValueLongerThanTheLimitStillFits() {
        assertEquals(32, Dialogs.room(32, "short"));
        assertEquals(40, Dialogs.room(32, "x".repeat(40)));
    }
}
