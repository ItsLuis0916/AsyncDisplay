package dev.luis.asyncDisplay.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FolderWatchTest {

    @TempDir
    Path folder;

    @Test
    void scansOnStartOnChangeAndAfterTheFullInterval() throws Exception {
        AtomicLong now = new AtomicLong(1_000L);
        try (FolderWatch watch = new FolderWatch(List.of(folder, folder.resolve("missing")), now::get, () -> 30_000L)) {
            assertTrue(watch.due());
            assertFalse(watch.due());

            Files.writeString(folder.resolve("a.yml"), "x");
            boolean seen = false;
            for (int i = 0; i < 100 && !seen; i++) {
                seen = watch.due();
                if (!seen) Thread.sleep(50L);
            }
            assertTrue(seen);
            assertFalse(watch.due());

            now.addAndGet(30_000L);
            assertTrue(watch.due());
            assertFalse(watch.due());
        }
    }
}
