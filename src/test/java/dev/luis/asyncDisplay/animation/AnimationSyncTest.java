package dev.luis.asyncDisplay.animation;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimationSyncTest {

    private static final long START = 1_790_000_000_123L;

    private static AnimationSettings settings(int rows) {
        AnimationSettings settings = new AnimationSettings("column");
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionMillis(400L);
        for (int i = 0; i < 3; i++) settings.frames().add(new Frame(Collections.nCopies(rows, "p" + i), 1000L));
        return settings;
    }

    @Test
    void reloadedObjectShowsTheSameFrameAtTheSameTime() {
        AnimationState kept = new AnimationState(settings(2), START);
        AnimationState other = new AnimationState(settings(6), START);
        int switches = 0;
        for (long now = START; now <= START + 12_000L; now += 50L) {
            if (now == START + 4_350L) other = new AnimationState(settings(6), now);
            if (kept.advance(now)) switches++;
            other.advance(now);
            assertEquals(kept.frameIndex(), other.frameIndex());
        }
        assertTrue(switches >= 8);
    }

    @Test
    void playRunsEarlyOnceAndLocksBackOntoTheClock() {
        AnimationState kept = new AnimationState(settings(3), 0L);
        AnimationState played = new AnimationState(settings(3), 0L);
        kept.advance(500L);
        played.advance(500L);
        played.skipToTransition(500L);
        boolean ahead = false;
        for (long now = 500L; now <= 9_000L; now += 50L) {
            kept.advance(now);
            played.advance(now);
            ahead |= kept.frameIndex() != played.frameIndex();
            if (now < 1_600L + Tweens.TAIL_MILLIS) continue;

            assertEquals(kept.frameIndex(), played.frameIndex());
            assertEquals(kept.phase(), played.phase());
            assertEquals(kept.holdProgress(now), played.holdProgress(now), 1.0E-9D);
        }
        assertTrue(ahead);
    }

    @Test
    void barFillsOverTheVisibleHold() {
        AnimationState state = new AnimationState(settings(3), 0L);
        state.advance(879L);
        assertEquals(AnimationState.Phase.HOLDING, state.phase());
        assertTrue(state.holdProgress(879L) > 0.99D);
        state.advance(880L);
        assertEquals(AnimationState.Phase.EXITING, state.phase());
        assertEquals(List.of("p0", "p0", "p0"), state.visibleFrame().lines());
    }
}
