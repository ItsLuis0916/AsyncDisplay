package dev.luis.asyncDisplay.interact;

import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientReachTest {

    @Test
    void reachSwitchesOnlyOnChange() {
        ClientReach reach = new ClientReach(null, () -> null, uuid -> false);
        UUID player = UUID.randomUUID();
        assertFalse(reach.flip(player, false));
        assertTrue(reach.flip(player, true));
        assertFalse(reach.flip(player, true));
        assertTrue(reach.flip(player, false));
        assertFalse(reach.flip(player, false));
        assertTrue(reach.flip(player, true));
    }

    @Test
    void realEntitiesKeepTheServerReach() {
        BoundingBox five = new BoundingBox(-0.3D, 0.0D, 4.7D, 0.3D, 1.95D, 5.3D);
        BoundingBox three = new BoundingBox(-0.3D, 0.0D, 2.7D, 0.3D, 1.95D, 3.3D);
        assertTrue(ClientReach.beyond(0.0D, 1.62D, 0.0D, five, 3.0D + 1.0D));
        assertFalse(ClientReach.beyond(0.0D, 1.62D, 0.0D, three, 3.0D + 1.0D));
        assertFalse(ClientReach.beyond(0.0D, 1.62D, 0.0D, five, 5.0D + 1.0D));
    }

    @Test
    void swingAfterAnEntityHitDoesNotCountTwice() {
        ClickGate gate = new ClickGate(() -> 100L);
        ClickGate uses = new ClickGate(() -> 100L);
        UUID player = UUID.randomUUID();
        assertTrue(ClickPackets.swingCounts(gate, uses, player));
        gate.mark(player, true);
        assertFalse(ClickPackets.swingCounts(gate, uses, player));
        gate.forget(player);
        gate.mark(player, false);
        uses.mark(player, false);
        assertFalse(ClickPackets.swingCounts(gate, uses, player));
        gate.forget(player);
        assertFalse(ClickPackets.swingCounts(gate, uses, player));
        uses.forget(player);
        assertTrue(ClickPackets.swingCounts(gate, uses, player));
    }
}
