package dev.luis.asyncDisplay.interact;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlashTest {

    @Test
    void leadingSlashesAreDropped() {
        assertEquals("shop", Actions.unslashed("/shop"));
        assertEquals("warp spawn", Actions.unslashed(" //warp spawn "));
        assertEquals("shop", Actions.unslashed("shop"));
        assertEquals("give a b/c", Actions.unslashed("/give a b/c"));
        assertEquals("", Actions.unslashed("/"));
    }
}
