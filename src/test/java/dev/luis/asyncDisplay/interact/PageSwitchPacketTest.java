package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.Fade;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageSwitchPacketTest {

    private record Sent(long at, int page, float x, int shade, int duration, boolean unseen) {
    }

    private static List<Sent> drive(long... jitter) {
        InteractSettings interact = new InteractSettings();
        ViewerSession session = new ViewerSession();
        List<Sent> sent = new ArrayList<>();
        PageSwitch.begin(session, interact, 1, 0L);
        for (int tick = 0; tick < 30; tick++) {
            long now = tick * 50L + (jitter.length == 0 ? 0L : jitter[tick % jitter.length]);
            PageSwitch.advance(session, List.of(0), now);
            if (session.phase() == ViewerSession.Switch.NONE) continue;
            PageSwitch.run(session, interact, 0, 0L, 255, new Vector3f(0.0F, 0.0F, 0.0F), 0.8F, now,
                    (position, alpha, duration, unseen) -> sent.add(new Sent(now, session.page(), position.getX(),
                            Fade.stream(alpha, 255), duration, unseen)));
        }
        assertEquals(ViewerSession.Switch.NONE, session.phase());
        return sent;
    }

    @Test
    void oneTargetPerLegAndTextSwapsUnseen() {
        for (long[] jitter : new long[][]{{}, {0L, 14L, -9L, 6L, -12L}}) {
            List<Sent> sent = drive(jitter);
            assertEquals(4, sent.size(), sent.toString());
            Sent exit = sent.get(0);
            Sent swap = sent.get(1);
            Sent placed = sent.get(2);
            Sent enter = sent.get(3);

            assertEquals(0, exit.page());
            assertEquals(0.8F, exit.x());
            assertEquals(128, exit.shade());
            assertEquals(3, exit.duration());

            assertEquals(1, swap.page());
            assertTrue(swap.unseen());
            assertTrue(swap.at() - exit.at() >= 125L, sent.toString());

            assertEquals(-0.8F, placed.x());
            assertEquals(128, placed.shade());
            assertEquals(0, placed.duration());

            assertEquals(0.0F, enter.x());
            assertEquals(255, enter.shade());
            assertEquals(3, enter.duration());
            assertTrue(enter.at() - placed.at() >= 75L, sent.toString());
        }
    }
}
