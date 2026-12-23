package dev.luis.asyncDisplay.editor;

import com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent;
import dev.luis.asyncDisplay.interact.ClickGate;
import io.papermc.paper.event.player.PlayerPickItemEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class EditorGuard implements Listener {

    private final EditorMode mode;
    private final ClickGate gate;
    private final Capture capture;

    public EditorGuard(EditorMode mode, ClickGate gate, Capture capture) {
        this.mode = mode;
        this.gate = gate;
        this.capture = capture;
    }

    private boolean editing(HumanEntity player) {
        return mode.active(player.getUniqueId());
    }

    private void deny(HumanEntity player, Cancellable event) {
        if (editing(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL) return;
        Player player = event.getPlayer();
        if (!editing(player)) {
            if (!mode.tools().is(event.getItem())) return;
            event.setCancelled(true);
            mode.tools().scrub(player);
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        boolean right = event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK;
        if (!right && gate.recent(player.getUniqueId(), false)) return;
        if (!gate.recent(player.getUniqueId(), !right)) mode.click(player, right);
    }

    private void entityClick(Player player, boolean right) {
        if (gate.recent(player.getUniqueId(), !right)) return;
        gate.mark(player.getUniqueId(), !right);
        mode.click(player, right);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntity(PlayerInteractEntityEvent event) {
        if (!editing(event.getPlayer())) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) entityClick(event.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (!editing(event.getPlayer())) return;
        event.setCancelled(true);
        entityClick(event.getPlayer(), false);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) deny(player, event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHanging(HangingBreakByEntityEvent event) {
        if (event.getRemover() instanceof Player player) deny(player, event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onConsume(PlayerItemConsumeEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickBlock(PlayerPickItemEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRecipe(PlayerRecipeBookClickEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onArrow(PlayerPickupArrowEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        deny(event.getWhoClicked(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (editing(player)) {
            event.setCancelled(true);
            return;
        }
        boolean found = false;
        if (mode.tools().is(event.getCurrentItem())) {
            event.setCurrentItem(null);
            found = true;
        }
        if (mode.tools().is(event.getCursor())) {
            event.getView().setCursor(null);
            found = true;
        }
        if (event.getHotbarButton() >= 0
                && mode.tools().is(player.getInventory().getItem(event.getHotbarButton()))) {
            player.getInventory().setItem(event.getHotbarButton(), null);
            found = true;
        }
        if (found) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (editing(player)) {
            event.setCancelled(true);
            gate.mark(player.getUniqueId(), true);
            if (mode.grabber().grabbed(player) != null) {
                mode.grabber().cancel(player);
                mode.released(player);
            }
        } else if (mode.tools().is(event.getItemDrop().getItemStack())) {
            event.getItemDrop().remove();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent event) {
        if (mode.tools().is(event.getItem().getItemStack())) {
            event.setCancelled(true);
            event.getItem().remove();
        } else if (event.getEntity() instanceof Player player) {
            deny(player, event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSpawn(ItemSpawnEvent event) {
        if (mode.tools().is(event.getEntity().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!editing(player)) {
            if (!mode.tools().is(event.getMainHandItem()) && !mode.tools().is(event.getOffHandItem())) return;
            event.setCancelled(true);
            mode.tools().scrub(player);
            return;
        }
        event.setCancelled(true);
        if (mode.grabber().grabbed(player) != null) {
            mode.grabber().toggleSnap(player);
        } else if (player.isSneaking()
                && mode.tools().tool(player.getInventory().getItemInMainHand()) == EditorTool.CREATE) {
            capture.aimed(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (editing(player)) mode.grabber().scroll(event);
        else if (mode.tools().is(player.getInventory().getItem(event.getNewSlot()))) {
            player.getInventory().setItem(event.getNewSlot(), null);
        }
    }
}
