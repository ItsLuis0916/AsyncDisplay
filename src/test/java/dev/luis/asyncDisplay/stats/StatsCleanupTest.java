package dev.luis.asyncDisplay.stats;

import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.UndoStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatsCleanupTest {

    private static final StatsSettings ON = new StatsSettings(true, 10, 12.0D, 0.25D, 10, 60L, 10);

    @Test
    void playersInTheEditorAreNotCounted(@TempDir Path root) {
        ObjectStats stats = new ObjectStats(root, () -> ON, Clock.systemUTC(), reason -> {
        });
        UUID editor = UUID.randomUUID();
        UUID visitor = UUID.randomUUID();
        stats.ignore(Set.of(editor)::contains);
        stats.look("npc", editor);
        stats.click("npc", editor);
        stats.look("npc", visitor);
        ObjectStats.Numbers today = stats.summary("npc").today();
        assertEquals(1L, today.looks());
        assertEquals(0L, today.clicks());
        assertEquals(1L, today.players());
    }

    @Test
    void forgetDropsTheNumbersOfAName(@TempDir Path root) {
        ObjectStats stats = new ObjectStats(root, () -> ON, Clock.systemUTC(), reason -> {
        });
        stats.look("npc", UUID.randomUUID());
        stats.look("other", UUID.randomUUID());
        stats.forget("npc");
        assertTrue(stats.summary("npc").total().empty());
        assertTrue(stats.summary("npc").week().empty());
        assertEquals(1L, stats.summary("other").total().looks());
        stats.flush();
        stats.load();
        assertTrue(stats.summary("npc").total().empty());
    }

    @Test
    void onlyANewObjectCountsAsCreatedNotItsUndo(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        List<String> created = new ArrayList<>();
        store.onCreate(created::add);
        store.put(UndoStack.CONSOLE, "npc", "type: NPC\n");
        store.put(UndoStack.CONSOLE, "npc", "type: NPC\nskin: Notch\n");
        store.delete(UndoStack.CONSOLE, "npc");
        store.undo(UndoStack.CONSOLE);
        assertEquals(List.of("npc"), created);
        store.delete(UndoStack.CONSOLE, "npc");
        store.put(UndoStack.CONSOLE, "npc", "type: NPC\n");
        assertEquals(List.of("npc", "npc"), created);
    }
}
