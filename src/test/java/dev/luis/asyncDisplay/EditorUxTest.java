package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.Page;
import dev.luis.asyncDisplay.editor.Snap;
import dev.luis.asyncDisplay.object.Position;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class EditorUxTest {

    private static final Position RAW = new Position("world", 10.37, -3.12, -7.8, 52.0F, 5.0F);

    private static Position at(double x, double y, double z, float yaw) {
        return new Position("world", x, y, z, yaw, 5.0F);
    }

    @Test
    void positionSnapsToWorldCoordinates() {
        assertEquals(at(10.0, -3.0, -8.0, 52.0F), new Snap(true, 1.0, 15.0).apply(RAW, false));
        assertEquals(at(10.5, -3.0, -8.0, 52.0F), new Snap(true, 0.5, 15.0).apply(RAW, false));
        assertEquals(at(10.25, -3.0, -7.75, 52.0F), new Snap(true, 0.25, 15.0).apply(RAW, false));
        assertSame(RAW, new Snap(false, 1.0, 15.0).apply(RAW, true));
    }

    @Test
    void angleSnapsOnlyAfterRotating() {
        assertEquals(45.0F, new Snap(true, 1.0, 15.0).apply(RAW, true).yaw());
        assertEquals(45.0F, new Snap(true, 1.0, 45.0).apply(RAW, true).yaw());
        assertEquals(52.0F, new Snap(true, 1.0, 45.0).apply(RAW, false).yaw());
    }

    @Test
    void scrollingTurnsToTheNextGridAngle() {
        Snap snap = new Snap(true, 1.0, 15.0);
        assertEquals(60.0F, snap.turn(52.0F, 1));
        assertEquals(45.0F, snap.turn(52.0F, -1));
        assertEquals(75.0F, snap.turn(60.0F, 1));
        assertEquals(45.0F, snap.turn(60.0F, -1));
        assertEquals(0.0F, Math.abs(snap.turn(345.0F, 1)));
        assertEquals(-15.0F, snap.turn(0.0F, -1));
    }

    @Test
    void centerUsesTheBlockMiddleAndKeepsHeight() {
        assertEquals(at(10.5, -3.12, -7.5, 52.0F), Snap.center(RAW));
        assertEquals(at(-0.5, 4.0, 0.5, 0.0F), Snap.center(at(-0.01, 4.0, 0.0, 0.0F)));
    }

    @Test
    void backChainFollowsTheOpenedDialogs() {
        Page list = Page.list(0);
        Page object = Page.push(list, Page.of("a", "main"));
        Page style = Page.push(object, Page.of("a", "style"));
        assertEquals(object, style.parent());
        assertEquals(list, style.parent().parent());
        assertNull(style.parent().parent().parent());
    }

    @Test
    void reopeningADialogDoesNotGrowTheChain() {
        Page object = Page.push(Page.list(0), Page.of("a", "main"));
        Page again = Page.push(Page.push(object, Page.list(0)), Page.of("a", "main"));
        assertEquals(object, again);
        Page second = Page.push(Page.push(object, Page.list(0)), Page.of("b", "main"));
        assertEquals(object.parent(), second.parent());
        assertNull(object.parent().parent());
    }

    @Test
    void pagingKeepsTheParentAndDeletingDropsTheObject() {
        Page opened = Page.push(Page.of("a", "main"), Page.list(0));
        assertEquals(1, opened.at(1).index());
        assertEquals(opened.parent(), opened.at(1).parent());
        Page object = Page.push(opened.at(1), Page.of("b", "main"));
        Page delete = Page.push(object, Page.of("b", Page.DELETE));
        assertEquals(opened.at(1), delete.without("b"));
        assertNull(Page.push(Page.of("b", "main"), Page.of("b", "style")).without("b"));
    }
}
