package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.Fade;
import dev.luis.asyncDisplay.animation.Tweens;

import java.util.List;

final class PageSwitch {

    interface Sink {
        void send(Vector3f position, int alpha, int duration, boolean unseen);
    }

    private static final long EARLY_MILLIS = 25L;

    private PageSwitch() {}

    static void begin(ViewerSession session, InteractSettings interact, int page, long now) {
        if (interact.switchMillis() <= 0L) {
            session.page(page);
            session.phase(ViewerSession.Switch.NONE);
            return;
        }
        session.pendingPage(page);
        if (session.phase() != ViewerSession.Switch.OUT) session.begin(ViewerSession.Switch.OUT);
    }

    static void advance(ViewerSession session, List<Integer> rows, long now) {
        ViewerSession.Switch phase = session.phase();
        if (phase == ViewerSession.Switch.NONE || session.switchStart() < 0L) return;
        for (int row : rows) {
            if (session.tweens().moving(String.valueOf(row), now + EARLY_MILLIS)) return;
        }
        if (phase == ViewerSession.Switch.OUT) {
            session.page(session.pendingPage());
            session.begin(ViewerSession.Switch.IN);
            session.renderedPage(-1);
        } else {
            session.phase(ViewerSession.Switch.NONE);
        }
    }

    static void run(ViewerSession session, InteractSettings interact, int row, long delay, int restAlpha,
                    Vector3f rest, float distance, long now, Sink sink) {
        if (session.switchStart() < 0L) session.switchStart(now);
        boolean entering = session.phase() == ViewerSession.Switch.IN;
        Tweens.Motion motion = new Tweens.Motion(interact.switchMillis(), true, interact.switchMillis(),
                entering ? interact.switchInEasing() : interact.switchOutEasing(), Easing.LINEAR);
        session.tweens().run(String.valueOf(row), session.switchSerial(), false, entering, now - session.switchStart(),
                motion, delay, restAlpha, rest,
                shifted(rest, interact.switchOutSign() * distance),
                shifted(rest, interact.switchInSign() * distance), now,
                (position, alpha, duration) -> sink.send(position, Fade.unstream(alpha, restAlpha), duration,
                        duration == 0 && alpha == Fade.hidden(restAlpha)));
    }

    private static Vector3f shifted(Vector3f rest, double shift) {
        return new Vector3f((float) (rest.x + shift), rest.y, rest.z);
    }
}
