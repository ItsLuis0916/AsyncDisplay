package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.animation.TextEffect;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReviewFixTest {

    private static YamlConfiguration shipped() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                ReviewFixTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
    }

    @AfterEach
    void restore() {
        TextEffect.configure(shipped());
    }

    @Test
    void textEffectFallbacksMatchTheShippedConfig() {
        YamlConfiguration config = shipped();
        for (TextEffect.Type type : TextEffect.Type.values()) {
            TextEffect.configure(config);
            TextEffect fromFile = TextEffect.defaults(type);
            TextEffect.configure(new YamlConfiguration());
            assertEquals(fromFile, TextEffect.defaults(type), type.name());
        }
    }

    @Test
    void badEffectColoursInTheConfigFallBackInsteadOfBreakingTheHologram() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("text-effects:\n  wave: {color: red, second-color: '#12'}\n"
                + "  blink: {second-color: grey}\n  typewriter: {color: yellow}\n");
        TextEffect.configure(config);
        TextEffect wave = TextEffect.defaults(TextEffect.Type.WAVE);
        assertEquals("#FFFFFF", wave.first());
        assertEquals("#5A5A5A", wave.second());
        assertDoesNotThrow(() -> wave.apply("Hello", 300L));
        assertDoesNotThrow(() -> TextEffect.defaults(TextEffect.Type.BLINK).apply("Hello", 600L));
        assertDoesNotThrow(() -> TextEffect.split("<fx:wave>Hello", null).effect().apply("Hello", 300L));
        assertEquals("#FFDF25", TextEffect.defaults(TextEffect.Type.TYPEWRITER).first());
    }
}
