package dev.luis.asyncDisplay.animation;

import com.github.retrooper.packetevents.util.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class BarCenterTest {

    private static final float TEXT_PIXEL = 0.025F;
    private static final float TRACK_PIXELS = 81.0F;

    private static float center(Vector3f at, float xScale) {
        float left = at.x + xScale * (-TRACK_PIXELS / 2.0F * TEXT_PIXEL);
        float right = at.x + xScale * ((TRACK_PIXELS / 2.0F + 1.0F) * TEXT_PIXEL);
        return (left + right) / 2.0F;
    }

    @Test
    void barGrowsFromTheMiddleByDefault() {
        assertSame(BarGrow.BOTH, new BarSettings().grow());
        AnimationSettings settings = new AnimationSettings("tips");
        assertSame(BarGrow.BOTH, settings.bar().grow());
    }

    @Test
    void fillAndTrackShareOneCenterAtEveryFraction() {
        BarSettings bar = new BarSettings();
        float scale = 1.6F;
        float length = (float) bar.length() * scale;
        Vector3f rest = new Vector3f(0.3F, -1.0F, 0.0F);
        float track = center(BoardRenderer.centered(rest, length), length);
        assertEquals(rest.x, track, 1.0E-5F);
        for (float fraction : List.of(0.0001F, 0.1F, 0.25F, 0.5F, 0.9F, 1.0F)) {
            Vector3f fill = BoardRenderer.anchored(rest, fraction, bar, scale);
            assertEquals(track, center(fill, fraction * length), 1.0E-5F, "fraction " + fraction);
        }
    }

    @Test
    void interpolatedFillStaysCentered() {
        BarSettings bar = new BarSettings();
        float scale = 1.6F;
        float length = (float) bar.length() * scale;
        Vector3f rest = new Vector3f(0.0F, 0.0F, 0.0F);
        Vector3f from = BoardRenderer.anchored(rest, 0.0F, bar, scale);
        Vector3f to = BoardRenderer.anchored(rest, 1.0F, bar, scale);
        for (int step = 0; step <= 10; step++) {
            float t = step / 10.0F;
            float x = from.x + (to.x - from.x) * t;
            assertEquals(0.0F, center(new Vector3f(x, 0.0F, 0.0F), t * length), 1.0E-5F);
        }
    }
}
