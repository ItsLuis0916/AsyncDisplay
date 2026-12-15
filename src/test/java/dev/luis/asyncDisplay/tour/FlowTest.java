package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowTest {

    private static Flow flow(int stations) {
        return new Flow(stations, 0, index -> 1000, index -> 2000, 500);
    }

    @Test
    void walksThroughEveryStationAndFinishes() {
        Flow flow = flow(2);
        assertEquals(Flow.FLIGHT, flow.take());
        flow.tick(1000, 1, true);
        assertEquals(Flow.HOLDING, flow.take());
        assertEquals(0, flow.target());
        flow.tick(2000, 1, true);
        assertEquals(Flow.FLIGHT, flow.take());
        assertEquals(1, flow.target());
        flow.tick(1000, 1, true);
        flow.take();
        flow.tick(2000, 1, true);
        flow.take();
        assertTrue(flow.outro());
        flow.tick(1000, 1, true);
        assertEquals(Flow.FINISHED, flow.take());
        assertEquals(Flow.Phase.DONE, flow.phase());
    }

    @Test
    void holdWaitsForTheNarration() {
        Flow flow = flow(1);
        flow.take();
        flow.tick(1000, 1, true);
        flow.take();
        flow.tick(5000, 1, false);
        assertEquals(Flow.Phase.HOLD, flow.phase());
        flow.tick(1, 1, true);
        assertEquals(Flow.Phase.FLY, flow.phase());
    }

    @Test
    void nextAndPreviousStayInBounds() {
        Flow flow = flow(3);
        flow.take();
        flow.previous();
        assertEquals(0, flow.target());
        flow.next();
        flow.next();
        flow.next();
        assertEquals(3, flow.target());
        assertTrue(flow.outro());
        flow.next();
        assertEquals(3, flow.target());
        flow.previous();
        assertEquals(2, flow.target());
        flow.tick(1000, 1, true);
        flow.previous();
        assertEquals(1, flow.target());
    }

    @Test
    void previousOnTheFirstHoldReplaysIt() {
        Flow flow = flow(2);
        flow.take();
        flow.tick(1000, 1, true);
        flow.take();
        flow.tick(500, 1, true);
        flow.previous();
        assertEquals(Flow.RETELL, flow.take());
        assertEquals(0, flow.target());
        assertEquals(0.0D, flow.held());
    }

    @Test
    void keysMarkAJumpButTheClockDoesNot() {
        Flow flow = flow(3);
        assertEquals(Flow.FLIGHT, flow.take());
        flow.tick(1000, 1, true);
        flow.take();
        flow.tick(2000, 1, true);
        assertEquals(Flow.FLIGHT, flow.take());
        flow.next();
        assertEquals(Flow.FLIGHT | Flow.JUMPED, flow.take());
        flow.previous();
        assertEquals(Flow.FLIGHT | Flow.JUMPED, flow.take());
    }

    @Test
    void theCameraEyeLooksAheadOnTheFlightPath() {
        Flow flow = flow(1);
        flow.take();
        flow.tick(400, 1, true);
        assertEquals(0.4D, flow.progress(), 1.0E-9D);
        assertEquals(0.7D, flow.progressAhead(300), 1.0E-9D);
        assertEquals(1.0D, flow.progressAhead(5000), 1.0E-9D);
        flow.tick(600, 1, true);
        assertEquals(1.0D, flow.progressAhead(300), 1.0E-9D);
    }

    @Test
    void theTextRunsWhileTheGuideWalksAndTheStationOnlyWaitsForTheRest() {
        Flow flow = new Flow(1, 0, index -> 4000, index -> 1500, 500);
        Narrator narrator = new Narrator(java.util.List.of("Twenty five characters.."), 40, 700);
        flow.take();
        double millis = 0.0D;
        while (flow.phase() == Flow.Phase.FLY) {
            flow.tick(50, 1, narrator.done());
            narrator.tick(50, 1);
            millis += 50;
        }
        assertTrue(narrator.done());
        assertEquals(4000.0D, millis, 50.0D);
        assertEquals(Flow.HOLDING, flow.take());
        flow.tick(1499, 1, narrator.done());
        assertEquals(Flow.Phase.HOLD, flow.phase());
        flow.tick(1, 1, narrator.done());
        assertEquals(Flow.Phase.FLY, flow.phase());
    }

    @Test
    void aLongTextMakesTheStationWaitOnlyForTheRest() {
        Flow flow = new Flow(1, 0, index -> 1000, index -> 500, 500);
        Narrator narrator = new Narrator(java.util.List.of("x".repeat(100)), 40, 0);
        flow.take();
        for (int i = 0; i < 20; i++) {
            flow.tick(50, 1, narrator.done());
            narrator.tick(50, 1);
        }
        assertEquals(Flow.Phase.HOLD, flow.phase());
        double waited = 0.0D;
        while (flow.phase() == Flow.Phase.HOLD) {
            flow.tick(50, 1, narrator.done());
            narrator.tick(50, 1);
            waited += 50;
        }
        assertEquals(3000.0D, waited, 100.0D);
    }

    @Test
    void pauseFreezesAndFastShortens() {
        Flow flow = flow(1);
        flow.take();
        assertTrue(flow.togglePause());
        flow.tick(5000, 1, true);
        assertEquals(0.0D, flow.progress());
        assertFalse(flow.togglePause());
        flow.tick(400, 3, true);
        assertEquals(1.0D, flow.progress(), 0.21D);
        flow.tick(1, 3, true);
        assertEquals(Flow.Phase.HOLD, flow.phase());
    }

    @Test
    void exitFliesHomeOnceAndFastFromAnywhere() {
        Flow flow = flow(3);
        flow.take();
        flow.tick(1000, 1, true);
        flow.take();
        flow.exit();
        assertEquals(Flow.FLIGHT, flow.take());
        assertTrue(flow.outro());
        flow.exit();
        assertEquals(0, flow.take());
        flow.tick(499, 1, true);
        assertEquals(0, flow.take());
        flow.tick(1, 1, true);
        assertEquals(Flow.FINISHED, flow.take());
    }

    @Test
    void exitWorksWhilePaused() {
        Flow flow = flow(2);
        flow.take();
        flow.tick(1000, 1, true);
        flow.take();
        assertTrue(flow.togglePause());
        flow.exit();
        assertFalse(flow.paused());
        flow.tick(500, 1, true);
        assertEquals(Flow.FLIGHT | Flow.FINISHED, flow.take());
    }

    @Test
    void emptyTourGoesStraightHome() {
        Flow flow = flow(0);
        assertTrue(flow.outro());
        flow.tick(1000, 1, true);
        assertEquals(Flow.FLIGHT | Flow.FINISHED, flow.take());
    }

    @Test
    void zeroLengthFlightsAreInstant() {
        Flow flow = new Flow(1, 0, index -> 0, index -> 0, 0);
        flow.take();
        flow.tick(0, 1, true);
        assertEquals(Flow.HOLDING, flow.take());
        flow.tick(0, 1, true);
        assertEquals(Flow.FLIGHT, flow.take());
    }
}
