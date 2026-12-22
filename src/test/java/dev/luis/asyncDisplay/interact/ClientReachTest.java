package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.config.Settings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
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

    private static <T> T fake(Class<T> type, UUID uuid) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (self, method, args) -> method.getName().equals("getUniqueId") ? uuid : null));
    }

    @Test
    void onlyAWidenedClientIsGuarded() {
        Settings settings = new Settings(new YamlConfiguration());
        ClientReach reach = new ClientReach(null, () -> settings, uuid -> false);
        UUID uuid = UUID.randomUUID();
        PlayerInteractEntityEvent event = new PlayerInteractEntityEvent(fake(Player.class, uuid),
                fake(Entity.class, UUID.randomUUID()));
        reach.onInteract(event);
        assertFalse(event.isCancelled());
        assertFalse(reach.guarded(uuid));
        reach.flip(uuid, true);
        assertTrue(reach.guarded(uuid));
        reach.flip(uuid, false);
        assertTrue(reach.guarded(uuid));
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
