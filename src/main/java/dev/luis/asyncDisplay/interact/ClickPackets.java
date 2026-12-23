package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAnimation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.render.EntityIds;
import dev.luis.asyncDisplay.render.HologramEngine;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ClickPackets extends PacketListenerAbstract {

    private final Plugin plugin;
    private final Supplier<HologramEngine> engine;
    private final EditorMode editor;
    private final ClickGate gate;
    private final ClickGate uses;
    private final Predicate<UUID> touring;

    public ClickPackets(Plugin plugin, Supplier<HologramEngine> engine, EditorMode editor, ClickGate gate,
                        ClickGate uses, Predicate<UUID> touring) {
        this.touring = touring;
        this.plugin = plugin;
        this.engine = engine;
        this.editor = editor;
        this.gate = gate;
        this.uses = uses;
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPlayer() instanceof Player touringPlayer && touring.test(touringPlayer.getUniqueId())) return;
        if (event.getPacketType() == PacketType.Play.Client.ANIMATION) {
            swing(event);
            return;
        }
        if (event.getPacketType() == PacketType.Play.Client.USE_ITEM
                || event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            used(event);
            return;
        }
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_DIGGING) {
            if (drops(new WrapperPlayClientPlayerDigging(event).getAction())) used(event);
            return;
        }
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
        boolean widget = current != null && event.getPlayer() instanceof Player looking
                && current.menuAimed(looking.getUniqueId());
        if (spends(left, id, name, widget)) used(event);
        if (name == null || !(event.getPlayer() instanceof Player player)) return;
        event.setCancelled(true);
        if (offHand || gate.repeated(player.getUniqueId(), left)) return;
        long since = gate.hold(player.getUniqueId(), left);
        boolean leftClick = left;
        player.getScheduler().run(plugin, task -> {
            handle(player, name, leftClick);
            player.getScheduler().runDelayed(plugin,
                    later -> gate.release(player.getUniqueId(), leftClick, since), null, 1L);
        }, null);
    }

    static boolean spends(boolean left, int id, String target, boolean widget) {
        return !left || target == null && !widget && !EntityIds.ours(id);
    }

    static boolean drops(DiggingAction action) {
        return action == DiggingAction.DROP_ITEM || action == DiggingAction.DROP_ITEM_STACK;
    }

    private void used(PacketReceiveEvent event) {
        if (event.getPlayer() instanceof Player player) uses.mark(player.getUniqueId(), false);
    }

    private void swing(PacketReceiveEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        HologramEngine current = engine.get();
        if (current == null || !current.aims(true)) return;
        if (new WrapperPlayClientAnimation(event).getHand() != InteractionHand.MAIN_HAND) return;
        if (uses.recent(player.getUniqueId(), false)) return;
        player.getScheduler().run(plugin, task -> {
            if (!ClientReach.ownRange(player)) aim(player);
            else if (swingCounts(gate, uses, player.getUniqueId())) {
                player.getScheduler().runDelayed(plugin, later -> aim(player), null, 1L);
            }
        }, null);
    }

    private void aim(Player player) {
        UUID uuid = player.getUniqueId();
        if (editor.active(uuid) || !swingCounts(gate, uses, uuid)) return;
        HologramEngine current = engine.get();
        if (current != null && current.aim(player, true)) gate.mark(uuid, true);
    }

    static boolean swingCounts(ClickGate gate, ClickGate uses, UUID uuid) {
        return !gate.recent(uuid, true) && !followsUse(gate, uses, uuid);
    }

    static boolean followsUse(ClickGate gate, ClickGate uses, UUID uuid) {
        return gate.recent(uuid, false) || uses.recent(uuid, false);
    }

    private void handle(Player player, String name, boolean left) {
        if (editor.active(player.getUniqueId())) {
            editor.click(player, !left);
            return;
        }
        engine.get().clickTarget(player, name, left);
    }
}
