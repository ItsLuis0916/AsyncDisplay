package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.Wand;
import dev.luis.asyncDisplay.render.HologramEngine;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.function.Supplier;

public final class ClickPackets extends PacketListenerAbstract {

    private final Plugin plugin;
    private final Supplier<HologramEngine> engine;
    private final Wand wand;
    private final ClickGate gate;

    public ClickPackets(Plugin plugin, Supplier<HologramEngine> engine, Wand wand, ClickGate gate) {
        this.plugin = plugin;
        this.engine = engine;
        this.wand = wand;
        this.gate = gate;
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        int id;
        boolean left = true;
        boolean offHand = false;
        if (event.getPacketType() == PacketType.Play.Client.ATTACK) {
            id = new WrapperPlayClientAttack(event).getEntityId();
        } else if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
            id = packet.getEntityId();
            left = packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK;
            offHand = !left && packet.getHand() == InteractionHand.OFF_HAND;
        } else {
            return;
        }
        HologramEngine current = engine.get();
        String name = current == null ? null : current.target(id);
        if (name == null || !(event.getPlayer() instanceof Player player)) return;
        event.setCancelled(true);
        if (offHand || gate.recent(player.getUniqueId(), left)) return;
        gate.mark(player.getUniqueId(), left);
        boolean leftClick = left;
        player.getScheduler().run(plugin, task -> handle(player, name, leftClick), null);
    }

    private void handle(Player player, String name, boolean left) {
        if (wand.isWand(player.getInventory().getItemInMainHand()) && player.hasPermission(ObjectService.PERMISSION)) {
            wand.use(player, !left);
            return;
        }
        engine.get().clickTarget(player, name, left);
    }
}
