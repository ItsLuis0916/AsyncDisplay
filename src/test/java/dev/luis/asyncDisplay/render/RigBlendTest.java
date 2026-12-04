package dev.luis.asyncDisplay.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RigBlendTest {

    @Test
    void blendEasesFromZeroToOneOverTheConfiguredTicks() {
        assertEquals(0.0F, RigAnimator.blend(0L, 6), 1.0E-6F);
        assertEquals(1.0F, RigAnimator.blend(300L, 6), 1.0E-6F);
        assertEquals(1.0F, RigAnimator.blend(5000L, 6), 1.0E-6F);
        assertEquals(1.0F, RigAnimator.blend(0L, 0), 1.0E-6F);
        assertEquals(0.5F, RigAnimator.blend(150L, 6), 1.0E-6F);
        float last = -1.0F;
        for (long at = 0L; at <= 300L; at += 10L) {
            float weight = RigAnimator.blend(at, 6);
            assertTrue(weight >= last, at + "");
            last = weight;
        }
        assertTrue(RigAnimator.blend(50L, 6) < 50.0F / 300.0F);
    }
}
