package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.config.ShippedFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShippedFileTest {

    @TempDir
    Path root;

    @Test
    void anUntouchedOldTemplateIsReplacedAndAnEditedOneStays() throws Exception {
        Path file = root.resolve("spawn-npc.yml");
        byte[] fresh = "title: \"\"\n".getBytes(StandardCharsets.UTF_8);
        Files.writeString(file, "title: \"{NAME}\"\r\n");
        Set<String> known = Set.of(ShippedFile.hash("title: \"{NAME}\"\n"));
        assertTrue(ShippedFile.refresh(file, fresh, known, root.resolve("trash")));
        assertEquals("title: \"\"\n", Files.readString(file));
        assertEquals("title: \"{NAME}\"\r\n", Files.readString(root.resolve("trash/spawn-npc.yml")));

        Files.writeString(file, "title: \"MINE\"\n");
        assertFalse(ShippedFile.refresh(file, fresh, known, root.resolve("trash2")));
        assertEquals("title: \"MINE\"\n", Files.readString(file));
    }

    @Test
    void theShippedTemplateIsInItsKnownList() throws Exception {
        try (InputStream template = getClass().getResourceAsStream("/templates/npc/spawn-npc.yml");
             InputStream known = getClass().getResourceAsStream("/templates/npc/spawn-npc.known")) {
            String hash = ShippedFile.hash(new String(template.readAllBytes(), StandardCharsets.UTF_8));
            assertTrue(new String(known.readAllBytes(), StandardCharsets.UTF_8).lines().anyMatch(hash::equals),
                    "add " + hash + " to templates/npc/spawn-npc.known");
        }
    }
}
