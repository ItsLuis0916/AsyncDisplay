package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.image.ImageSpec;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImageFieldsTest {

    private static List<String> shown(String source) throws IOException {
        YamlConfiguration gui;
        try (InputStream in = ImageFieldsTest.class.getResourceAsStream("/gui/hologram.yml")) {
            gui = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return gui.getMapList("screens.image.fields").stream()
                .filter(field -> FieldFilter.fits(field, "", "", "", source, ""))
                .map(field -> String.valueOf(field.get("key"))).toList();
    }

    private static YamlConfiguration image(Map<String, Object> values) {
        YamlConfiguration config = new YamlConfiguration();
        values.forEach((key, value) -> config.set("image." + key, value));
        return config;
    }

    @Test
    void showsComesFirstAndOnlyTheMatchingFieldFollows() throws IOException {
        assertEquals(List.of("image.source", "image.file", "image.width", "image.height", "image.dither"), shown("FILE"));
        assertEquals(List.of("image.source", "image.url", "image.width", "image.height", "image.dither"), shown("URL"));
        assertEquals(List.of("image.source", "image.qr", "image.width", "image.height"), shown("QR"));
    }

    @Test
    void theChosenSourceIsTheSavedOne() {
        assertEquals(ImageSpec.Source.URL, ImageSpec.chosen(image(Map.of("source", "url"))));
        assertEquals(ImageSpec.Source.FILE, ImageSpec.chosen(image(Map.of("source", "FILE"))));
    }

    @Test
    void withoutASavedSourceItFollowsTheFilledFieldOrQr() {
        assertEquals(ImageSpec.Source.URL, ImageSpec.chosen(image(Map.of("url", "https://a.b/c.png"))));
        assertEquals(ImageSpec.Source.QR, ImageSpec.chosen(new YamlConfiguration()));
        assertEquals(ImageSpec.Source.QR, ImageSpec.chosen(image(Map.of("source", "nonsense"))));
    }
}
