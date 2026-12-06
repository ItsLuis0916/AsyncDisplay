package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.render.HologramEngine;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.function.Supplier;

public final class InteractListener implements Listener {

    private final InteractionManager interactions;
    private final EditorMode editor;
    private final Supplier<HologramEngine> engine;

    private final ClickGate gate;

    public InteractListener(InteractionManager interactions, EditorMode editor, Supplier<HologramEngine> engine,
                            ClickGate gate) {
        this.gate = gate;
        this.engine = engine;
        this.interactions = interactions;
        this.editor = editor;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND
                && !event.getPlayer().getInventory().getItemInMainHand().getType().isAir()) return;
        if (editor.active(event.getPlayer().getUniqueId())) return;

        Action action = event.getAction();
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!left && !right) return;

        if (gate.recent(event.getPlayer().getUniqueId(), left)) {
            event.setCancelled(true);
            return;
        }
        if (interactions.click(event.getPlayer(), left) || engine.get().click(event.getPlayer(), left)) {
            event.setCancelled(true);
            return;
        }
        if (engine.get().aim(event.getPlayer(), left)) {
            gate.mark(event.getPlayer().getUniqueId(), left);
            event.setCancelled(true);
        }
    }
}
