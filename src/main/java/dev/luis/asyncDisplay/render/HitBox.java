package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class HitBox {

    private static final int IDX_WIDTH = 8;
    private static final int IDX_HEIGHT = 9;

    private final int id = EntityIds.next();
    private final UUID uuid = UUID.randomUUID();
    private final Map<UUID, Player> shown = new HashMap<>();
    private final Map<Integer, String> targets;

    private double x;
    private double y;
    private double z;
    private float width;
    private float height;

    HitBox(Map<Integer, String> targets, String name) {
        this.targets = targets;
        targets.put(id, name);
        ClientCost.own(this, id, name, false);
    }

    void sync(Map<UUID, Player> wanted, double bottomX, double bottomY, double bottomZ, float newWidth,
              float newHeight, Outbox outbox) {
        boolean moved = bottomX != x || bottomY != y || bottomZ != z;
        boolean resized = newWidth != width || newHeight != height;
        x = bottomX;
        y = bottomY;
        z = bottomZ;
        width = newWidth;
        height = newHeight;

        for (Iterator<Map.Entry<UUID, Player>> iterator = shown.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<UUID, Player> entry = iterator.next();
            Player player = entry.getValue();
            if (wanted.get(entry.getKey()) != player) {
                outbox.add(player, new WrapperPlayServerDestroyEntities(id));
                iterator.remove();
                continue;
            }
            if (moved) {
                outbox.add(player, new WrapperPlayServerEntityTeleport(id, new Vector3d(x, y, z), 0.0F, 0.0F, false));
            }
            if (resized) outbox.add(player, size());
        }

        wanted.forEach((viewer, player) -> {
            if (shown.putIfAbsent(viewer, player) != null) return;
            outbox.add(player, new WrapperPlayServerSpawnEntity(id, Optional.of(uuid), EntityTypes.INTERACTION,
                    new Vector3d(x, y, z), 0.0F, 0.0F, 0.0F, 0, Optional.empty()));
            outbox.add(player, size());
        });
    }

    private WrapperPlayServerEntityMetadata size() {
        List<EntityData<?>> data = List.of(
                new EntityData<>(IDX_WIDTH, EntityDataTypes.FLOAT, width),
                new EntityData<>(IDX_HEIGHT, EntityDataTypes.FLOAT, height));
        return new WrapperPlayServerEntityMetadata(id, data);
    }

    void forget(UUID viewer, Outbox outbox) {
        Player player = shown.remove(viewer);
        if (player != null) outbox.add(player, new WrapperPlayServerDestroyEntities(id));
    }

    void remove(Outbox outbox) {
        shown.values().forEach(player -> outbox.add(player, new WrapperPlayServerDestroyEntities(id)));
        shown.clear();
        targets.remove(id);
    }
}
