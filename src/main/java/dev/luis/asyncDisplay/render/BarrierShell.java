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

    interface Link {
        boolean connected(Player player);

        void send(Player player, Cell cell, int blockState);

        int real(World world, Cell cell);

        boolean owns(World world, int chunkX, int chunkZ);

        void later(World world, int chunkX, int chunkZ, Runnable task);

        boolean running();

        static Link server(Plugin plugin) {
            return new Link() {
                @Override
                public boolean connected(Player player) {
                    return PacketDisplay.reachable(player);
                }

                @Override
                public void send(Player player, Cell cell, int blockState) {
                    if (!connected(player)) return;
                    PacketEvents.getAPI().getPlayerManager().sendPacket(player,
                            new WrapperPlayServerBlockChange(new Vector3i(cell.x(), cell.y(), cell.z()), blockState));
                }

                @Override
                public int real(World world, Cell cell) {
                    return SpigotConversionUtil.fromBukkitBlockData(
                            world.getBlockAt(cell.x(), cell.y(), cell.z()).getBlockData()).getGlobalId();
                }

                @Override
                public boolean owns(World world, int chunkX, int chunkZ) {
                    return Bukkit.isOwnedByCurrentRegion(world, chunkX, chunkZ);
                }

                @Override
                public void later(World world, int chunkX, int chunkZ, Runnable task) {
                    Bukkit.getRegionScheduler().run(plugin, world, chunkX, chunkZ, scheduled -> task.run());
                }

                @Override
                public boolean running() {
                    return plugin.isEnabled();
                }
            };
        }
    }

    interface Others {
        boolean hold(BarrierShell asking, UUID viewer, World world, Cell cell);
    }

    private record Sent(Player player, World world, Set<Cell> cells) {
    }

    private final Link link;
    private final Others others;
    private final int state;
    private final Map<UUID, Sent> sent = new ConcurrentHashMap<>();
    private World world;
    private List<Cell> cells = List.of();
    private Set<UUID> viewers = Set.of();
    private long refreshed;

    BarrierShell(Link link, int state, Others others) {
        this.link = link;
        this.state = state;
        this.others = others;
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

    void push(Player player, World target, List<Cell> candidates) {
        if (candidates.isEmpty()) return;
        int chunkX = candidates.getFirst().x() >> 4;
        int chunkZ = candidates.getFirst().z() >> 4;
        if (link.owns(target, chunkX, chunkZ)) add(player, target, candidates);
        else link.later(target, chunkX, chunkZ, () -> add(player, target, candidates));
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
        if (link.running()) {
            schedule(world, cells, Map.of());
            return;
        }
        sent.values().forEach(old -> old.cells().forEach(cell -> link.send(old.player(), cell, 0)));
        sent.clear();
    }

    private void schedule(World target, List<Cell> candidates, Map<UUID, Player> wanted) {
        if (candidates.isEmpty() && sent.isEmpty()) return;
        Cell anchor = !candidates.isEmpty() ? candidates.getFirst()
                : sent.values().stream().flatMap(old -> old.cells().stream()).findFirst().orElse(null);
        if (anchor == null) return;
        link.later(target, anchor.x() >> 4, anchor.z() >> 4, () -> apply(target, candidates, wanted));
    }

    private static boolean air(World world, Cell cell) {
        return world.isChunkLoaded(cell.x() >> 4, cell.z() >> 4)
                && world.getBlockAt(cell.x(), cell.y(), cell.z()).isEmpty();
    }

    private static Set<Cell> free(World target, List<Cell> candidates) {
        Set<Cell> free = new HashSet<>();
        for (Cell cell : candidates) {
            if (air(target, cell)) free.add(cell);
        }
        return free;
    }

    private void add(Player player, World target, List<Cell> candidates) {
        if (player.getWorld() != target) return;
        Set<Cell> free = free(target, candidates);
        if (free.isEmpty()) return;
        free.forEach(cell -> link.send(player, cell, state));
        sent.merge(player.getUniqueId(), new Sent(player, target, Set.copyOf(free)), (old, next) -> {
            if (old.player() != player || old.world() != target) return next;
            Set<Cell> both = new HashSet<>(old.cells());
            both.addAll(next.cells());
            return new Sent(player, target, Set.copyOf(both));
        });
    }

    private void apply(World target, List<Cell> candidates, Map<UUID, Player> wanted) {
        Set<Cell> free = free(target, candidates);
        sent.forEach((viewer, old) -> {
            boolean kept = wanted.get(viewer) == old.player() && old.world() == target;
            for (Cell cell : old.cells()) {
                if (!kept || !free.contains(cell)) restore(viewer, old, cell);
            }
            if (!kept) sent.remove(viewer);
        });
        Set<Cell> solid = Set.copyOf(free);
        wanted.forEach((viewer, player) -> {
            if (player.getWorld() != target) return;
            solid.forEach(cell -> link.send(player, cell, state));
            sent.put(viewer, new Sent(player, target, solid));
        });
    }

    private void restore(UUID viewer, Sent old, Cell cell) {
        if (!link.owns(old.world(), cell.x() >> 4, cell.z() >> 4)) {
            link.later(old.world(), cell.x() >> 4, cell.z() >> 4, () -> restore(viewer, old, cell));
            return;
        }
        if (old.player().getWorld() != old.world() || !old.world().isChunkLoaded(cell.x() >> 4, cell.z() >> 4)) return;
        if (others.hold(this, viewer, old.world(), cell) && air(old.world(), cell)) return;
        link.send(old.player(), cell, link.real(old.world(), cell));
    }
}
