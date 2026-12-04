package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class StaggerScheduleTest {

    private static final long DELAY = 120L;

    private static AnimationSettings tips() {
        AnimationSettings settings = new AnimationSettings("tips");
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionDirection(Direction.UP);
        settings.setTransitionMillis(500L);
        settings.setKeepUnchanged(true);
        settings.setRowDelayMillis(DELAY);
        for (String tip : List.of("a", "b", "c")) {
            settings.frames().add(new Frame(List.of("TIPS", "[Server Hologram]", " ", "tip " + tip,
                    "more " + tip, " "), 6000L));
        }
        return settings;
    }

    private record Sent(long at, AnimationState.Phase phase, float y, int alpha, int duration) {
    }

    private static List<List<Sent>> drive(AnimationSettings settings, long start) {
        AnimationState state = new AnimationState(settings, start);
        Tweens tweens = new Tweens();
        Frame frame = settings.frames().getFirst();
        List<List<Sent>> rows = List.of(new ArrayList<>(), new ArrayList<>());
        Vector3f rest = new Vector3f(0.0F, 0.0F, 0.0F);
        Vector3f away = new Vector3f(0.0F, 1.0F, 0.0F);
        Vector3f from = new Vector3f(0.0F, -1.0F, 0.0F);
        for (long now = start; now <= start + 1_500L; now += 50L) {
            state.advance(now);
            for (int moving = 0; moving < 2; moving++) {
                int index = 3 + moving;
                long delay = DELAY * Stagger.rank(settings, frame, index);
                List<Sent> sent = rows.get(moving);
                long at = now;
                tweens.run("tips#" + index, settings, state, delay, 255, rest, away, from, now,
                        (position, alpha, duration) ->
                                sent.add(new Sent(at, state.phase(), position.getY(), alpha, duration)));
            }
        }
        return rows;
    }

    @Test
    void rowsLeaveAndArriveOneAfterAnotherAndTheOldPageIsGoneFirst() {
        AnimationSettings settings = tips();
        long cycle = 3L * (6000L + 500L + Tweens.TAIL_MILLIS);
        long start = cycle * 10L + 6000L - 300L;
        List<List<Sent>> rows = drive(settings, start);

        long[] exitStart = new long[2];
        long[] hidden = new long[2];
        long[] shown = new long[2];
        for (int moving = 0; moving < 2; moving++) {
            List<Sent> sent = rows.get(moving);
            exitStart[moving] = sent.stream().filter(s -> s.phase() == AnimationState.Phase.EXITING
                    && s.duration() > 0).mapToLong(Sent::at).min().orElse(-1L);
            hidden[moving] = sent.stream().filter(s -> s.phase() == AnimationState.Phase.EXITING
                    && s.alpha() == Fade.hidden(255)).mapToLong(Sent::at).max().orElse(-1L);
            shown[moving] = sent.stream().filter(s -> s.phase() == AnimationState.Phase.ENTERING
                    && s.alpha() > Fade.hidden(255)).mapToLong(Sent::at).min().orElse(-1L);
            assertTrue(exitStart[moving] > 0L && hidden[moving] > 0L && shown[moving] > 0L, sent.toString());
        }
        assertTrue(exitStart[1] - exitStart[0] >= DELAY - 50L, exitStart[0] + " " + exitStart[1]);
        assertTrue(shown[1] - shown[0] >= DELAY - 50L, shown[0] + " " + shown[1]);
        assertTrue(Math.max(hidden[0], hidden[1]) <= Math.min(shown[0], shown[1]),
                List.of(hidden[0], hidden[1], shown[0], shown[1]).toString());
    }
}
