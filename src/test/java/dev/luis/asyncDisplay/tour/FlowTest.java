package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void theStationWaitsUntilTheTextIsClickedAway() {
        Flow flow = new Flow(1, 0, index -> 1000, index -> 500, 500);
        Narrator narrator = new Narrator(java.util.List.of("abc"), 40);
        flow.take();
        for (int i = 0; i < 40; i++) {
            flow.tick(50, 1, narrator.done());
            narrator.tick(50, 1);
        }
        assertEquals(Flow.Phase.HOLD, flow.phase());
        assertTrue(narrator.waiting());
        narrator.click();
        assertTrue(narrator.done());
        flow.tick(50, 1, narrator.done());
        assertEquals(Flow.Phase.FLY, flow.phase());
    }

    @Test
    void fastShortens() {
        Flow flow = flow(1);
        flow.take();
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
