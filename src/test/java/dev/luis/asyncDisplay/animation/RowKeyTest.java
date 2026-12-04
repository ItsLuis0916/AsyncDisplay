package dev.luis.asyncDisplay.animation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class RowKeyTest {

    @Test
    void rowKeysAreBuiltOncePerBoardAndRow() {
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        String first = renderer.rowKey("pt_h001", 3);
        assertEquals("pt_h001#3", first);
        assertSame(first, renderer.rowKey("pt_h001", 3));
        assertEquals("pt_h001#20", renderer.rowKey("pt_h001", 20));
        assertSame(first, renderer.rowKey("pt_h001", 3));
        assertEquals("pt_h002#3", renderer.rowKey("pt_h002", 3));
        renderer.forget("pt_h001");
        String again = renderer.rowKey("pt_h001", 3);
        assertEquals(first, again);
        assertNotSame(first, again);
    }
}
