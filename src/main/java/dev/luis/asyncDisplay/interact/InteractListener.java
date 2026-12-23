package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.render.HologramEngine;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class InteractListener implements Listener {

    private final EditorMode editor;
    private final Supplier<HologramEngine> engine;

    private final ClickGate gate;
    private final ClickGate uses;
    private final Predicate<UUID> touring;

    public InteractListener(EditorMode editor, Supplier<HologramEngine> engine,
                            ClickGate gate, ClickGate uses, Predicate<UUID> touring) {
        this.gate = gate;
        this.uses = uses;
        this.touring = touring;
        this.engine = engine;
        this.editor = editor;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntity(PlayerInteractEntityEvent event) {
        if (touring.test(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityAt(PlayerInteractAtEntityEvent event) {
        onEntity(event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        uses.mark(event.getPlayer().getUniqueId(), true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUsedEntity(PlayerInteractEntityEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        HologramEngine current = engine.get();
        if (current == null || !current.menuAimed(uuid)) uses.mark(uuid, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUsedEntityAt(PlayerInteractAtEntityEvent event) {
        onUsedEntity(event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(PrePlayerAttackEntityEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        HologramEngine current = engine.get();
        if (current != null && current.menuAimed(uuid)) return;
        uses.mark(uuid, false);
        uses.mark(uuid, true);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND
                && !event.getPlayer().getInventory().getItemInMainHand().getType().isAir()) return;
        if ((event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_AIR)
                && uses.recent(event.getPlayer().getUniqueId(), true)) return;
        Action action = event.getAction();
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        if (left && ClickPackets.followsUse(gate, uses, event.getPlayer().getUniqueId())) return;
        if (editor.active(event.getPlayer().getUniqueId())) return;
        if (touring.test(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!left && !right) return;

        if (gate.recent(event.getPlayer().getUniqueId(), left)) {
            event.setCancelled(true);
            return;
        }
        if (engine.get().click(event.getPlayer(), left) || engine.get().aim(event.getPlayer(), left)) {
            gate.mark(event.getPlayer().getUniqueId(), left);
            event.setCancelled(true);
        }
    }
}
