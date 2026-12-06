package dev.luis.asyncDisplay.store;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionsTest {

    private static final String ONE = "type: HOLOGRAM\ntext: [one]\nstyle: {scale: 1.0}\n";
    private static final String TWO = "type: HOLOGRAM\ntext: [two]\nstyle: {scale: 1.0}\n";
    private static final String THREE = "type: HOLOGRAM\ntext: [two]\nstyle: {scale: 2.0}\n";

    @Test
    void listsEarlierStatesNewestFirstWithWhatChanged() {
        List<UndoStack.Entry> history = List.of(
                new UndoStack.Entry("sign", null, ONE, List.of(), 1000L),
                new UndoStack.Entry("sign", ONE, TWO, List.of(), 2000L),
                new UndoStack.Entry("other", ONE, TWO, List.of(), 2500L),
                UndoStack.Entry.group(List.of(new UndoStack.Entry("sign", TWO, THREE, List.of(), 3000L))));
        List<Versions.Version> versions = Versions.of(history, "sign", THREE, 10);
        assertEquals(2, versions.size());
        assertEquals(TWO, versions.get(0).content());
        assertEquals(3000L, versions.get(0).at());
        assertEquals(List.of("style.scale"), versions.get(0).changed());
        assertEquals(ONE, versions.get(1).content());
        assertEquals(List.of("text"), versions.get(1).changed());
        assertEquals(1, Versions.of(history, "sign", THREE, 1).size());
        assertTrue(Versions.of(history, "missing", null, 10).isEmpty());
    }

    @Test
    void historyKeepsTheTimeAndReadsOldEntriesWithout() {
        UndoStack stack = new UndoStack(10);
        stack.push(new UndoStack.Entry("sign", ONE, TWO, List.of(), 4242L));
        UndoStack copy = new UndoStack(10);
        copy.load(stack.serialize());
        assertEquals(4242L, copy.history().get(0).at());
        UndoStack old = new UndoStack(10);
        old.load("entries:\n- {name: sign, before: a, after: b}\n");
        assertEquals(0L, old.history().get(0).at());
    }
}
