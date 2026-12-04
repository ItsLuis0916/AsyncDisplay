package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface Twin {

    float HALF_TURN = 180.0F;

    PacketWrapper<?> twin();

    static float yaw(float yaw) {
        return yaw + HALF_TURN;
    }

    static float pitch(float pitch) {
        return -pitch;
    }

    final class Metadata extends WrapperPlayServerEntityMetadata implements Twin {

        private final PacketWrapper<?> twin;

        Metadata(int entityId, int twinId, List<EntityData<?>> data) {
            super(entityId, data);
            this.twin = new WrapperPlayServerEntityMetadata(twinId, data);
        }

        @Override
        public PacketWrapper<?> twin() {
            return twin;
        }
    }

    final class Spawn extends WrapperPlayServerSpawnEntity implements Twin {

        private final PacketWrapper<?> twin;

        Spawn(int entityId, UUID uuid, int twinId, UUID twinUuid, EntityType type, Vector3d position,
              float pitch, float yaw, int data) {
            super(entityId, Optional.of(uuid), type, position, pitch, yaw, yaw, data, Optional.empty());
            this.twin = new WrapperPlayServerSpawnEntity(twinId, Optional.of(twinUuid), type, position,
                    pitch(pitch), yaw(yaw), yaw(yaw), data, Optional.empty());
        }

        @Override
        public PacketWrapper<?> twin() {
            return twin;
        }
    }

    final class Teleport extends WrapperPlayServerEntityTeleport implements Twin {

        private final PacketWrapper<?> twin;

        Teleport(int entityId, int twinId, Vector3d position, float yaw, float pitch) {
            super(entityId, position, yaw, pitch, false);
            this.twin = new WrapperPlayServerEntityTeleport(twinId, position, yaw(yaw), pitch(pitch), false);
        }

        @Override
        public PacketWrapper<?> twin() {
            return twin;
        }
    }
}
