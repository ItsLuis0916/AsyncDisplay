package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.store.ObjectStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FreeNameTest {

    @Test
    void nameOfABrokenFileIsNotFree(@TempDir Path root) throws IOException {
        Path objects = Files.createDirectories(root.resolve("objects"));
        Files.writeString(objects.resolve("shop-2.yml"), "type: \"HOLOGRAM\n");
        ObjectStore store = new ObjectStore(root, 10);
        store.scan();
        ObjectService service = new ObjectService(null, store, null, null);
        assertTrue(service.taken("shop-2"));
        assertEquals("shop-3", service.freeName("shop"));
        service.shutdown();
    }
}
