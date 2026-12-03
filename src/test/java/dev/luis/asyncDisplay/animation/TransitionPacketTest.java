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

    private static List<Sent> slides(List<Sent> sent) {
        return moves(sent).stream().filter(packet -> packet.alpha() >= Fade.SIGN_SPLIT).toList();
    }

    @Test
    void everyLegIsOneSlideAndTheFadeFinishesUnderTheSignBorder() {
        for (long[] jitter : new long[][]{{}, {0L, 14L, -9L, 6L, -12L}}) {
            List<Sent> moves = moves(drive(settings(), 0L, jitter));
            assertEquals(8, moves.size(), moves.toString());
            for (int i = 0; i < moves.size(); i += 4) {
                Sent exit = moves.get(i);
                Sent fadeOut = moves.get(i + 1);
                Sent fadeIn = moves.get(i + 2);
                Sent enter = moves.get(i + 3);
                assertEquals(1.0F, exit.y());
                assertEquals(128, exit.alpha());
                assertEquals(4, exit.duration());
                assertEquals(1.0F, fadeOut.y());
                assertEquals(Fade.FAINTEST, fadeOut.alpha());
                assertEquals(-1.0F, fadeIn.y());
                assertEquals(Fade.SIGN_SPLIT - 1, fadeIn.alpha());
                assertEquals(0.0F, enter.y());
                assertEquals(255, enter.alpha());
                assertEquals(4, enter.duration());
            }
        }
    }

    @Test
    void noInterpolationEverCrossesTheSignedByteBorder() {
        for (long[] jitter : new long[][]{{}, {0L, 14L, -9L, 6L, -12L}}) {
            List<Sent> sent = drive(settings(), 0L, jitter);
            for (int i = 1; i < sent.size(); i++) {
                Sent before = sent.get(i - 1);
                Sent now = sent.get(i);
                boolean crossed = before.alpha() >= Fade.SIGN_SPLIT != now.alpha() >= Fade.SIGN_SPLIT;
                if (!crossed) continue;
                assertEquals(0, now.duration(), sent.toString());
                Sent next = sent.get(i + 1);
                assertTrue(next.at() - now.at() >= Tweens.GAP_TICKS * 50L - 25L, sent.toString());
            }
        }
    }

    @Test
    void oldTextIsGoneBeforeTheNewOneShows() {
        List<Sent> sent = drive(settings(), 0L);
        int exits = 0;
        for (int i = 0; i < sent.size(); i++) {
            Sent packet = sent.get(i);
            if (packet.phase() != AnimationState.Phase.EXITING || packet.alpha() != Fade.hidden(255)) continue;
            exits++;
            Sent next = sent.get(i + 1);
            assertEquals(AnimationState.Phase.ENTERING, next.phase(), sent.toString());
            assertEquals(Fade.hidden(255), next.alpha(), sent.toString());
            assertEquals(-1.0F, next.y());
        }
        assertEquals(2, exits, sent.toString());
    }


    @Test
    void newTextStartsInvisibleAndSlidesOnlyAfterTheBorderSnap() {
        List<Sent> sent = drive(settings(), 0L);
        List<Sent> snaps = sent.stream().filter(packet -> packet.duration() == 0).toList();
        Sent swap = snaps.stream().filter(packet -> packet.y() == -1.0F).findFirst().orElseThrow();
        Sent placed = snaps.get(snaps.indexOf(swap) + 1);
        Sent target = sent.get(sent.indexOf(placed) + 1);

        assertEquals(4, swap.alpha());
        assertEquals(-1.0F, placed.y());
        assertEquals(Fade.FAINTEST, placed.alpha());
        assertTrue(placed.at() > swap.at());
        assertTrue(target.at() - placed.at() >= 100L, sent.toString());
        Sent border = snaps.get(snaps.indexOf(placed) + 1);
        assertEquals(Fade.SIGN_SPLIT, border.alpha());
        assertEquals(-1.0F, border.y());
        Sent slide = sent.get(sent.indexOf(border) + 1);
        assertEquals(0.0F, slide.y());
        assertTrue(slide.at() - border.at() >= Tweens.GAP_TICKS * 50L - 25L, sent.toString());
    }

    @Test
    void staggeredRowsStillGetOneTargetPerLeg() {
        AnimationSettings settings = settings();
        settings.setPerLine(true);
        settings.setRowDelayMillis(120L);
        List<Sent> slides = slides(drive(settings, 120L));
        assertTrue(slides.getFirst().at() >= 1_095L, slides.toString());
        assertEquals(4, slides.getFirst().duration());
        assertEquals(1.0F, slides.get(0).y());
        assertEquals(0.0F, slides.get(1).y());
    }

    @Test
    void onlyOvershootingEasingNeedsKeyframes() {
        AnimationSettings settings = settings();
        settings.setTransitionEasing(Easing.EASE_OUT_BACK);
        List<Sent> slides = slides(drive(settings, 0L));
        assertEquals(8, slides.size(), slides.toString());
        assertEquals(2, slides.getFirst().duration());
    }

    @Test
    void aShorterFadeAddsOneKeyframe() {
        AnimationSettings settings = settings();
        settings.setFadePortion(0.5D);
        List<Sent> slides = slides(drive(settings, 0L));
        assertEquals(128, slides.get(0).alpha());
        assertEquals(2, slides.get(0).duration());
        assertEquals(128, slides.get(1).alpha());
        assertEquals(1.0F, slides.get(1).y());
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
