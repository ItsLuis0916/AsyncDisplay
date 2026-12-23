package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.netty.buffer.UnpooledByteBufAllocationHelper;
import com.github.retrooper.packetevents.netty.buffer.ByteBufHelper;
import dev.luis.asyncDisplay.life.GlowColors;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.netty.channel.ChannelHelper;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class PacketDisplay {

    private static final ClassValue<Boolean> REAL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> channel) {
            for (Class<?> type = channel; type != null; type = type.getSuperclass()) {
                if (type.getName().endsWith("EmbeddedChannel")) return false;
            }
            return true;
        }
    };

    private static final int IDX_INTERPOLATION_DELAY = 8;
    private static final int IDX_TRANSFORM_DURATION = 9;
    private static final int IDX_POS_ROT_DURATION = 10;
    private static final int IDX_TRANSLATION = 11;
    private static final int IDX_SCALE = 12;
    private static final int IDX_LEFT_ROTATION = 13;
    private static final int IDX_RIGHT_ROTATION = 14;
    private static final int IDX_BRIGHTNESS = 16;
    private static final int IDX_GLOW_COLOR = 22;
    private static final int IDX_CULL_WIDTH = 20;
    private static final int IDX_CULL_HEIGHT = 21;
    private static final int IDX_ENTITY_FLAGS = 0;
    private static final int IDX_NO_GRAVITY = 5;
    private static final byte ENTITY_GLOWING = 0x40;
    private static final int IDX_BILLBOARD = 15;
    private static final int IDX_VIEW_RANGE = 17;
    private static final int IDX_SHADOW_RADIUS = 18;
    private static final int IDX_SHADOW_STRENGTH = 19;
    private static final int IDX_CONTENT = 23;
    private static final int IDX_LINE_WIDTH = 24;
    private static final int IDX_ITEM_TRANSFORM = 24;
    private static final int FULL_BRIGHT = 15 << 4 | 15 << 20;
    private static final int IDX_TEXT_BACKGROUND = 25;
    private static final int IDX_TEXT_OPACITY = 26;
    private static final int IDX_TEXT_FLAGS = 27;

    public static final byte FLAG_SHADOW = 0x01;
    public static final byte FLAG_SEE_THROUGH = 0x02;
    public static final byte FLAG_DEFAULT_BACKGROUND = 0x04;
    public static final byte FLAG_ALIGN_LEFT = 0x08;
    public static final byte FLAG_ALIGN_RIGHT = 0x10;

    private enum Kind {
        TEXT,
        ITEM,
        BLOCK,
        FALLING
    }

    private final int entityId = EntityIds.next();
    private final UUID uuid = UUID.randomUUID();

    private PacketCounter counter;
    private Location location;
    private Kind kind = Kind.TEXT;
    private Component text = Component.empty();
    private ItemStack item;
    private byte itemTransform;
    private int blockState;
    private Vector3f translation = new Vector3f(0.0F, 0.0F, 0.0F);
    private Vector3f scale = new Vector3f(1.0F, 1.0F, 1.0F);

    private int interpolationDelay;
    private int interpolationDuration;
    private int moveDuration;
    private byte billboard = 3;
    private int backgroundArgb;
    private byte textFlags = FLAG_SHADOW;
    private int lineWidth = 1000;
    private float viewRange = 1.0F;
    private float shadowRadius;
    private float shadowStrength = 1.0F;
    private byte textOpacity = -1;
    private Quaternion4f leftRotation;
    private Quaternion4f rightRotation;
    private int brightness = -1;
    private boolean glowing;
    private int glowColor = -1;
    private float cullWidth;
    private float cullHeight;
    private static final TextPackets texts = new TextPackets(0);
    private boolean bedrock;
    private boolean twin;
    private int twinId;
    private UUID twinUuid;
    private String owner;

    public PacketDisplay(Location location) {
        this.location = location.clone();
    }

    public Vector3f translation() {
        return translation;
    }

    public Vector3f scale() {
        return scale;
    }

    public Component text() {
        return text;
    }

    public PacketWrapper<?> placedPacket(Vector3f viewerTranslation, Vector3f viewerScale, Quaternion4f turn,
                                         int delayTicks, int durationTicks, Integer alpha) {
        List<EntityData<?>> data = new ArrayList<>(6);
        data.add(new EntityData<>(IDX_INTERPOLATION_DELAY, EntityDataTypes.INT, Math.max(0, delayTicks)));
        data.add(new EntityData<>(IDX_TRANSFORM_DURATION, EntityDataTypes.INT, Math.max(0, durationTicks)));
        data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, viewerTranslation));
        data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, viewerScale));
        data.add(new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, turn));
        if (alpha != null && kind == Kind.TEXT) {
            data.add(new EntityData<>(IDX_TEXT_OPACITY, EntityDataTypes.BYTE,
                    (byte) Math.max(0, Math.min(255, alpha))));
        }
        return meta(data);
    }

    public PacketWrapper<?> glowPacket(String color, int textAlpha) {
        TextColor exact = GlowColors.exact(color);
        int rgb = exact == null ? NamedTextColor.WHITE.value() : exact.value();
        boolean lit = color != null;
        List<EntityData<?>> data = new ArrayList<>(5);
        data.add(new EntityData<>(IDX_ENTITY_FLAGS, EntityDataTypes.BYTE,
                lit && kind != Kind.TEXT || glowing ? ENTITY_GLOWING : (byte) 0));
        data.add(new EntityData<>(IDX_GLOW_COLOR, EntityDataTypes.INT, lit ? rgb : glowColor));
        data.add(new EntityData<>(IDX_BRIGHTNESS, EntityDataTypes.INT, lit ? FULL_BRIGHT : brightness));
        if (kind == Kind.TEXT) {
            data.add(new EntityData<>(IDX_TEXT_BACKGROUND, EntityDataTypes.INT,
                    lit ? textAlpha << 24 | rgb : backgroundArgb));
            data.add(new EntityData<>(IDX_TEXT_FLAGS, EntityDataTypes.BYTE,
                    lit ? (byte) (textFlags & ~FLAG_DEFAULT_BACKGROUND) : textFlags));
        }
        return meta(data);
    }

    public int entityId() {
        return entityId;
    }

    public void location(Location location) {
        this.location = location.clone();
    }

    public void text(Component text) {
        this.text = text == null ? Component.empty() : text;
    }

    public void item(ItemStack item, byte itemTransform) {
        this.kind = Kind.ITEM;
        this.item = item;
        this.itemTransform = itemTransform;
    }

    public void block(int blockState) {
        this.kind = Kind.BLOCK;
        this.blockState = blockState;
    }

    public void falling(int blockState) {
        this.kind = Kind.FALLING;
        this.blockState = blockState;
    }

    public void translation(Vector3f translation) {
        this.translation = translation;
    }

    public void scale(Vector3f scale) {
        this.scale = scale;
    }

    public void interpolation(int delayTicks, int durationTicks) {
        this.interpolationDelay = Math.max(0, delayTicks);
        this.interpolationDuration = Math.max(0, durationTicks);
    }

    public void moveDuration(int ticks) {
        this.moveDuration = Math.max(0, ticks);
    }

    public void twin(boolean on) {
        this.twin = on;
        if (on && twinId == 0) {
            twinId = EntityIds.next();
            twinUuid = UUID.randomUUID();
            if (owner != null) ClientCost.own(this, twinId, owner, false);
        }
    }

    void owner(String name) {
        owner = name;
        ClientCost.own(this, entityId, name, false);
        if (twinId != 0) ClientCost.own(this, twinId, name, false);
    }

    public boolean twinned() {
        return twin;
    }

    private PacketWrapper<?> meta(List<EntityData<?>> data) {
        return twin ? new Twin.Metadata(entityId, twinId, data) : new WrapperPlayServerEntityMetadata(entityId, data);
    }

    public void bedrock(boolean bedrock) {
        this.bedrock = bedrock;
    }

    private Component shown(Component value) {
        Component safe = value == null ? Component.empty() : value;
        return bedrock ? TextFormat.bedrock(safe) : safe;
    }

    int shownBackground(Component content) {
        return bedrock && content.equals(Component.empty()) ? 0 : backgroundArgb;
    }

    byte shownFlags(Component content) {
        return shownFlags(content, textFlags);
    }

    private byte shownFlags(Component content, byte flags) {
        return bedrock && content.equals(Component.empty()) ? (byte) (flags & ~FLAG_DEFAULT_BACKGROUND) : flags;
    }

    private byte flags(boolean plain) {
        return plain ? (byte) (textFlags & ~FLAG_SHADOW) : textFlags;
    }

    public void billboard(byte billboard) {
        this.billboard = billboard;
    }

    public void backgroundArgb(int backgroundArgb) {
        this.backgroundArgb = backgroundArgb;
    }

    public int backgroundArgb() {
        return backgroundArgb;
    }

    public byte textFlags() {
        return textFlags;
    }

    public void textFlags(byte textFlags) {
        this.textFlags = textFlags;
    }

    public void lineWidth(int lineWidth) {
        this.lineWidth = Math.max(1, lineWidth);
    }

    public void viewRange(float viewRange) {
        this.viewRange = viewRange;
    }

    public void shadow(float radius, float strength) {
        this.shadowRadius = radius;
        this.shadowStrength = strength;
    }

    public void textOpacity(byte textOpacity) {
        this.textOpacity = textOpacity;
    }

    public byte textOpacityValue() {
        return textOpacity;
    }

    public Quaternion4f leftRotation() {
        return leftRotation;
    }

    public void rotation(Quaternion4f left, Quaternion4f right) {
        this.leftRotation = left;
        this.rightRotation = right;
    }

    public void brightness(int brightness) {
        this.brightness = brightness;
    }

    public void glow(boolean glowing, int color) {
        this.glowing = glowing;
        this.glowColor = color;
    }

    public boolean cull(float width, float height) {
        float w = width > 0.0F && height > 0.0F ? width : 0.0F;
        float h = w > 0.0F ? height : 0.0F;
        if (w == cullWidth && h == cullHeight) return false;
        cullWidth = w;
        cullHeight = h;
        return true;
    }

    public PacketWrapper<?> cullPacket() {
        return meta(List.of(new EntityData<>(IDX_CULL_WIDTH, EntityDataTypes.FLOAT, cullWidth),
                new EntityData<>(IDX_CULL_HEIGHT, EntityDataTypes.FLOAT, cullHeight)));
    }

    public void spawn(Player player) {
        send(player, spawnPacket());
        sendMetadata(player);
    }

    public void spawn(Player player, Component shownText, boolean plain) {
        send(player, spawnPacket());
        sendMetadata(player, shownText, plain);
    }

    public void sendMetadata(Player player, Component shownText, boolean plain) {
        send(player, meta(metadata(shownText == null ? text : shownText, flags(plain))));
    }

    public PacketWrapper<?> flagsPacket(boolean plain) {
        if (kind != Kind.TEXT || (textFlags & FLAG_SHADOW) == 0) return null;
        return meta(List.of(new EntityData<>(IDX_TEXT_FLAGS, EntityDataTypes.BYTE, shownFlags(text, flags(plain)))));
    }

    public void sendCatchUp(Player player, int ticks) {
        List<EntityData<?>> data = new ArrayList<>(6);
        data.add(new EntityData<>(IDX_INTERPOLATION_DELAY, EntityDataTypes.INT, 0));
        data.add(new EntityData<>(IDX_TRANSFORM_DURATION, EntityDataTypes.INT, Math.max(0, ticks)));
        data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, translation));
        data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, scale));
        if (leftRotation != null) data.add(new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, leftRotation));
        if (kind == Kind.TEXT) data.add(new EntityData<>(IDX_TEXT_OPACITY, EntityDataTypes.BYTE, textOpacity));
        send(player, meta(data));
    }

    public PacketWrapper<?> spawnPacket() {
        EntityType type = switch (kind) {
            case TEXT -> EntityTypes.TEXT_DISPLAY;
            case ITEM -> EntityTypes.ITEM_DISPLAY;
            case BLOCK -> EntityTypes.BLOCK_DISPLAY;
            case FALLING -> EntityTypes.FALLING_BLOCK;
        };
        Vector3d position = new Vector3d(location.getX(), location.getY(), location.getZ());
        int data = kind == Kind.FALLING ? blockState : 0;
        if (twin) {
            return new Twin.Spawn(entityId, uuid, twinId, twinUuid, type, position, location.getPitch(),
                    location.getYaw(), data);
        }
        return new WrapperPlayServerSpawnEntity(entityId, Optional.of(uuid), type, position,
                location.getPitch(), location.getYaw(), location.getYaw(), data, Optional.empty());
    }

    public void sendMetadata(Player player) {
        send(player, metadataPacket());
    }

    public PacketWrapper<?> metadataPacket() {
        return meta(metadata(text, textFlags));
    }

    public PacketWrapper<?> posePacket(Vector3f poseTranslation, Vector3f poseScale, Quaternion4f left,
                                       Quaternion4f right, Integer delayTicks, Integer durationTicks) {
        List<EntityData<?>> data = new ArrayList<>(6);
        if (delayTicks != null) data.add(new EntityData<>(IDX_INTERPOLATION_DELAY, EntityDataTypes.INT, delayTicks));
        if (durationTicks != null) data.add(new EntityData<>(IDX_TRANSFORM_DURATION, EntityDataTypes.INT, durationTicks));
        if (poseTranslation != null) {
            data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, poseTranslation));
            data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, poseScale));
            data.add(new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, left));
            data.add(new EntityData<>(IDX_RIGHT_ROTATION, EntityDataTypes.QUATERNION, right));
        }
        return meta(data);
    }

    public void sendTransform(Player player, boolean withOpacity) {
        List<EntityData<?>> data = new ArrayList<>(5);
        data.add(new EntityData<>(IDX_INTERPOLATION_DELAY, EntityDataTypes.INT, interpolationDelay));
        data.add(new EntityData<>(IDX_TRANSFORM_DURATION, EntityDataTypes.INT, interpolationDuration));
        data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, translation));
        data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, scale));
        if (leftRotation != null) data.add(new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, leftRotation));
        if (withOpacity && kind == Kind.TEXT) {
            data.add(new EntityData<>(IDX_TEXT_OPACITY, EntityDataTypes.BYTE, textOpacity));
        }
        send(player, meta(data));
    }

    public void sendText(Player player) {
        sendTextTo(player, text);
    }

    public PacketWrapper<?> textPacket(Component value) {
        List<EntityData<?>> data = new ArrayList<>(1);
        data.add(new EntityData<>(IDX_CONTENT, EntityDataTypes.ADV_COMPONENT, shown(value)));
        return meta(data);
    }

    public void sendTextTo(Player player, Component value) {
        if (kind != Kind.TEXT) return;
        List<EntityData<?>> data = new ArrayList<>(1);
        Component content = shown(value);
        data.add(new EntityData<>(IDX_CONTENT, EntityDataTypes.ADV_COMPONENT, content));
        if (bedrock) {
            data.add(new EntityData<>(IDX_TEXT_BACKGROUND, EntityDataTypes.INT, shownBackground(content)));
            data.add(new EntityData<>(IDX_TEXT_FLAGS, EntityDataTypes.BYTE, shownFlags(content)));
        }
        TextPackets cache = texts;
        if (!cache.on()) {
            send(player, meta(data));
            return;
        }
        boolean reachable = reachable(player);
        Perf.packet(player, reachable, twin ? 2 : 1);
        if (!reachable) return;
        Object channel = PacketEvents.getAPI().getPlayerManager().getChannel(player);
        User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        if (channel == null || user == null) return;
        if (ClientCost.text(player.getUniqueId(), entityId, content)) {
            sendEncoded(channel, cache.get(new TextPackets.Key(entityId, content, bedrock, user.getClientVersion()),
                    () -> encode(channel, entityId, data)));
        }
        if (twin && ClientCost.text(player.getUniqueId(), twinId, content)) {
            sendEncoded(channel, cache.get(new TextPackets.Key(twinId, content, bedrock, user.getClientVersion()),
                    () -> encode(channel, twinId, data)));
        }
    }

    public static void textCache(int entries) {
        texts.limit(entries);
    }

    public static TextPackets textCache() {
        return texts;
    }

    private static byte[] encode(Object channel, int id, List<EntityData<?>> data) {
        WrapperPlayServerEntityMetadata wrapper = new WrapperPlayServerEntityMetadata(id, data);
        wrapper.prepareForSend(channel, true);
        Object buffer = wrapper.buffer;
        try {
            byte[] bytes = new byte[ByteBufHelper.readableBytes(buffer)];
            ByteBufHelper.getBytes(buffer, ByteBufHelper.readerIndex(buffer), bytes);
            return bytes;
        } finally {
            ByteBufHelper.release(buffer);
        }
    }

    private void sendEncoded(Object channel, byte[] bytes) {
        if (bytes == null) return;
        if (counter != null) counter.add(1L);
        PacketEvents.getAPI().getProtocolManager().sendPacket(channel,
                UnpooledByteBufAllocationHelper.wrappedBuffer(bytes));
    }

    public void sendTransformTo(Player player, Vector3f viewerTranslation, Vector3f viewerScale,
                                int delayTicks, int durationTicks, int alpha) {
        List<EntityData<?>> data = new ArrayList<>(5);
        data.add(new EntityData<>(IDX_INTERPOLATION_DELAY, EntityDataTypes.INT, Math.max(0, delayTicks)));
        data.add(new EntityData<>(IDX_TRANSFORM_DURATION, EntityDataTypes.INT, Math.max(0, durationTicks)));
        data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, viewerTranslation));
        data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, viewerScale));
        data.add(new EntityData<>(IDX_TEXT_OPACITY, EntityDataTypes.BYTE,
                (byte) Math.max(0, Math.min(255, alpha))));
        send(player, meta(data));
    }

    public void sendOpacity(Player player) {
        if (kind != Kind.TEXT) return;
        List<EntityData<?>> data = new ArrayList<>(1);
        data.add(new EntityData<>(IDX_TEXT_OPACITY, EntityDataTypes.BYTE, textOpacity));
        send(player, meta(data));
    }

    public void sendTeleport(Player player) {
        send(player, teleportPacket());
    }

    public void sendTeleport(Player player, double lift) {
        send(player, teleportPacket(lift));
    }

    public PacketWrapper<?> teleportPacket() {
        return teleportPacket(0.0D);
    }

    PacketWrapper<?> teleportPacket(double lift) {
        Vector3d position = new Vector3d(location.getX(), location.getY() + lift, location.getZ());
        if (twin) return new Twin.Teleport(entityId, twinId, position, location.getYaw(), location.getPitch());
        return new WrapperPlayServerEntityTeleport(entityId, position, location.getYaw(), location.getPitch(), false);
    }

    PacketWrapper<?> moveDurationPacket(int ticks) {
        return meta(List.of(new EntityData<>(IDX_POS_ROT_DURATION,
                EntityDataTypes.INT, Math.max(0, Math.min(59, ticks)))));
    }

    public void despawn(Player player) {
        send(player, twinId == 0 ? new WrapperPlayServerDestroyEntities(entityId)
                : new WrapperPlayServerDestroyEntities(entityId, twinId));
    }

    public void counter(PacketCounter counter) {
        this.counter = counter;
    }

    public static void onConnection(Player player, Runnable send) {
        if (PacketEvents.getAPI() == null || !reachable(player)) send.run();
        else ChannelHelper.runInEventLoop(PacketEvents.getAPI().getPlayerManager().getChannel(player), send);
    }

    static boolean reachable(Player player) {
        Object channel = PacketEvents.getAPI().getPlayerManager().getChannel(player);
        return channel != null && REAL.get(channel.getClass());
    }

    void send(Player player, PacketWrapper<?> packet) {
        boolean reachable = reachable(player);
        Perf.packet(player, reachable, packet instanceof Twin ? 2 : 1);
        if (!reachable) return;
        deliver(player, packet);
        if (packet instanceof Twin pair) deliver(player, pair.twin());
    }

    private void deliver(Player player, PacketWrapper<?> packet) {
        if (!ClientCost.pass(player.getUniqueId(), packet)) return;
        if (counter != null) counter.add(1L);
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }

    private List<EntityData<?>> metadata(Component value, byte flags) {
        if (kind == Kind.FALLING) {
            return List.of(new EntityData<>(IDX_NO_GRAVITY, EntityDataTypes.BOOLEAN, true));
        }
        List<EntityData<?>> data = new ArrayList<>(14);
        data.add(new EntityData<>(IDX_INTERPOLATION_DELAY, EntityDataTypes.INT, interpolationDelay));
        data.add(new EntityData<>(IDX_TRANSFORM_DURATION, EntityDataTypes.INT, interpolationDuration));
        data.add(new EntityData<>(IDX_POS_ROT_DURATION, EntityDataTypes.INT, moveDuration));
        data.add(new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, translation));
        data.add(new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, scale));
        data.add(new EntityData<>(IDX_BILLBOARD, EntityDataTypes.BYTE, billboard));
        data.add(new EntityData<>(IDX_VIEW_RANGE, EntityDataTypes.FLOAT, viewRange));
        data.add(new EntityData<>(IDX_SHADOW_RADIUS, EntityDataTypes.FLOAT, shadowRadius));
        data.add(new EntityData<>(IDX_SHADOW_STRENGTH, EntityDataTypes.FLOAT, shadowStrength));
        if (leftRotation != null) data.add(new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, leftRotation));
        if (rightRotation != null) data.add(new EntityData<>(IDX_RIGHT_ROTATION, EntityDataTypes.QUATERNION, rightRotation));
        if (brightness >= 0) data.add(new EntityData<>(IDX_BRIGHTNESS, EntityDataTypes.INT, brightness));
        if (glowing) data.add(new EntityData<>(IDX_ENTITY_FLAGS, EntityDataTypes.BYTE, ENTITY_GLOWING));
        if (glowColor != -1) data.add(new EntityData<>(IDX_GLOW_COLOR, EntityDataTypes.INT, glowColor));
        if (cullWidth > 0.0F) {
            data.add(new EntityData<>(IDX_CULL_WIDTH, EntityDataTypes.FLOAT, cullWidth));
            data.add(new EntityData<>(IDX_CULL_HEIGHT, EntityDataTypes.FLOAT, cullHeight));
        }
        switch (kind) {
            case TEXT -> {
                Component content = shown(value);
                data.add(new EntityData<>(IDX_CONTENT, EntityDataTypes.ADV_COMPONENT, content));
                data.add(new EntityData<>(IDX_LINE_WIDTH, EntityDataTypes.INT, lineWidth));
                data.add(new EntityData<>(IDX_TEXT_BACKGROUND, EntityDataTypes.INT, shownBackground(content)));
                data.add(new EntityData<>(IDX_TEXT_OPACITY, EntityDataTypes.BYTE, textOpacity));
                data.add(new EntityData<>(IDX_TEXT_FLAGS, EntityDataTypes.BYTE, shownFlags(content, flags)));
            }
            case ITEM -> {
                data.add(new EntityData<>(IDX_CONTENT, EntityDataTypes.ITEMSTACK, item));
                data.add(new EntityData<>(IDX_ITEM_TRANSFORM, EntityDataTypes.BYTE, itemTransform));
            }
            case BLOCK -> data.add(new EntityData<>(IDX_CONTENT, EntityDataTypes.BLOCK_STATE, blockState));
            case FALLING -> {
            }
        }
        return data;
    }
}
