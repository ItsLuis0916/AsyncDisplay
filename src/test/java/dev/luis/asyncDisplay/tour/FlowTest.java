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
        assertEquals(Flow.HOLDING, flow.take());
        assertEquals(0, flow.target());
        assertEquals(0.0D, flow.held());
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
