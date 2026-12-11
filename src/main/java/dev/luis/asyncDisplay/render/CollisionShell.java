package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import dev.luis.asyncDisplay.collision.CollisionBoxes.Cube;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class CollisionShell {

    private static final int IDX_FLAGS = 0;
    private static final int IDX_SILENT = 4;
    private static final int IDX_NO_GRAVITY = 5;
    private static final byte INVISIBLE = 0x20;

    private static final class Part {
        private final int seat = EntityIds.next();
        private final int shulker = EntityIds.next();
        private final UUID seatUuid = UUID.randomUUID();
        private final UUID shulkerUuid = UUID.randomUUID();
        private Cube cube;

        private Part(Cube cube) {
            this.cube = cube;
        }
    }

    private final Map<Integer, String> targets;
    private final String name;
    private final List<Part> parts = new ArrayList<>();
    private final Map<UUID, Player> shown = new ConcurrentHashMap<>();

    CollisionShell(Map<Integer, String> targets, String name) {
        this.targets = targets;
        this.name = name;
    }

    boolean sees(UUID viewer) {
        return shown.containsKey(viewer);
    }

    void shape(List<Cube> cubes, Outbox outbox) {
        for (int i = 0; i < Math.min(parts.size(), cubes.size()); i++) {
            Part part = parts.get(i);
            Cube old = part.cube;
            Cube next = cubes.get(i);
            part.cube = next;
            if (old.x() != next.x() || old.y() != next.y() || old.z() != next.z()) {
                shown.values().forEach(player -> outbox.add(player, new WrapperPlayServerEntityTeleport(part.seat,
                        new Vector3d(next.x(), next.y(), next.z()), 0.0F, 0.0F, false)));
            }
            if (old.size() != next.size()) shown.values().forEach(player -> outbox.add(player, size(part)));
        }
        while (parts.size() > cubes.size()) {
            Part part = parts.removeLast();
            shown.values().forEach(player -> outbox.add(player,
                    new WrapperPlayServerDestroyEntities(part.shulker, part.seat)));
            targets.remove(part.shulker);
        }
        for (int i = parts.size(); i < cubes.size(); i++) {
            Part part = new Part(cubes.get(i));
            parts.add(part);
            targets.put(part.shulker, name);
            ClientCost.own(part, part.shulker, name, false);
            ClientCost.own(part, part.seat, name, false);
            shown.values().forEach(player -> spawn(player, part, outbox));
        }
    }

    void view(Map<UUID, Player> wanted, Outbox outbox) {
        for (Iterator<Map.Entry<UUID, Player>> iterator = shown.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<UUID, Player> entry = iterator.next();
            if (wanted.get(entry.getKey()) == entry.getValue()) continue;
            destroy(entry.getValue(), outbox);
            iterator.remove();
        }
        wanted.forEach((viewer, player) -> {
            if (shown.putIfAbsent(viewer, player) != null) return;
            parts.forEach(part -> spawn(player, part, outbox));
        });
    }

    void forget(UUID viewer, Outbox outbox) {
        Player player = shown.remove(viewer);
        if (player != null) destroy(player, outbox);
    }

    void remove(Outbox outbox) {
        shown.values().forEach(player -> destroy(player, outbox));
        shown.clear();
        parts.forEach(part -> targets.remove(part.shulker));
        parts.clear();
    }

    private void destroy(Player player, Outbox outbox) {
        if (parts.isEmpty()) return;
        int[] ids = new int[parts.size() * 2];
        for (int i = 0; i < parts.size(); i++) {
            ids[i * 2] = parts.get(i).shulker;
            ids[i * 2 + 1] = parts.get(i).seat;
        }
        outbox.add(player, new WrapperPlayServerDestroyEntities(ids));
    }

    private static void spawn(Player player, Part part, Outbox outbox) {
        Vector3d at = new Vector3d(part.cube.x(), part.cube.y(), part.cube.z());
        outbox.add(player, new WrapperPlayServerSpawnEntity(part.seat, Optional.of(part.seatUuid),
                EntityTypes.BLOCK_DISPLAY, at, 0.0F, 0.0F, 0.0F, 0, Optional.empty()));
        outbox.add(player, new WrapperPlayServerSpawnEntity(part.shulker, Optional.of(part.shulkerUuid),
                EntityTypes.SHULKER, at, 0.0F, 0.0F, 0.0F, 0, Optional.empty()));
        List<EntityData<?>> data = List.of(
                new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE, INVISIBLE),
                new EntityData<>(IDX_SILENT, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(IDX_NO_GRAVITY, EntityDataTypes.BOOLEAN, true));
        outbox.add(player, new WrapperPlayServerEntityMetadata(part.shulker, data));
        outbox.add(player, size(part));
        outbox.add(player, new WrapperPlayServerSetPassengers(part.seat, new int[]{part.shulker}));
    }

    private static WrapperPlayServerUpdateAttributes size(Part part) {
        return new WrapperPlayServerUpdateAttributes(part.shulker, List.of(new WrapperPlayServerUpdateAttributes.Property(
                Attributes.SCALE, part.cube.size(), new ArrayList<>())));
    }
}
