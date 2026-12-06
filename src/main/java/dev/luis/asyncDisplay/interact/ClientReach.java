package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.attribute.Attribute;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import dev.luis.asyncDisplay.config.Settings;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ClientReach extends PacketListenerAbstract implements Listener {

    private static final WrapperPlayServerUpdateAttributes.PropertyModifier.Operation[] OPERATIONS =
            WrapperPlayServerUpdateAttributes.PropertyModifier.Operation.values();

    private final Plugin plugin;
    private final Supplier<Settings> settings;
    private final Predicate<UUID> bedrock;
    private final Set<UUID> widened = ConcurrentHashMap.newKeySet();

    public ClientReach(Plugin plugin, Supplier<Settings> settings, Predicate<UUID> bedrock) {
        this.plugin = plugin;
        this.settings = settings;
        this.bedrock = bedrock;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.UPDATE_ATTRIBUTES) return;
        double reach = settings.get().clientReach();
        if (reach <= 0.0D || !(event.getPlayer() instanceof Player player) || !widened.contains(player.getUniqueId())) return;
        WrapperPlayServerUpdateAttributes packet = new WrapperPlayServerUpdateAttributes(event);
        if (packet.getEntityId() != player.getEntityId() || !widen(packet.getProperties(), reach, ClientReach::range)) return;
        event.markForReEncode(true);
    }

    static boolean widen(List<WrapperPlayServerUpdateAttributes.Property> properties, double reach,
                         Predicate<WrapperPlayServerUpdateAttributes.Property> range) {
        boolean changed = false;
        for (WrapperPlayServerUpdateAttributes.Property property : properties) {
            if (!range.test(property) || property.getValue() >= reach) continue;
            property.setValue(reach);
            changed = true;
        }
        return changed;
    }

    private static boolean range(WrapperPlayServerUpdateAttributes.Property property) {
        Attribute attribute = property.getAttribute();
        return attribute == Attributes.ENTITY_INTERACTION_RANGE || attribute == Attributes.PLAYER_ENTITY_INTERACTION_RANGE;
    }

    public double reach(Player player) {
        double reach = settings.get().clientReach();
        return reach <= 0.0D || bedrock.test(player.getUniqueId()) ? 0.0D : reach;
    }

    public void aim(Player player, boolean on) {
        if (flip(player.getUniqueId(), on && reach(player) > 0.0D)) send(player, on);
    }

    boolean flip(UUID player, boolean on) {
        return on ? widened.add(player) : widened.remove(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerPostRespawnEvent event) {
        widened.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        widened.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        widened.remove(event.getPlayer().getUniqueId());
    }

    public void shutdown(Collection<? extends Player> online) {
        for (Player player : online) {
            if (widened.remove(player.getUniqueId())) send(player, false);
        }
    }

    private void send(Player player, boolean on) {
        AttributeInstance own = player.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);
        if (own == null) return;
        List<WrapperPlayServerUpdateAttributes.PropertyModifier> modifiers = new ArrayList<>();
        for (AttributeModifier modifier : own.getModifiers()) {
            modifiers.add(new WrapperPlayServerUpdateAttributes.PropertyModifier(
                    new ResourceLocation(modifier.getKey().toString()), modifier.getAmount(),
                    OPERATIONS[modifier.getOperation().ordinal()]));
        }
        double base = on ? Math.max(own.getBaseValue(), settings.get().clientReach()) : own.getBaseValue();
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerUpdateAttributes(
                player.getEntityId(), List.of(new WrapperPlayServerUpdateAttributes.Property(
                Attributes.ENTITY_INTERACTION_RANGE, base, modifiers))));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (beyond(event.getPlayer(), event.getAttacked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (beyond(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteractAt(PlayerInteractAtEntityEvent event) {
        if (beyond(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
    }

    private boolean beyond(Player player, Entity target) {
        if (settings.get().clientReach() <= 0.0D || bedrock.test(player.getUniqueId())) return false;
        AttributeInstance own = player.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);
        if (own == null) return false;
        Location eye = player.getEyeLocation();
        return beyond(eye.getX(), eye.getY(), eye.getZ(), target.getBoundingBox(),
                own.getValue() + settings.get().entityGuardSlack());
    }

    static boolean beyond(double x, double y, double z, BoundingBox box, double limit) {
        double dx = Math.max(0.0D, Math.max(box.getMinX() - x, x - box.getMaxX()));
        double dy = Math.max(0.0D, Math.max(box.getMinY() - y, y - box.getMaxY()));
        double dz = Math.max(0.0D, Math.max(box.getMinZ() - z, z - box.getMaxZ()));
        return dx * dx + dy * dy + dz * dz > limit * limit;
    }
}
