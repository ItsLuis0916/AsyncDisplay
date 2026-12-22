package dev.luis.asyncDisplay.animation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmptyEffectTagTest {

    @Test
    void aTagWithOnlySeparatorsKeepsTheText() {
        assertEquals("Hello", TextEffect.split("<fx::>Hello", null).body());
    }
}
