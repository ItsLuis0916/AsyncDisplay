package dev.luis.asyncDisplay.seat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeatBlocksReloadTest {

    @TempDir
    Path root;

    @Test
    void loadPicksUpHandEdits() throws Exception {
        Path file = root.resolve("seats.yml");
        SeatBlocks blocks = new SeatBlocks(file);
        blocks.put(new SeatBlocks.Entry("world", 1, 2, 3, Float.NaN));
        blocks.save();

        Files.writeString(file, "blocks:\n- world: world\n  x: 4\n  y: 5\n  z: 6\n  yaw: 90\n");
        blocks.load();

        assertNull(blocks.get(Seats.blockKey("world", 1, 2, 3)));
        assertNotNull(blocks.get(Seats.blockKey("world", 4, 5, 6)));

        Files.delete(file);
        blocks.load();
        assertNull(blocks.get(Seats.blockKey("world", 4, 5, 6)));
    }

    @Test
    void brokenFileKeepsSeatsAndIsNotOverwritten() throws Exception {
        Path file = root.resolve("seats.yml");
        SeatBlocks blocks = new SeatBlocks(file);
        blocks.put(new SeatBlocks.Entry("world", 1, 2, 3, Float.NaN));
        blocks.save();

        String typo = "blocks:\n- world: world\n x: 4\n";
        Files.writeString(file, typo);

        assertFalse(blocks.load());
        assertNotNull(blocks.get(Seats.blockKey("world", 1, 2, 3)));
        assertThrows(IOException.class, blocks::save);
        assertEquals(typo, Files.readString(file));

        Files.writeString(file, "blocks: []\n");
        assertTrue(blocks.load());
        assertNull(blocks.get(Seats.blockKey("world", 1, 2, 3)));
    }
}
