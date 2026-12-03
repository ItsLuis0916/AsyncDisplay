package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransitionPacketTest {

    private record Sent(long at, AnimationState.Phase phase, float y, int alpha, int duration) {
    }

    private static final Vector3f REST = new Vector3f(0.0F, 0.0F, 0.0F);
    private static final Vector3f AWAY = new Vector3f(0.0F, 1.0F, 0.0F);
    private static final Vector3f FROM = new Vector3f(0.0F, -1.0F, 0.0F);

    private static AnimationSettings settings() {
        AnimationSettings settings = new AnimationSettings("tips");
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionMillis(400L);
        for (int i = 0; i < 3; i++) settings.frames().add(new Frame(List.of("p" + i), 1000L));
        return settings;
    }

    private static List<Sent> drive(AnimationSettings settings, long delay, long... jitter) {
        AnimationState state = new AnimationState(settings, 0L);
        Tweens tweens = new Tweens();
        List<Sent> sent = new ArrayList<>();
        for (int tick = 0; tick < 76; tick++) {
            long now = tick * 50L + (jitter.length == 0 ? 0L : jitter[tick % jitter.length]);
            state.advance(now);
            tweens.run("tips#0", settings, state, delay, 255, REST, AWAY, FROM, now,
                    (position, alpha, duration) ->
                            sent.add(new Sent(now, state.phase(), position.getY(), alpha, duration)));
        }
        return sent;
    }

    private static List<Sent> moves(List<Sent> sent) {
        return sent.stream().filter(packet -> packet.duration() > 0).toList();
    }

    @Test
    void everyLegIsOneTargetPacket() {
        for (long[] jitter : new long[][]{{}, {0L, 14L, -9L, 6L, -12L}}) {
            List<Sent> moves = moves(drive(settings(), 0L, jitter));
            assertEquals(4, moves.size(), moves.toString());
            for (int i = 0; i < moves.size(); i += 2) {
                Sent exit = moves.get(i);
                Sent enter = moves.get(i + 1);
                assertEquals(1.0F, exit.y());
                assertEquals(128, exit.alpha());
                assertEquals(4, exit.duration());
                assertEquals(0.0F, enter.y());
                assertEquals(255, enter.alpha());
                assertEquals(4, enter.duration());
            }
        }
    }

    @Test
    void textSwapsUnseenAndTheTargetFollowsAClientTickLater() {
        List<Sent> sent = drive(settings(), 0L);
        List<Sent> snaps = sent.stream().filter(packet -> packet.duration() == 0).toList();
        Sent swap = snaps.get(0);
        Sent placed = snaps.get(1);
        Sent target = sent.get(sent.indexOf(placed) + 1);

        assertEquals(-1.0F, swap.y());
        assertEquals(4, swap.alpha());
        assertEquals(-1.0F, placed.y());
        assertEquals(128, placed.alpha());
        assertTrue(placed.at() > swap.at());
        assertTrue(target.at() - placed.at() >= 100L, sent.toString());
    }

    @Test
    void staggeredRowsStillGetOneTargetPerLeg() {
        AnimationSettings settings = settings();
        settings.setPerLine(true);
        settings.setRowDelayMillis(120L);
        List<Sent> moves = moves(drive(settings, 120L));
        assertTrue(moves.getFirst().at() >= 1_095L, moves.toString());
        assertEquals(4, moves.getFirst().duration());
        assertEquals(1.0F, moves.get(0).y());
        assertEquals(0.0F, moves.get(1).y());
    }

    @Test
    void onlyOvershootingEasingNeedsKeyframes() {
        AnimationSettings settings = settings();
        settings.setTransitionEasing(Easing.EASE_OUT_BACK);
        List<Sent> moves = moves(drive(settings, 0L));
        assertEquals(8, moves.size(), moves.toString());
        assertEquals(2, moves.getFirst().duration());
    }

    @Test
    void aShorterFadeAddsOneKeyframe() {
        AnimationSettings settings = settings();
        settings.setFadePortion(0.5D);
        List<Sent> moves = moves(drive(settings, 0L));
        assertEquals(128, moves.get(0).alpha());
        assertEquals(2, moves.get(0).duration());
        assertEquals(128, moves.get(1).alpha());
        assertEquals(1.0F, moves.get(1).y());
    }

    @Test
    void opacityNeverInterpolatesAcrossTheSignedByteBorder() {
        for (int alpha = 1; alpha <= 255; alpha++) {
            assertTrue((byte) Fade.stream(alpha, 255) < 0, "alpha " + alpha);
        }
        for (int alpha = 1; alpha <= 100; alpha++) {
            assertTrue((byte) Fade.stream(alpha, 100) >= 0, "alpha " + alpha);
        }
        assertEquals(255, Fade.stream(255, 255));
        assertEquals(4, Fade.hidden(255));
        assertEquals(26, Fade.low(100));
    }
}
