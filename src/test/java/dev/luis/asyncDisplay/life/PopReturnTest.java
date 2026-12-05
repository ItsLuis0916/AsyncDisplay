package dev.luis.asyncDisplay.life;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PopReturnTest {

    @Test
    void lookingAwayShrinksOverTheSameTicksInsteadOfJumping() {
        Overlay back = new Overlay(1.0F, 0.0F, 0.0F, null, null, 4);
        for (boolean root : new boolean[]{true, false}) {
            Overlay sent = LifeEngine.part(back, root, false);
            assertTrue(sent.plain());
            assertEquals(4, sent.ticks(), "root " + root);
        }
        assertEquals(Overlay.NONE, LifeEngine.part(Overlay.NONE, true, false));
    }
}
