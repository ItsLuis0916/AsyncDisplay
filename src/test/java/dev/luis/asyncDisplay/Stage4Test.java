package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Panel;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Sight;
import dev.luis.asyncDisplay.life.Templates;
import dev.luis.asyncDisplay.life.TextWidth;
import dev.luis.asyncDisplay.life.Timeline;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Stage4Test {

    private static LifeSettings settings() throws Exception {
        try (Reader reader = new InputStreamReader(
                Stage4Test.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return LifeSettings.read(yaml);
        }
    }

    @Test
    void ownTemplatesGoToTheTrashAndShippedOnesStay(@TempDir Path root) throws IOException {
        Files.writeString(root.resolve("templates.yml"),
                "templates:\n  shipped:\n    reactions:\n      - { trigger: LOOK, effect: POP }\n");
        Templates templates = new Templates(root);
        templates.reload();
        assertTrue(templates.save("mine", List.of(Map.of("trigger", "LOOK", "effect", "GLOW"))));
        assertTrue(templates.removable("mine"));
        assertFalse(templates.removable("shipped"));
        assertEquals(Templates.Removal.SHIPPED, templates.delete("shipped"));
        assertEquals(Templates.Removal.UNKNOWN, templates.delete("nothing"));
        assertEquals(Templates.Removal.UNKNOWN, templates.delete("../templates"));
        assertEquals(Templates.Removal.DELETED, templates.delete("mine"));
        assertNull(templates.get("mine"));
        assertNotNull(templates.get("shipped"));
        try (Stream<Path> files = Files.walk(root.resolve("trash"))) {
            assertTrue(files.anyMatch(file -> file.endsWith(Path.of("templates", "mine.yml"))));
        }
    }

    @Test
    void lookingAwayDuringTheDelayCancels() throws Exception {
        LifeSettings settings = settings();
        assertTrue(Reaction.read(Map.of("trigger", "LOOK", "effect", "SOUND"), settings).cancelOnEnd());
        assertFalse(Reaction.read(Map.of("trigger", "LOOK", "effect", "SOUND", "cancel-on-end", false), settings)
                .cancelOnEnd());

        for (long length : new long[]{0L, 500L, Timeline.HELD}) {
            Timeline cancelled = new Timeline(new long[1]);
            assertTrue(cancelled.start(0, 0L, 1000L, length, 5000L));
            cancelled.end(0, 200L, true, 1000L, true);
            assertEquals(0L, cancelled.advance(1000L));
            assertTrue(cancelled.idle());
            assertTrue(cancelled.start(0, 1100L, 1000L, length, 5000L));

            Timeline kept = new Timeline(new long[1]);
            kept.start(0, 0L, 1000L, length, 0L);
            kept.end(0, 200L, false, 1000L, true);
            assertEquals(1L, kept.advance(1000L));
            kept.advance(3000L);
            assertTrue(kept.idle());
        }
    }

    @Test
    void lookBoxFollowsTheTextWidth() throws Exception {
        LifeSettings settings = settings();
        int pixels = TextWidth.lines(TextFormat.parse("Shop here"), settings.glyphWidths()).get(0);
        assertEquals(52, pixels);
        assertEquals(List.of(7, 14), TextWidth.lines(TextFormat.parse("<b>i</b>ii<newline>iiiiiii"),
                Map.of((int) 'i', 2)).stream().toList());

        double half = pixels * settings.charWidth() / TextWidth.GLYPH / 2.0D;
        assertEquals(0.65D, half, 1.0E-9D);
        for (byte billboard : new byte[]{0, 1, 3}) {
            Panel panel = new Panel(0.0D, 0.0D, 3.0D, 180.0F, billboard, half, 0.0D, 0.25D);
            assertTrue(looks(panel, 0.0F, 0.0D));
            assertTrue(looks(panel, 11.0F, 0.0D));
            assertFalse(looks(panel, 15.0F, 0.0D));
            assertTrue(looks(panel, 14.0F, settings.holdPadding()));
            assertFalse(looks(panel, 20.0F, settings.holdPadding()));
            assertFalse(looks(panel, 30.0F, settings.holdPadding()));
            assertFalse(looks(panel, 180.0F, 0.0D));
        }
    }

    private static boolean looks(Panel panel, float yaw, double padding) {
        return Sight.looks(0.0D, 0.125D, 0.0D, yaw, 0.0F, panel, padding, 8.0D);
    }
}
