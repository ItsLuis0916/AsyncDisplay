package dev.luis.asyncDisplay.tour;

import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TourClickTest {

    @Test
    void everyClickOfASpectatorClientCounts() {
        assertTrue(TourManager.clicked(PacketType.Play.Client.SPECTATE_ENTITY));
        assertTrue(TourManager.clicked(PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT));
        assertTrue(TourManager.clicked(PacketType.Play.Client.INTERACT_ENTITY));
        assertTrue(TourManager.clicked(PacketType.Play.Client.ANIMATION));
        assertTrue(TourManager.clicked(PacketType.Play.Client.USE_ITEM));
        assertFalse(TourManager.clicked(PacketType.Play.Client.PLAYER_FLYING));
    }
}
