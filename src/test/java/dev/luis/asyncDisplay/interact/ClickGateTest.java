package dev.luis.asyncDisplay.interact;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClickGateTest {

    private final ClickGate gate = new ClickGate(() -> 20L);
    private final ClickGate uses = new ClickGate(() -> 20L);
    private final UUID player = UUID.randomUUID();

    @Test
    void aSwingNeverCountsBesideAClickThatStillWaits() throws InterruptedException {
        long since = gate.hold(player, true);
        Thread.sleep(60L);
        assertFalse(ClickPackets.swingCounts(gate, uses, player));
        assertFalse(gate.recent(player, false));
        gate.release(player, true, since);
        assertTrue(ClickPackets.swingCounts(gate, uses, player));
    }

    @Test
    void aSecondClickCountsWhileTheFirstStillWaits() throws InterruptedException {
        long first = gate.hold(player, true);
        assertTrue(gate.repeated(player, true));
        Thread.sleep(60L);
        assertFalse(gate.repeated(player, true));
        long second = gate.hold(player, true);
        Thread.sleep(60L);
        gate.release(player, true, first);
        assertFalse(ClickPackets.swingCounts(gate, uses, player));
        gate.release(player, true, second);
        assertTrue(ClickPackets.swingCounts(gate, uses, player));
    }
}
