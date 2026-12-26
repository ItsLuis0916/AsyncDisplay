package dev.luis.asyncDisplay.tour;

import dev.luis.asyncDisplay.dialog.TourPage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TourPageTest {

    private static final Station BASE = new Station("Hub", new Station.Spot(1, 2, 3, 4, 5), null, List.of(), List.of(),
            List.of("old"), List.of("block.bell.use 1 1"), List.of("c"), null, 3000, 5000);

    @Test
    void formValuesBecomeTheStation() {
        Station next = TourPage.apply(BASE, " New name ", "one\nmore\n---\n\ntwo \r\n", "a.b 1 1\nc.d", "2.5", "0");
        assertEquals("New name", next.name());
        assertEquals(List.of("one\nmore", "two"), next.text());
        assertEquals("one\nmore\n---\ntwo", TourPage.pages(next.text()));
        assertEquals(List.of("a.b 1 1", "c.d"), next.sounds());
        assertEquals(2500, next.flyMillis());
        assertEquals(0, next.holdMillis());
        assertEquals(BASE.camera(), next.camera());
    }

    @Test
    void channelsAreEditableAndOffWhenEmpty() {
        Station next = TourPage.apply(BASE, "", "x", "", "l1\n\nl2", "off", "3", "1");
        assertEquals(List.of("l1", "l2"), next.chat());
        assertEquals("", next.voice());
        assertNull(TourPage.apply(BASE, "", "x", "", "c", "default", "3", "1").voice());
        assertEquals("block.bell.use 1 1",
                TourPage.apply(BASE, "", "x", "", "c", "block.bell.use 1 1", "3", "1").voice());
        assertEquals("default", TourPage.voiceText(null));
        assertEquals("off", TourPage.voiceText(""));
    }

    @Test
    void aMovedOrDeletedStationIsNoLongerTheShownOne() {
        TourConfig tour = TourConfig.empty().add(BASE).add(BASE.named("Shop"));
        assertTrue(TourPage.same(tour, 0, BASE));
        assertFalse(TourPage.same(tour.move(0, 1), 0, BASE));
        assertFalse(TourPage.same(tour.remove(0), 0, BASE));
        assertFalse(TourPage.same(tour, 2, BASE));
    }

    @Test
    void walkSpeedOnlyTakesSensibleValues() {
        assertEquals(6.5D, TourPage.walk(TourConfig.empty(), "6.5").walkSpeed());
        assertEquals(TourConfig.DEFAULT_WALK, TourPage.walk(TourConfig.empty(), "0").walkSpeed());
        assertEquals(TourConfig.DEFAULT_WALK, TourPage.walk(TourConfig.empty(), "fast").walkSpeed());
    }

    @Test
    void badNumbersKeepTheOldTimes() {
        Station next = TourPage.apply(BASE, "", "x", "", "abc", "-4");
        assertEquals("Hub", next.name());
        assertEquals(3000, next.flyMillis());
        assertEquals(5000, next.holdMillis());
        assertTrue(next.sounds().isEmpty());
    }

    @Test
    void secondsRoundTrip() {
        assertEquals("3", TourPage.seconds(3000));
        assertEquals("2.5", TourPage.seconds(2500));
        assertEquals("0.25", TourPage.seconds(250));
        assertEquals("2.25", TourPage.seconds(2250));
        assertEquals("0", TourPage.seconds(0));
        assertEquals(2500, TourPage.millis("2,5"));
        assertNull(TourPage.millis("nope"));
        assertNull(TourPage.millis(null));
    }

    @Test
    void settingsKeepWhatTheFormLeavesOut() {
        TourConfig base = TourConfig.empty().with(false, true, 60, "world");
        TourConfig next = TourPage.settings(base, true, null, "5", " spawn ");
        assertTrue(next.enabled());
        assertTrue(next.onFirstJoin());
        assertEquals(100, next.joinDelayTicks());
        assertEquals("spawn", next.world());
        assertEquals(60, TourPage.settings(base, null, null, "x", null).joinDelayTicks());
    }

    @Test
    void pickedSoundReplacesTheFirstLine() {
        assertEquals("ui.button.click 1 1\nsecond", TourPage.withFirst(List.of("a", "second"), "ui.button.click 1 1"));
        assertEquals("ui.button.click", TourPage.withFirst(List.of(), "ui.button.click"));
        assertEquals("a\nb", TourPage.withFirst(List.of("a", "b"), " "));
        assertEquals("a", TourPage.firstCue("a\nb"));
        assertEquals("", TourPage.firstCue(""));
    }

    @Test
    void aNewStationStandsInFrontOfThePlayer() {
        Station fresh = TourPage.fresh("n", 10, 5, 10, 0.0F, 7.0F, 3.0D);
        assertEquals(new Station.Spot(10, 5, 10, 0, 7), fresh.camera());
        assertEquals(13.0D, fresh.npc().z(), 1.0E-6D);
        assertEquals(3.0D, fresh.npc().y());
        assertEquals(180.0F, fresh.npc().yaw());
        assertEquals(TourConfig.DEFAULT_HOLD, fresh.holdMillis());
    }
}
