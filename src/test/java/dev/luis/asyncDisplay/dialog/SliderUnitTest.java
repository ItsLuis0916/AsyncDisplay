package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SliderUnitTest {

    @Test
    void textVisibilityIsShownInPercentAndStoredAsByte() throws Exception {
        YamlConfiguration gui = new YamlConfiguration();
        try (Reader reader = new InputStreamReader(
                SliderUnitTest.class.getResourceAsStream("/gui/hologram.yml"), StandardCharsets.UTF_8)) {
            gui.load(reader);
        }
        double factor = gui.getDouble("units.opacity.factor");
        Slider full = Slider.of(0, 100, 5, factor, null, 255.0D, 255.0D);
        assertEquals(100.0F, full.initial(), 0.001F);
        assertEquals(255L, Math.round(full.stored(100.0F)));
        assertEquals(128L, Math.round(full.stored(50.0F)));
        assertEquals(0L, Math.round(full.stored(0.0F)));
    }
}
