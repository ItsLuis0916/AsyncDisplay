package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EaseTest {

    @Test
    void endpointsAndMidpoint() {
        assertEquals(0.0D, Ease.inOut(0.0D));
        assertEquals(1.0D, Ease.inOut(1.0D));
        assertEquals(0.5D, Ease.inOut(0.5D), 1.0E-9D);
        assertEquals(0.0D, Ease.inOut(-3.0D));
        assertEquals(1.0D, Ease.inOut(9.0D));
    }

    @Test
    void movesSlowAtTheEndsAndIncreases() {
        assertTrue(Ease.inOut(0.1D) < 0.1D);
        assertTrue(Ease.inOut(0.9D) > 0.9D);
        double before = 0.0D;
        for (int i = 1; i <= 100; i++) {
            double now = Ease.inOut(i / 100.0D);
            assertTrue(now >= before);
            before = now;
        }
    }

    @Test
    void anglesTakeTheShortWay() {
        assertEquals(180.0F, Math.abs(Ease.wrap(Ease.lerpAngle(170.0F, -170.0F, 0.5D))), 1.0E-4F);
        assertEquals(10.0F, Ease.lerpAngle(350.0F, 30.0F, 0.5D) % 360.0F, 1.0E-4F);
        assertEquals(-90.0F, Ease.wrap(270.0F));
        assertEquals(180.0F, Ease.wrap(-180.0F));
    }
}
