package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeenStoreTest {

    @TempDir
    Path folder;

    @Test
    void survivesARestart() {
        Path file = folder.resolve("data").resolve("tour-seen.yml");
        UUID luis = UUID.randomUUID();
        SeenStore store = new SeenStore(file);
        store.load();
        assertFalse(store.has(luis));
        assertTrue(store.mark(luis));
        assertFalse(store.mark(luis));
        SeenStore again = new SeenStore(file);
        again.load();
        assertTrue(again.has(luis));
        assertEquals(1, again.size());
    }

    @Test
    void resetMakesThePlayerNewAgain() {
        Path file = folder.resolve("tour-seen.yml");
        UUID id = UUID.randomUUID();
        SeenStore store = new SeenStore(file);
        store.mark(id);
        assertTrue(store.forget(id));
        assertFalse(store.forget(id));
        SeenStore again = new SeenStore(file);
        again.load();
        assertFalse(again.has(id));
    }

    @Test
    void brokenEntriesAreIgnored() throws Exception {
        UUID good = UUID.randomUUID();
        Path file = folder.resolve("tour-seen.yml");
        Files.writeString(file, "seen:\n  - not-a-uuid\n  - " + good + "\n  - 42\n");
        SeenStore store = new SeenStore(file);
        store.load();
        assertEquals(1, store.size());
        assertTrue(store.has(good));
    }

    @Test
    void brokenFileIsNeverOverwritten() throws Exception {
        Path file = folder.resolve("tour-seen.yml");
        String broken = "seen:\n  - \"abc\n";
        Files.writeString(file, broken);
        SeenStore store = new SeenStore(file);
        assertFalse(store.load());
        assertTrue(store.mark(UUID.randomUUID()));
        assertEquals(broken, Files.readString(file));
        Files.writeString(file, "seen: []\n");
        assertTrue(store.load());
        UUID id = UUID.randomUUID();
        store.mark(id);
        assertTrue(Files.readString(file).contains(id.toString()));
    }

    @Test
    void aFailedWriteKeepsTheOldFile() throws Exception {
        Path file = folder.resolve("tour-seen.yml");
        SeenStore store = new SeenStore(file);
        store.mark(UUID.randomUUID());
        String before = Files.readString(file);
        Files.createDirectory(folder.resolve("tour-seen.yml.tmp"));
        assertThrows(java.io.UncheckedIOException.class, () -> store.mark(UUID.randomUUID()));
        assertEquals(before, Files.readString(file));
    }
}
