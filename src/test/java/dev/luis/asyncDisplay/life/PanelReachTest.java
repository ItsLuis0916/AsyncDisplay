package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.interact.Plane;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PanelReachTest {

    @Test
    void farPanelsAreSkippedBeforeAnyPlaneMath() {
        Panel panel = new Panel(100.0D, 64.0D, 100.0D, 0.0F, (byte) 1, 1.0D, 0.0D, 2.0D);
        assertTrue(Sight.beyond(100.0D, 0.0D, 0.0D, panel, 0.0D, 6.0D));
        assertFalse(Sight.beyond(5.0D, 1.0D, 0.0D, panel, 0.0D, 6.0D));
        assertTrue(Double.isNaN(Sight.hit(0.0D, 64.0D, 0.0D, 0.0F, 0.0F, panel, 0.0D, 6.0D)));
    }

    @Test
    void theSkipNeverDropsARealHit() {
        Random random = new Random(11L);
        int hits = 0;
        for (int i = 0; i < 20000; i++) {
            Panel panel = new Panel(random.nextGaussian() * 4.0D, random.nextGaussian() * 2.0D,
                    random.nextGaussian() * 4.0D, (float) (random.nextDouble() * 360.0D), (byte) random.nextInt(4),
                    0.2D + random.nextDouble() * 2.0D, -random.nextDouble(), random.nextDouble() * 3.0D);
            float yaw = (float) (random.nextDouble() * 360.0D - 180.0D);
            float pitch = (float) (random.nextDouble() * 180.0D - 90.0D);
            double padding = random.nextDouble() * 0.3D;
            double reach = 1.0D + random.nextDouble() * 8.0D;
            double turn = Math.toRadians(yaw);
            double tilt = Math.toRadians(pitch);
            Plane plane = Plane.hit(-Math.sin(turn) * Math.cos(tilt), -Math.sin(tilt), Math.cos(turn) * Math.cos(tilt),
                    panel.x(), panel.y(), panel.z(), panel.billboard(), panel.yaw(), false);
            boolean inside = plane != null && plane.distance() > 0.0D && plane.distance() <= reach
                    && Math.abs(plane.x()) <= panel.halfWidth() + padding
                    && plane.y() >= panel.bottom() - padding && plane.y() <= panel.top() + padding;
            if (!inside) continue;
            hits++;
            assertFalse(Sight.beyond(panel.x(), panel.y(), panel.z(), panel, padding, reach));
            assertFalse(Double.isNaN(Sight.hit(0.0D, 0.0D, 0.0D, yaw, pitch, panel, padding, reach)));
        }
        assertTrue(hits > 100);
    }
}
