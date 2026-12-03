package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import dev.luis.asyncDisplay.collision.CollisionBoxes.Cell;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class BarrierShell {

    private record Sent(Player player, World world, Set<Cell> cells) {
    }

    private final Plugin plugin;
    private final int state;
    private final Map<UUID, Sent> sent = new ConcurrentHashMap<>();
    private World world;
    private List<Cell> cells = List.of();
    private Set<UUID> viewers = Set.of();
    private long refreshed;

    BarrierShell(Plugin plugin, int state) {
        this.plugin = plugin;
        this.state = state;
    }

    void sync(World newWorld, List<Cell> newCells, Map<UUID, Player> wanted, long now, long refreshMillis) {
        boolean same = newWorld == world && newCells.equals(cells) && wanted.keySet().equals(viewers);
        if (same && (wanted.isEmpty() && sent.isEmpty() || now - refreshed < refreshMillis)) return;
        boolean idle = wanted.isEmpty() && sent.isEmpty() && viewers.isEmpty();
        world = newWorld;
        cells = newCells;
        viewers = Set.copyOf(wanted.keySet());
        refreshed = now;
        if (!idle) schedule(newWorld, newCells, Map.copyOf(wanted));
    }

    Set<Cell> seen(UUID viewer, World at) {
        Sent found = sent.get(viewer);
        return found == null || found.world() != at ? Set.of() : found.cells();
    }

    void forget(UUID viewer) {
        sent.remove(viewer);
        viewers = Set.of();
        refreshed = 0L;
    }

    void remove() {
        if (world == null || viewers.isEmpty() && sent.isEmpty()) return;
        viewers = Set.of();
        if (plugin.isEnabled()) {
            schedule(world, cells, Map.of());
            return;
        }
        sent.values().forEach(old -> old.cells().forEach(cell -> send(old.player(), cell, 0)));
        sent.clear();
    }

    private void schedule(World target, List<Cell> candidates, Map<UUID, Player> wanted) {
        if (candidates.isEmpty() && sent.isEmpty()) return;
        Cell anchor = !candidates.isEmpty() ? candidates.getFirst()
                : sent.values().stream().flatMap(old -> old.cells().stream()).findFirst().orElse(null);
        if (anchor == null) return;
        Bukkit.getRegionScheduler().run(plugin, target, anchor.x() >> 4, anchor.z() >> 4,
                task -> apply(target, candidates, wanted));
    }

    private void apply(World target, List<Cell> candidates, Map<UUID, Player> wanted) {
        Set<Cell> free = new HashSet<>();
        for (Cell cell : candidates) {
            if (target.isChunkLoaded(cell.x() >> 4, cell.z() >> 4)
                    && target.getBlockAt(cell.x(), cell.y(), cell.z()).getType().isAir()) free.add(cell);
        }
        sent.forEach((viewer, old) -> {
            boolean kept = wanted.get(viewer) == old.player() && old.world() == target;
            for (Cell cell : old.cells()) {
                if (!kept || !free.contains(cell)) restore(old, cell);
            }
            if (!kept) sent.remove(viewer);
        });
        Set<Cell> solid = Set.copyOf(free);
        wanted.forEach((viewer, player) -> {
            if (player.getWorld() != target) return;
            solid.forEach(cell -> send(player, cell, state));
            sent.put(viewer, new Sent(player, target, solid));
        });
    }

    private void restore(Sent old, Cell cell) {
        if (!Bukkit.isOwnedByCurrentRegion(old.world(), cell.x() >> 4, cell.z() >> 4)) {
            Bukkit.getRegionScheduler().run(plugin, old.world(), cell.x() >> 4, cell.z() >> 4,
                    task -> restore(old, cell));
            return;
        }
        if (old.player().getWorld() != old.world() || !old.world().isChunkLoaded(cell.x() >> 4, cell.z() >> 4)) return;
        send(old.player(), cell, SpigotConversionUtil.fromBukkitBlockData(
                old.world().getBlockAt(cell.x(), cell.y(), cell.z()).getBlockData()).getGlobalId());
    }

    private static void send(Player player, Cell cell, int blockState) {
        if (!PacketDisplay.reachable(player)) return;
        PacketEvents.getAPI().getPlayerManager().sendPacket(player,
                new WrapperPlayServerBlockChange(new Vector3i(cell.x(), cell.y(), cell.z()), blockState));
    }
}
