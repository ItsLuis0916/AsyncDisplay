package dev.luis.asyncDisplay.interact;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TourInteractTest {

    private static final UUID TOURING = UUID.randomUUID();

    private static <T> T stub(Class<T> type, UUID uuid) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (self, method, args) -> method.getName().equals("getUniqueId") ? uuid : null));
    }

    @Test
    void entitiesAreOutOfReachDuringATour() {
        InteractListener listener = new InteractListener(null, null, null, null, TOURING::equals);
        Player touring = stub(Player.class, TOURING);
        Entity villager = stub(Entity.class, UUID.randomUUID());

        PlayerInteractEntityEvent use = new PlayerInteractEntityEvent(touring, villager, EquipmentSlot.HAND);
        listener.onEntity(use);
        assertTrue(use.isCancelled());

        PlayerInteractAtEntityEvent at = new PlayerInteractAtEntityEvent(touring, villager, new Vector(), EquipmentSlot.HAND);
        listener.onEntityAt(at);
        assertTrue(at.isCancelled());

        PlayerInteractEntityEvent free = new PlayerInteractEntityEvent(
                stub(Player.class, UUID.randomUUID()), villager, EquipmentSlot.HAND);
        listener.onEntity(free);
        assertFalse(free.isCancelled());
    }
}
