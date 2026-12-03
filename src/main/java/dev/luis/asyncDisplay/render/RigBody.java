package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import dev.luis.asyncDisplay.rig.Piece;
import dev.luis.asyncDisplay.rig.RigMath;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

final class RigBody {

    private static final int IDX_FLAGS = 0;
    private static final int IDX_DELAY = 8;
    private static final int IDX_DURATION = 9;
    private static final int IDX_MOVE_DURATION = 10;
    private static final int IDX_TRANSLATION = 11;
    private static final int IDX_SCALE = 12;
    private static final int IDX_LEFT = 13;
    private static final int IDX_RIGHT = 14;
    private static final int IDX_BILLBOARD = 15;
    private static final int IDX_VIEW_RANGE = 17;
    private static final int IDX_SHADOW_RADIUS = 18;
    private static final int IDX_SHADOW_STRENGTH = 19;
    private static final int IDX_GLOW_COLOR = 22;
    private static final int IDX_CONTENT = 23;
    private static final int IDX_ITEM_TRANSFORM = 24;
    private static final byte GLOWING = 0x40;
    private static final byte FIXED = 0;
    private static final byte NO_TRANSFORM = 0;
    private static final Quaternion4f IDENTITY = new Quaternion4f(0.0F, 0.0F, 0.0F, 1.0F);

    private final int[] ids = new int[Piece.values().length];
    private final UUID[] uuids = new UUID[Piece.values().length];

    RigBody() {
        for (int i = 0; i < ids.length; i++) {
            ids[i] = EntityIds.next();
            uuids[i] = UUID.randomUUID();
        }
    }

    static PacketWrapper<?> root(int id, UUID uuid, double x, double y, double z) {
        return new WrapperPlayServerSpawnEntity(id, Optional.of(uuid), EntityTypes.ITEM_DISPLAY,
                new Vector3d(x, y, z), 0.0F, 0.0F, 0.0F, 0, Optional.empty());
    }

    static PacketWrapper<?> rootData(int id, int moveTicks) {
        List<EntityData<?>> data = new ArrayList<>(1);
        data.add(new EntityData<>(IDX_MOVE_DURATION, EntityDataTypes.INT, Math.max(0, moveTicks)));
        return new WrapperPlayServerEntityMetadata(id, data);
    }

    PacketWrapper<?> spawn(Piece piece, double x, double y, double z) {
        return new WrapperPlayServerSpawnEntity(ids[piece.ordinal()], Optional.of(uuids[piece.ordinal()]),
                EntityTypes.ITEM_DISPLAY, new Vector3d(x, y, z), 0.0F, 0.0F, 0.0F, 0, Optional.empty());
    }

    PacketWrapper<?> data(Piece piece, ItemStack item, RigMath.Placement placement, float viewRange,
                          float shadowRadius, float shadowStrength, boolean glowing, int glowColor) {
        List<EntityData<?>> data = new ArrayList<>(14);
        data.add(new EntityData<>(IDX_DELAY, EntityDataTypes.INT, 0));
        data.add(new EntityData<>(IDX_DURATION, EntityDataTypes.INT, 0));
        data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, vector(placement.translation())));
        data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, vector(placement.scale())));
        data.add(new EntityData<>(IDX_LEFT, EntityDataTypes.QUATERNION, quaternion(placement)));
        data.add(new EntityData<>(IDX_RIGHT, EntityDataTypes.QUATERNION, IDENTITY));
        data.add(new EntityData<>(IDX_BILLBOARD, EntityDataTypes.BYTE, FIXED));
        data.add(new EntityData<>(IDX_VIEW_RANGE, EntityDataTypes.FLOAT, viewRange));
        data.add(new EntityData<>(IDX_SHADOW_RADIUS, EntityDataTypes.FLOAT, shadowRadius));
        data.add(new EntityData<>(IDX_SHADOW_STRENGTH, EntityDataTypes.FLOAT, shadowStrength));
        data.add(new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE, glowing ? GLOWING : (byte) 0));
        data.add(new EntityData<>(IDX_GLOW_COLOR, EntityDataTypes.INT, glowColor));
        data.add(new EntityData<>(IDX_CONTENT, EntityDataTypes.ITEMSTACK, item));
        data.add(new EntityData<>(IDX_ITEM_TRANSFORM, EntityDataTypes.BYTE, NO_TRANSFORM));
        return new WrapperPlayServerEntityMetadata(ids[piece.ordinal()], data);
    }

    PacketWrapper<?> pose(Piece piece, RigMath.Placement placement, int duration) {
        List<EntityData<?>> data = new ArrayList<>(5);
        data.add(new EntityData<>(IDX_DELAY, EntityDataTypes.INT, 0));
        data.add(new EntityData<>(IDX_DURATION, EntityDataTypes.INT, Math.max(0, duration)));
        data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, vector(placement.translation())));
        data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, vector(placement.scale())));
        data.add(new EntityData<>(IDX_LEFT, EntityDataTypes.QUATERNION, quaternion(placement)));
        return new WrapperPlayServerEntityMetadata(ids[piece.ordinal()], data);
    }

    PacketWrapper<?> glow(Piece piece, boolean glowing, int color) {
        List<EntityData<?>> data = new ArrayList<>(2);
        data.add(new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE, glowing ? GLOWING : (byte) 0));
        data.add(new EntityData<>(IDX_GLOW_COLOR, EntityDataTypes.INT, color));
        return new WrapperPlayServerEntityMetadata(ids[piece.ordinal()], data);
    }

    PacketWrapper<?> passengers(int root, int count) {
        int[] riders = new int[count];
        System.arraycopy(ids, 0, riders, 0, count);
        return new WrapperPlayServerSetPassengers(root, riders);
    }

    PacketWrapper<?> destroy(int from, int to) {
        int[] gone = new int[Math.max(0, to - from)];
        System.arraycopy(ids, from, gone, 0, gone.length);
        return new WrapperPlayServerDestroyEntities(gone);
    }

    private static Vector3f vector(org.joml.Vector3f value) {
        return new Vector3f(value.x, value.y, value.z);
    }

    private static Quaternion4f quaternion(RigMath.Placement placement) {
        return new Quaternion4f(placement.rotation().x, placement.rotation().y, placement.rotation().z,
                placement.rotation().w);
    }
}
