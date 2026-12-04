package dev.luis.asyncDisplay.life;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class LinkGlowTest {

    @Test
    void linkedLabelsNeverGetTheGlowBackground() {
        Overlay lit = new Overlay(1.18F, 0.0F, 0.0F, "light_purple", null, 4);
        assertSame(lit, LifeEngine.part(lit, true, false));
        assertSame(Overlay.NONE, LifeEngine.part(lit, false, false));
        assertNull(LifeEngine.part(lit, false, true).glow());

        Overlay text = new Overlay(1.18F, 0.0F, 0.0F, "light_purple", List.of("Hi"), 4);
        Overlay label = LifeEngine.part(text, false, true);
        assertNull(label.glow());
        assertEquals(List.of("Hi"), label.text());
        assertEquals(1.0F, label.scale());
        assertEquals("light_purple", LifeEngine.part(text, true, false).glow());
    }
}
