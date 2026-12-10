package dev.luis.asyncDisplay.life;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.animation.TransitionType;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TurnTest {

    private static final Vector3f REST = new Vector3f(0.0F, 0.0F, 0.0F);
    private static final Vector3f SIZE = new Vector3f(1.0F, 1.0F, 1.0F);
    private static final double HEIGHT = 1.0D;
    private static final double WIDTH = 2.0D;
    private static final float EPSILON = 1.0E-4F;
    private static final EnumSet<TransitionType> SIDED = EnumSet.of(TransitionType.PUSH, TransitionType.CUBE,
            TransitionType.SWING);

    private static Fold.Pose pose(TransitionType type, int sign, boolean exit, double factor) {
        return new Turn(type, sign, exit, (float) factor, 0.6D).pose(REST, SIZE, HEIGHT, WIDTH);
    }

    private static void rests(Fold.Pose pose, String label) {
        assertEquals(REST.x, pose.translation().x, EPSILON, label);
        assertEquals(REST.y, pose.translation().y, EPSILON, label);
        assertEquals(REST.z, pose.translation().z, EPSILON, label);
        assertEquals(SIZE.x, pose.scale().x, EPSILON, label);
        assertEquals(SIZE.y, pose.scale().y, EPSILON, label);
        Quaternion4f turn = pose.rotation();
        if (turn != null) assertEquals(1.0F, Math.abs(turn.getW()), EPSILON, label);
    }

    private static boolean gone(Fold.Pose pose) {
        boolean flat = pose.scale().x < EPSILON || pose.scale().y < EPSILON;
        Quaternion4f turn = pose.rotation();
        boolean edge = turn != null && Math.abs(Math.abs(turn.getW()) - Math.cos(Math.PI / 4.0D)) < EPSILON;
        return flat || edge;
    }

    @Test
    void everyTypeStandsAtRestAtTheStartAndEndAndIsGoneWhenClosed() {
        for (TransitionType type : TransitionType.values()) {
            if (!type.folds()) continue;
            for (int sign : new int[]{1, -1}) {
                String label = type + " " + sign;
                rests(pose(type, sign, true, 1.0D), label);
                rests(pose(type, sign, false, 1.0D), label);
                assertTrue(gone(pose(type, sign, true, 0.0D)), label);
                assertTrue(gone(pose(type, sign, false, 0.0D)), label);
                assertFalse(gone(pose(type, sign, true, 0.3D)), label);
            }
        }
    }

    @Test
    void nextButtonMovesTheOldPageLeftAndBringsTheNewOneFromTheRight() {
        for (TransitionType type : SIDED) {
            assertTrue(pose(type, 1, true, 0.5D).translation().x < -EPSILON, type.name());
            assertTrue(pose(type, -1, true, 0.5D).translation().x > EPSILON, type.name());
        }
        for (TransitionType type : EnumSet.of(TransitionType.PUSH, TransitionType.CUBE)) {
            assertTrue(pose(type, 1, false, 0.5D).translation().x > EPSILON, type.name());
            assertTrue(pose(type, -1, false, 0.5D).translation().x < -EPSILON, type.name());
        }
    }

    @Test
    void theOtherButtonMirrorsTheMove() {
        for (TransitionType type : TransitionType.values()) {
            if (!type.folds()) continue;
            for (boolean exit : new boolean[]{true, false}) {
                Fold.Pose next = pose(type, 1, exit, 0.5D);
                Fold.Pose back = pose(type, -1, exit, 0.5D);
                String label = type + " " + exit;
                if (type == TransitionType.ROLL) {
                    assertEquals(next.scale().y, back.scale().y, EPSILON, label);
                    float top = (float) (next.translation().y + next.scale().y * HEIGHT);
                    float bottom = back.translation().y;
                    assertEquals(exit ? HEIGHT : 0.5D, top, EPSILON, label);
                    assertEquals(exit ? 0.0D : 0.5D, bottom, EPSILON, label);
                    continue;
                }
                if (type == TransitionType.SWING) continue;
                assertEquals(-next.translation().x, back.translation().x, EPSILON, label);
                assertEquals(next.translation().y, back.translation().y, EPSILON, label);
                if (next.rotation() != null) {
                    assertEquals(-next.rotation().getY(), back.rotation().getY(), EPSILON, label);
                }
            }
        }
    }

    @Test
    void flipTurnsTheCardAwayFromTheButton() {
        assertEquals(-Math.sin(Math.PI / 8.0D), pose(TransitionType.FLIP, 1, true, 0.5D).rotation().getY(), EPSILON);
        assertEquals(Math.sin(Math.PI / 8.0D), pose(TransitionType.FLIP, 1, false, 0.5D).rotation().getY(), EPSILON);
    }

    @Test
    void rollFoldsIntoTheTopForNextAndIntoTheBottomForBack() {
        Fold.Pose up = pose(TransitionType.ROLL, 1, true, 0.5D);
        Fold.Pose down = pose(TransitionType.ROLL, -1, true, 0.5D);
        assertEquals(0.5D, up.translation().y, EPSILON);
        assertEquals(0.0D, down.translation().y, EPSILON);
        assertEquals(0.5D, up.scale().y, EPSILON);
    }

    @Test
    void slideAndNoneTurnLikeFlip() {
        assertEquals(TransitionType.FLIP, Turn.played(TransitionType.SLIDE));
        assertEquals(TransitionType.PUSH, Turn.played(TransitionType.PUSH));
    }

    @Test
    void stepsCloseHoldOneTickSwapAndOpen() {
        PageTurn.Step start = PageTurn.at(TransitionType.ZOOM, Easing.LINEAR, 400L, 0L);
        assertTrue(start.exit());
        assertFalse(start.swapped());
        assertEquals(0.0D, start.factor(), EPSILON);
        assertEquals(4, start.ticks());
        PageTurn.Step closed = PageTurn.at(TransitionType.ZOOM, Easing.LINEAR, 400L, 200L);
        assertFalse(closed.swapped());
        PageTurn.Step swapped = PageTurn.at(TransitionType.ZOOM, Easing.LINEAR, 400L, 250L);
        assertTrue(swapped.swapped());
        assertEquals(0, swapped.ticks());
        PageTurn.Step open = PageTurn.at(TransitionType.ZOOM, Easing.LINEAR, 400L, 300L);
        assertFalse(open.exit());
        assertEquals(1.0D, open.factor(), EPSILON);
        assertTrue(PageTurn.at(TransitionType.ZOOM, Easing.LINEAR, 400L, 500L).done());
        PageTurn.Step eased = PageTurn.at(TransitionType.ZOOM, Easing.EASE_IN_OUT, 400L, 0L);
        assertEquals(2, eased.ticks());
        assertTrue(eased.factor() > 0.0D && eased.factor() < 1.0D);
    }

    @Test
    void aLabelOnAnNpcTurnsWhileTheNpcStaysStill() {
        Turn turn = new Turn(TransitionType.ROLL, 1, true, 0.5F, 0.6D);
        Overlay full = new Overlay(1.0F, 0.0F, 0.0F, null, java.util.List.of("a"), 2, 0.0F, turn);
        assertEquals(turn, LifeEngine.part(full, false, true).turn());
        assertEquals(null, LifeEngine.part(full, true, false).turn());
        assertEquals(turn, LifeEngine.part(full, true, true).turn());
    }
}
