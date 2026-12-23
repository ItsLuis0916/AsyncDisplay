package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import dev.luis.asyncDisplay.render.EntityIds;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwingSourceTest {

    private static <T> T stub(Class<T> type, UUID uuid) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (self, method, args) -> method.getName().equals("getUniqueId") ? uuid : null));
    }

    @Test
    void aSwingAtARealEntityDoesNotReachBehindIt() {
        int ours = EntityIds.next();
        assertTrue(ClickPackets.spends(true, 42, null, false));
        assertFalse(ClickPackets.spends(true, 42, null, true));
        assertFalse(ClickPackets.spends(true, ours, "shop", false));
        assertFalse(ClickPackets.spends(true, ours, null, false));
        assertTrue(ClickPackets.spends(false, ours, "shop", true));
    }

    @Test
    void usingAnItemOnARealEntityDoesNotReachBehindIt() {
        Player player = stub(Player.class, UUID.randomUUID());
        Entity mob = stub(Entity.class, UUID.randomUUID());
        InteractListener listener = new InteractListener(null, () -> null, null, new ClickGate(() -> 1000L), uuid -> false);
        listener.onUsedEntity(new PlayerInteractEntityEvent(player, mob, EquipmentSlot.HAND));

        assertDoesNotThrow(() -> listener.onInteract(
                new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, null, null, BlockFace.SELF)));
        assertThrows(NullPointerException.class, () -> listener.onInteract(
                new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, null, null, BlockFace.SELF)));
    }

    @Test
    void aSpearThatHitsSomebodyDoesNotReachBehindThem() {
        ClickGate uses = new ClickGate(() -> 1000L);
        Player player = stub(Player.class, UUID.randomUUID());
        InteractListener listener = new InteractListener(null, () -> null, null, uses, uuid -> false);
        assertTrue(ClickPackets.swingCounts(new ClickGate(() -> 1000L), uses, player.getUniqueId()));
        listener.onHit(new PrePlayerAttackEntityEvent(player, stub(Entity.class, UUID.randomUUID()), true));
        assertFalse(ClickPackets.swingCounts(new ClickGate(() -> 1000L), uses, player.getUniqueId()));
        assertDoesNotThrow(() -> listener.onInteract(
                new PlayerInteractEvent(player, Action.LEFT_CLICK_AIR, null, null, BlockFace.SELF)));
    }

    @Test
    void theArmSwingAfterARightClickIsNoLeftClick() throws InterruptedException {
        ClickGate gate = new ClickGate(() -> 20L);
        Player player = stub(Player.class, UUID.randomUUID());
        InteractListener listener = new InteractListener(null, () -> null, gate, new ClickGate(() -> 20L), uuid -> false);
        PlayerInteractEvent air = new PlayerInteractEvent(player, Action.LEFT_CLICK_AIR, null, null, BlockFace.SELF);
        PlayerInteractEvent block = new PlayerInteractEvent(player, Action.LEFT_CLICK_BLOCK, null, null, BlockFace.SELF);
        long since = gate.hold(player.getUniqueId(), false);
        Thread.sleep(60L);
        assertDoesNotThrow(() -> listener.onInteract(air));
        assertDoesNotThrow(() -> listener.onInteract(block));
        gate.release(player.getUniqueId(), false, since);
        assertThrows(NullPointerException.class, () -> listener.onInteract(air));
    }

    @Test
    void droppingAnItemIsNoLeftClick() {
        assertTrue(ClickPackets.drops(DiggingAction.DROP_ITEM));
        assertTrue(ClickPackets.drops(DiggingAction.DROP_ITEM_STACK));
        assertFalse(ClickPackets.drops(DiggingAction.START_DIGGING));

        Player player = stub(Player.class, UUID.randomUUID());
        InteractListener listener = new InteractListener(null, null, null, new ClickGate(() -> 1000L), uuid -> false);
        listener.onDrop(new PlayerDropItemEvent(player, stub(Item.class, UUID.randomUUID())));

        assertDoesNotThrow(() -> listener.onInteract(
                new PlayerInteractEvent(player, Action.LEFT_CLICK_AIR, null, null, BlockFace.SELF)));
        assertThrows(NullPointerException.class, () -> listener.onInteract(
                new PlayerInteractEvent(player, Action.LEFT_CLICK_BLOCK, null, null, BlockFace.SELF)));
    }
}
