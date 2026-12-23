package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMapData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import dev.luis.asyncDisplay.image.ImageLayout;
import dev.luis.asyncDisplay.image.ImageMaps;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

final class ImageFrames {

    private static final int IDX_FLAGS = 0;
    private static final int IDX_ITEM = 9;
    private static final byte INVISIBLE = 0x20;
    private static final byte GLOWING = 0x40;
    static final long BEDROCK_MAP_DELAY = 500L;
    private static final byte FIXED = DisplayStyle.billboard("FIXED");

    private final String name;
    private final CompletableFuture<ImageMaps.Tiles> content;
    private final ImageMaps maps;
    private final Map<Integer, String> targets;
    private final Predicate<UUID> admit;
    private final boolean bedrock;
    private final Map<UUID, ImageLayout> shown = new ConcurrentHashMap<>();
    private final Map<UUID, Player> players = new ConcurrentHashMap<>();
    private final Map<UUID, Long> unpainted = new ConcurrentHashMap<>();
    private int[] ids = new int[0];
    private UUID[] uuids = new UUID[0];
    private ImageMaps.Tiles tiles;
    private ImageLayout placed;
    private boolean turning;
    private final java.util.Set<UUID> lit = ConcurrentHashMap.newKeySet();
    private PacketCounter counter;

    ImageFrames(String name, CompletableFuture<ImageMaps.Tiles> content, ImageMaps maps,
                Map<Integer, String> targets, Predicate<UUID> admit, boolean bedrock) {
        this.name = name;
        this.content = content;
        this.maps = maps;
        this.targets = targets;
        this.admit = admit;
        this.bedrock = bedrock;
    }

    void counter(PacketCounter counter) {
        this.counter = counter;
    }

    boolean failed() {
        return content.isCompletedExceptionally();
    }

    Map<UUID, Player> players() {
        return players;
    }

    int tileCount() {
        return ids.length;
    }

    int viewerCount() {
        return shown.size();
    }

    boolean sees(UUID viewer) {
        return shown.containsKey(viewer);
    }

    void sync(Map<UUID, Viewer> online, boolean check, Position position, World world, DisplayStyle style,
              long now) {
        if (tiles == null) {
            if (!content.isDone() || content.isCompletedExceptionally()) return;
            ImageMaps.Tiles ready = content.getNow(null);
            if (ready == null) return;
            adopt(ready);
            check = true;
        }
        turning = style.billboard() != FIXED;
        ImageLayout layout = ImageLayout.of(position.x(), position.y(), position.z(),
                ImageLayout.facing(position.yaw()), tiles.width(), tiles.height());
        boolean moved = !layout.equals(placed);
        placed = layout;
        shown.keySet().removeIf(uuid -> {
            if (online.containsKey(uuid)) return false;
            players.remove(uuid);
            unpainted.remove(uuid);
            lit.remove(uuid);
            return true;
        });
        paint(now);
        if (!check && !moved) return;
        double range = (double) style.viewDistance() * style.viewDistance();
        for (Map.Entry<UUID, Viewer> entry : online.entrySet()) {
            Viewer viewer = entry.getValue();
            UUID uuid = entry.getKey();
            boolean should = (bedrock || !viewer.bedrock()) && viewer.eye().getWorld() == world
                    && viewer.eye().distanceSquared(center(world)) <= range && admit.test(uuid);
            ImageLayout current = shown.get(uuid);
            if (!should) {
                if (current != null) hide(viewer.player(), uuid);
                continue;
            }
            ImageLayout wanted = turning ? layout.facing(ImageLayout.toward(viewer.eye().getX() - layout.x() - 0.5D,
                    viewer.eye().getZ() - layout.z() - 0.5D, current == null ? layout.facing() : current.facing()))
                    : layout;
            if (wanted.equals(current)) continue;
            if (current != null) send(viewer.player(), new WrapperPlayServerDestroyEntities(ids));
            show(viewer.player(), wanted, viewer.bedrock());
            if (viewer.bedrock()) unpainted.put(uuid, now + BEDROCK_MAP_DELAY);
        }
    }

    private void paint(long now) {
        unpainted.entrySet().removeIf(entry -> {
            if (now < entry.getValue()) return false;
            Player player = players.get(entry.getKey());
            for (int i = 0; player != null && i < ids.length; i++) send(player, pixels(i));
            return true;
        });
    }

    private PacketWrapper<?> pixels(int tile) {
        return new WrapperPlayServerMapData(tiles.ids()[tile], (byte) 0, false, true, List.of(),
                128, 128, 0, 0, tiles.pixels().get(tile));
    }

    private org.bukkit.Location center(World world) {
        return new org.bukkit.Location(world, placed.x() + 0.5D, placed.y() + placed.height() / 2.0D,
                placed.z() + 0.5D);
    }

    private void adopt(ImageMaps.Tiles ready) {
        tiles = ready;
        ids = new int[ready.ids().length];
        uuids = new UUID[ids.length];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = EntityIds.next();
            uuids[i] = UUID.randomUUID();
            targets.put(ids[i], name);
            ClientCost.own(this, ids[i], name, false);
        }
    }

    private void show(Player player, ImageLayout layout, boolean late) {
        UUID uuid = player.getUniqueId();
        for (int i = 0; !late && i < ids.length; i++) {
            if (maps.mark(uuid, tiles.ids()[i])) send(player, pixels(i));
        }
        for (int i = 0; i < ids.length; i++) {
            int[] block = layout.block(i % tiles.width(), i / tiles.width());
            send(player, new WrapperPlayServerSpawnEntity(ids[i], Optional.of(uuids[i]), EntityTypes.GLOW_ITEM_FRAME,
                    new Vector3d(block[0] + 0.5D, block[1] + 0.5D, block[2] + 0.5D), 0.0F, 0.0F, 0.0F,
                    layout.facing(), Optional.empty()));
            send(player, metadata(ids[i], tiles.ids()[i], lit.contains(uuid)));
        }
        shown.put(uuid, layout);
        players.put(uuid, player);
    }

    private PacketWrapper<?> metadata(int entityId, int mapId, boolean glowing) {
        ItemStack map = ItemStack.builder().type(ItemTypes.FILLED_MAP).amount(1)
                .component(ComponentTypes.MAP_ID, mapId).build();
        List<EntityData<?>> data = new ArrayList<>(2);
        data.add(new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE, (byte) (INVISIBLE | (glowing ? GLOWING : 0))));
        data.add(new EntityData<>(IDX_ITEM, EntityDataTypes.ITEMSTACK, map));
        return new WrapperPlayServerEntityMetadata(entityId, data);
    }

    void glow(Player player, boolean on) {
        UUID uuid = player.getUniqueId();
        if (on ? !lit.add(uuid) : !lit.remove(uuid)) return;
        if (!shown.containsKey(uuid)) return;
        for (int id : ids) {
            send(player, new WrapperPlayServerEntityMetadata(id, List.of(new EntityData<>(IDX_FLAGS,
                    EntityDataTypes.BYTE, (byte) (INVISIBLE | (on ? GLOWING : 0))))));
        }
    }

    private void hide(Player player, UUID uuid) {
        send(player, new WrapperPlayServerDestroyEntities(ids));
        shown.remove(uuid);
        players.remove(uuid);
        unpainted.remove(uuid);
    }

    void forget(UUID uuid) {
        lit.remove(uuid);
        unpainted.remove(uuid);
        shown.remove(uuid);
        players.remove(uuid);
    }

    void remove() {
        for (Player player : new ArrayList<>(players.values())) hide(player, player.getUniqueId());
        shown.clear();
        players.clear();
        for (int id : ids) targets.remove(id, name);
    }

    private void send(Player player, PacketWrapper<?> packet) {
        if (ids.length == 0 || !PacketDisplay.reachable(player)) return;
        if (counter != null) counter.add(1L);
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }
}
