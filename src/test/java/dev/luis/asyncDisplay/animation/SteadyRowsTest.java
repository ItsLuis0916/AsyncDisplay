package dev.luis.asyncDisplay.animation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SteadyRowsTest {

    private static AnimationSettings settings(boolean keep) {
        AnimationSettings settings = new AnimationSettings("tips");
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionMillis(400L);
        settings.setKeepUnchanged(keep);
        settings.frames().add(new Frame(List.of("TIPS", "a"), 1000L));
        settings.frames().add(new Frame(List.of("TIPS", "b"), 1000L));
        return settings;
    }

    @Test
    void unchangedRowsStayOnlyWhenAskedFor() {
        for (boolean keep : new boolean[]{true, false}) {
            AnimationSettings settings = settings(keep);
            AnimationState state = new AnimationState(settings, 0L);
            boolean exiting = false;
            boolean entering = false;
            for (long now = 0L; now <= 3_000L; now += 50L) {
                state.advance(now);
                if (state.phase() == AnimationState.Phase.HOLDING) continue;
                exiting |= state.phase() == AnimationState.Phase.EXITING;
                entering |= state.phase() == AnimationState.Phase.ENTERING;
                String header = state.visibleFrame().lines().get(0);
                String body = state.visibleFrame().lines().get(1);
                assertTrue(BoardRenderer.steady(settings, state, 0, header) == keep);
                assertFalse(BoardRenderer.steady(settings, state, 1, body));
            }
            assertTrue(exiting && entering);
        }
    }

    @Test
    void exitPhaseWaitsForTheFadeTail() {
        AnimationSettings settings = settings(false);
        AnimationState state = new AnimationState(settings, 0L);
        long exitStart = -1L;
        long enterStart = -1L;
        for (long now = 0L; now <= 4_000L && enterStart < 0L; now += 10L) {
            state.advance(now);
            if (exitStart < 0L && state.phase() == AnimationState.Phase.EXITING) exitStart = now;
            if (exitStart >= 0L && state.phase() == AnimationState.Phase.ENTERING) enterStart = now;
        }
        assertTrue(enterStart - exitStart >= 200L + Tweens.TAIL_MILLIS, exitStart + " " + enterStart);
    }
}
