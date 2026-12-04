package dev.luis.asyncDisplay.life;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MotionEffectTest {

    private static final LifeSettings SETTINGS = LifeSettings.read(new YamlConfiguration());

    @Test
    void shakesAndBouncesStepEveryTickAndWavesPlanAhead() {
        assertEquals(1, LifeEngine.motionStep(SETTINGS, 0L, 0L, 0L, true));
        assertEquals(1, LifeEngine.motionStep(SETTINGS, 4000L, 0L, 1800L, true));
        int pulse = LifeEngine.motionStep(SETTINGS, 0L, 0L, 1800L, false);
        assertTrue(pulse >= 1 && pulse <= 3, pulse + "");
        assertEquals(4, LifeEngine.motionStep(SETTINGS, 7000L, 0L, 3600L, false));
        assertEquals(LifeEngine.motionStep(SETTINGS, 7000L, 0L), LifeEngine.motionStep(SETTINGS, 7000L, 0L, 0L, false));
    }

    @Test
    void shakeAndBounceDieDownAndStop() {
        assertEquals(1.0D, LifeEngine.decay(0.0D, 600L), 1.0E-9D);
        assertTrue(LifeEngine.decay(300.0D, 600L) < 0.3D);
        assertEquals(0.0D, LifeEngine.decay(600.0D, 600L), 1.0E-9D);
        assertEquals(0.0D, LifeEngine.decay(900.0D, 600L), 1.0E-9D);
        assertEquals(1.0D, LifeEngine.decay(900.0D, 0L), 1.0E-9D);
    }

    @Test
    void motionReactionsTakeTheirOwnDefaults() {
        Reaction shake = Reaction.read(Map.of("trigger", "RIGHT_CLICK", "effect", "SHAKE"), SETTINGS);
        assertNotNull(shake);
        assertEquals(600L, shake.durationMillis());
        assertEquals(300L, shake.periodMillis());
        assertEquals(9.0D, shake.angle(), 1.0E-9D);
        Reaction pulse = Reaction.read(Map.of("trigger", "IDLE", "effect", "PULSE"), SETTINGS);
        assertEquals(1.08D, pulse.scale(), 1.0E-9D);
        assertEquals(1800L, pulse.periodMillis());
        Reaction bounce = Reaction.read(Map.of("trigger", "LEFT_CLICK", "effect", "bounce", "height", 0.5D), SETTINGS);
        assertEquals(0.5D, bounce.height(), 1.0E-9D);
        assertEquals(1350L, bounce.durationMillis());
        Reaction sway = Reaction.read(Map.of("trigger", "LOOK", "effect", "SWAY", "angle", 12), SETTINGS);
        assertEquals(12.0D, sway.angle(), 1.0E-9D);
        assertTrue(Effect.SWAY.motion() && Effect.FLOAT.motion() && !Effect.POP.motion());
    }
}
