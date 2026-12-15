package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacingTest {

    @Test
    void walkingTakesDistanceOverSpeedButNeverLessThanTheMinimum() {
        assertEquals(4651, Pacing.walkMillis(20.0D, 4.3D, 2500));
        assertEquals(2500, Pacing.walkMillis(3.0D, 4.3D, 2500));
        assertEquals(2500, Pacing.walkMillis(Double.NaN, 4.3D, 2500));
        assertEquals(2500, Pacing.walkMillis(50.0D, 0.0D, 2500));
    }

    @Test
    void theBubbleStaysInsideItsWidthBounds() {
        assertEquals(160, Pacing.bubbleWidth(10, 5.6D, 160, 420));
        assertEquals(420, Pacing.bubbleWidth(400, 5.6D, 160, 420));
        int mid = Pacing.bubbleWidth(70, 5.6D, 160, 420);
        assertTrue(mid > 160 && mid < 420);
        assertEquals(160, Pacing.bubbleWidth(400, 5.6D, 160, 100));
    }

    @Test
    void wrapBreaksAtWordsOnceTheLineIsFullAndKeepsTags() {
        assertEquals("Hello there", Pacing.wrap("Hello there", 160));
        assertEquals("aaaaa aaaaa\naaaaa", Pacing.wrap("aaaaa aaaaa aaaaa", 70));
        assertEquals("aaaaa\naaaaa\naaaaa", Pacing.wrap("aaaaa aaaaa aaaaa", 40));
        assertEquals("<red>aaaaa\naaaaa</red>", Pacing.wrap("<red>aaaaa aaaaa</red>", 40));
        assertEquals("one\ntwo", Pacing.wrap("one\ntwo", 160));
        assertEquals(3, Pacing.lines("a\nb\nc"));
        assertEquals(1, Pacing.lines(""));
    }

    @Test
    void theGuideWalksThroughTheViaPointsAtConstantSpeed() {
        Station station = new Station("s", new Station.Spot(0, 0, 0, 0, 0), new Station.Spot(10, 0, 10, 0, 0),
                java.util.List.of(new Station.Spot(10, 0, 0, 0, 0)), java.util.List.of(), java.util.List.of(),
                java.util.List.of(), "", "",
                java.util.List.of(), null, 1000, 1000);
        double[][] route = Pacing.route(0, 0, 0, station);
        assertEquals(3, route.length);
        assertEquals(20.0D, Pacing.length(route), 1.0E-9D);
        assertEquals(5.0D, Pacing.along(route, 20.0D, 0.25D)[0], 1.0E-9D);
        double[] corner = Pacing.along(route, 20.0D, 0.5D);
        assertEquals(10.0D, corner[0], 1.0E-9D);
        assertEquals(0.0D, corner[2], 1.0E-9D);
        assertEquals(5.0D, Pacing.along(route, 20.0D, 0.75D)[2], 1.0E-9D);
        assertEquals(10.0D, Pacing.along(route, 20.0D, 2.0D)[2], 1.0E-9D);
    }
}
