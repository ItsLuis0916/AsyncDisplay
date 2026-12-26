package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.life.GlowColors;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.pose.EntityPose;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.IdlePool;
import dev.luis.asyncDisplay.npc.LegacySkin;
import dev.luis.asyncDisplay.npc.LookTurn;
import dev.luis.asyncDisplay.npc.NpcPose;
import dev.luis.asyncDisplay.npc.NpcSpec;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.rig.Clip;
import dev.luis.asyncDisplay.rig.RigPose;
import dev.luis.asyncDisplay.rig.Gear;
import dev.luis.asyncDisplay.rig.Piece;
import dev.luis.asyncDisplay.rig.RigMath;
import dev.luis.asyncDisplay.rig.RigSkins;
import dev.luis.asyncDisplay.rig.RigSpec;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.seat.SeatManager;
import dev.luis.asyncDisplay.seat.Seats;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.IntStream;

final class NpcEngine {

    record Stats(int npcs, int viewers, int rigs, int rigViewers, int rigParts, int rigPackets, long rigMicros) {
    }

    private record Facing(float body, float head, float pitch) {
    }

    private record Request(String name, UUID viewer, List<Emote> chain) {
    }

    interface Follower {
        void follow(String npc, Player viewer, double raise, float factor, int ticks,
                    BiConsumer<Player, PacketWrapper<?>> sink);
    }

    private static final float SPECK = 0.05F;
    private static final class Seen {
        private final Player player;
        private final boolean bedrock;
        private boolean bare;
        private volatile Texture own;
        private volatile SkinSource resolved;
        private long resolvedAt;
        private Texture applied;
        private boolean seated;
        private byte body;
        private byte head;
        private byte pitch;
        private Emote emote;
        private long emoteStarted;
        private long emoteTick;
        private long soundTick = -1L;
        private final ArrayDeque<Emote> queue = new ArrayDeque<>();
        private RigPose pose;
        private RigPose from;
        private long blendStarted;
        private boolean sneaking;
        private Overlay overlay = Overlay.NONE;
        private double lift;
        private float factor = 1.0F;
        private float followed = 1.0F;
        private int rigTicks;
        private float grownFrom = 1.0F;
        private int grown;
        private RigSkins.Parts rig;
        private RigMath.Placement[] placed;
        private final EnumSet<Gear> worn = EnumSet.noneOf(Gear.class);
        private int rigShown;
        private boolean far;
        private boolean away;
        private long rigSent;
        private float aimBody;
        private float aimHead;
        private float aimPitch;
        private float turn;
        private long turned;
        private float drop;

        private Seen(Player player, boolean bedrock) {
            this.player = player;
            this.bedrock = bedrock;
        }
    }

    private static final class Live {
        private final int id = EntityIds.next();
        private final int seatId = EntityIds.next();
        private final UUID uuid = UUID.randomUUID();
        private final UUID seatUuid = UUID.randomUUID();
        private final String profile = "ad" + Integer.toHexString(id);
        private final Map<UUID, Seen> viewers = new ConcurrentHashMap<>();
        private DisplayObject source;
        private volatile NpcSpec spec;
        private volatile World world;
        private EntityType type;
        private boolean human;
        private boolean living;
        private List<Equipment> equipment;
        private final Map<Gear, com.github.retrooper.packetevents.protocol.item.ItemStack> gear =
                new EnumMap<>(Gear.class);
        private WalkPath path;
        private long started;
        private long idled;
        private long refreshed;
        private PacketBoard board;
        private PacketBoard flat;
        private HitBox hit;
        private double width;
        private double height;
        private double seatedHeight;
        private float scale;
        private float yaw;
        private float pitch;
        private boolean held;
        private double x;
        private double y;
        private double z;
        private volatile Position current;
        private volatile BoundingBox box;
        private volatile Target target;
        private RigSpec rig;
        private RigBody body;
        private boolean walking;
        private double walked;
        private String idle;
        private long idleSince;
        private long pooled;
        private String seat;
        private boolean mounted;
    }

    private static final Piece[] PIECES = Piece.values();
    private static final long EARLY_MILLIS = 25L;

    private static final String BEDROCK_SUFFIX = "~b";
    private static final double MOVE_UNIT = 4096.0D;
    private static final double MAX_STEP = 7.5D;
    private static final long MILLIS_PER_TICK = 50L;
    private static final int IDX_FLAGS = 0;
    private static final int IDX_SILENT = 4;
    private static final int IDX_NO_GRAVITY = 5;
    private static final int IDX_POSE = 6;
    private static final int IDX_SKIN_PARTS = 16;
    private static final byte FLAG_SNEAK = 0x02;
    private static final byte FLAG_SWIM = 0x10;
    private static final byte FLAG_GLOW = 0x40;

    private final Plugin plugin;
    private final Settings settings;
    private final ObjectStore store;
    private final SkinService skins;
    private final Map<Integer, String> targets;

    private final Map<String, Live> live = new ConcurrentHashMap<>();
    private final Map<String, Size> sizes = new ConcurrentHashMap<>();
    private final Set<String> prepared = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<Request> requests = new ConcurrentLinkedQueue<>();
    private final Outbox outbox;
    private final PacketCounter packets = new PacketCounter();
    private final PacketCounter rigPackets = new PacketCounter();
    private final PacketCounter rigNanos = new PacketCounter();
    private final float maxHeadYaw;
    private final float bodyTurn;
    private final Map<Emote, Emote.Timing> timings = new ConcurrentHashMap<>();
    private final int lookTicks;
    private final double eyeHeight;
    private final double nameGap;
    private final int glowAlpha;
    private final int growTicks;
    private final RigAnimator rigs;
    private long ticks;
    private long now;
    private Follower followers = (npc, viewer, raise, factor, span, sink) -> {
    };
    private EntityBudget budget = new EntityBudget(EntityBudget.Rules.OFF);

    NpcEngine(Plugin plugin, Settings settings, ObjectStore store, SkinService skins, Map<Integer, String> targets,
              Outbox wire) {
        this.outbox = new Outbox(wire::addAll);
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        this.skins = skins;
        this.targets = targets;
        this.lookTicks = settings.lookTicks();
        this.eyeHeight = settings.eyeHeight();
        this.nameGap = settings.nameGap();
        this.maxHeadYaw = settings.maxHeadYaw();
        this.bodyTurn = settings.bodyTurnPerTick();
        LifeSettings life = LifeSettings.read(settings.file());
        this.glowAlpha = life.glowTextAlpha();
        this.growTicks = life.attributeScaleTicks();
        this.rigs = new RigAnimator(plugin, settings, skins);
        for (Emote emote : Emote.values()) timings.put(emote, settings.emoteTiming(emote));
    }

    void followers(Follower follower) {
        this.followers = follower;
    }

    void budget(EntityBudget budget) {
        this.budget = budget;
    }

    Map<String, EntityBudget.Item> budgetItems() {
        Map<String, EntityBudget.Item> items = new HashMap<>();
        for (Map.Entry<String, Live> named : live.entrySet()) {
            Live entry = named.getValue();
            int extra = entry.board.rowCount() + (entry.hit == null ? 0 : 1);
            int near = entry.rig == null ? 1 : 1 + PIECES.length + entry.gear.size();
            double lod = rigs.settings().lodDistance();
            double tall = entry.height * entry.scale;
            items.put(named.getKey(), new EntityBudget.Item(named.getKey(), entry.world, entry.x, entry.y + tall / 2.0D,
                    entry.z, Math.max(tall, entry.width * entry.scale), entry.spec.style().viewDistance(), near + extra,
                    1 + extra, entry.rig == null || lod <= 0.0D ? Double.MAX_VALUE : lod));
        }
        return items;
    }

    private boolean sees(Live entry, Seen seen, Viewer viewer) {
        double half = entry.height * entry.scale / 2.0D;
        boolean sees = ViewCone.sees(viewer.eye(), entry.world, entry.x, entry.y + half, entry.z,
                Math.max(half, entry.width * entry.scale), !seen.away);
        seen.away = !sees;
        return sees;
    }

    double nameTop(String name) {
        Live entry = live.get(name);
        if (entry == null) return 0.0D;
        int lines = Math.max(entry.spec.name().size(), entry.spec.bedrockText().size());
        return NpcSpec.nameTop(entry.height, nameGap, lines, settings.rowHeight(), entry.scale);
    }

    void tick(Map<UUID, Viewer> online, Map<String, HologramEngine.Preview> previews, List<UUID> resets,
              long now, boolean rangeTick) {
        ticks += settings.tickPeriod();
        this.now = now;
        forget(online, resets);

        for (Iterator<Map.Entry<String, Live>> iterator = live.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Live> entry = iterator.next();
            DisplayObject object = store.get(entry.getKey());
            if (object != null && object.type() == ObjectType.NPC) continue;
            drop(entry.getValue());
            iterator.remove();
        }

        for (DisplayObject object : store.all()) {
            if (object.type() != ObjectType.NPC) continue;
            try {
                update(object, previews.get(object.name()), online, now, rangeTick);
            } catch (RuntimeException exception) {
                Live broken = live.remove(object.name());
                if (broken != null) drop(broken);
            }
        }

        if (rangeTick) {
            for (Live entry : live.values()) warm(entry);
        }

        Request request;
        while ((request = requests.poll()) != null) {
            Live entry = live.get(request.name());
            if (entry == null) continue;
            for (Map.Entry<UUID, Seen> seen : entry.viewers.entrySet()) {
                if (request.viewer() == null || request.viewer().equals(seen.getKey())) {
                    start(seen.getValue(), request.chain(), now);
                }
            }
        }
        packets.add(outbox.flush());
        rigPackets.roll();
        rigNanos.roll();
    }

    private void forget(Map<UUID, Viewer> online, List<UUID> resets) {
        for (Live entry : live.values()) {
            for (UUID uuid : resets) {
                Seen seen = entry.viewers.remove(uuid);
                ViewerReset.guard(() -> {
                    if (seen != null) despawn(entry, seen);
                    entry.board.forgetViewer(uuid);
                    if (entry.flat != null) entry.flat.forgetViewer(uuid);
                    if (entry.hit != null) entry.hit.forget(uuid, outbox);
                });
            }
            entry.viewers.keySet().removeIf(uuid -> !online.containsKey(uuid));
        }
    }

    private void update(DisplayObject object, HologramEngine.Preview preview, Map<UUID, Viewer> online,
                        long now, boolean rangeTick) {
        String name = object.name();
        Live entry = live.get(name);
        String worldName = preview == null ? object.position().world() : preview.position().world();
        World world = Bukkit.getWorld(worldName);
        if (entry != null && (entry.source != object || entry.world != world)) {
            live.remove(name);
            drop(entry);
            entry = null;
        }
        if (world == null) return;
        boolean fresh = entry == null;
        if (fresh) {
            entry = create(object, world, now);
            if (entry == null) return;
        }

        NpcSpec spec = entry.spec;
        Position position = object.position();
        Seats.Spot spot = mount(entry, worldName);
        if (preview != null) {
            position = preview.position();
        } else if (entry.path != null) {
            WalkPath.Sample sample = entry.path.at(now - entry.started);
            position = new Position(worldName, sample.x(), sample.y(), sample.z(), sample.yaw(), 0.0F);
        } else if (spot != null) {
            position = new Position(worldName, spot.x(), spot.y() - settings.seatNpcDrop(entry.rig != null),
                    spot.z(), spot.yaw(), 0.0F);
        }
        float scale = preview == null ? spec.style().scale() : preview.scale();

        double dx = 0.0D;
        double dy = 0.0D;
        double dz = 0.0D;
        boolean jump = false;
        if (fresh) {
            entry.x = position.x();
            entry.y = position.y();
            entry.z = position.z();
        } else {
            dx = Math.round((position.x() - entry.x) * MOVE_UNIT) / MOVE_UNIT;
            dy = Math.round((position.y() - entry.y) * MOVE_UNIT) / MOVE_UNIT;
            dz = Math.round((position.z() - entry.z) * MOVE_UNIT) / MOVE_UNIT;
            jump = Math.abs(dx) > MAX_STEP || Math.abs(dy) > MAX_STEP || Math.abs(dz) > MAX_STEP;
            entry.x = jump ? position.x() : entry.x + dx;
            entry.y = jump ? position.y() : entry.y + dy;
            entry.z = jump ? position.z() : entry.z + dz;
        }
        boolean turned = !fresh && entry.seat != null && entry.yaw != position.yaw();
        entry.yaw = position.yaw();
        entry.pitch = position.pitch();
        entry.held = preview != null;
        boolean moved = turned || dx != 0.0D || dy != 0.0D || dz != 0.0D;
        if (entry.rig != null) {
            entry.walking = moved && !jump && preview == null && entry.path != null;
            if (entry.walking) entry.walked += Math.sqrt(dx * dx + dz * dz);
        }
        boolean resized = !fresh && entry.scale != scale;
        entry.scale = scale;

        if (moved || resized || fresh) {
            double tall = entry.height * scale;
            double half = entry.width * scale / 2.0D;
            entry.current = new Position(worldName, entry.x, entry.y, entry.z, entry.yaw, entry.pitch);
            entry.box = new BoundingBox(entry.x - half, entry.y, entry.z - half,
                    entry.x + half, entry.y + tall, entry.z + half);
            entry.target = new Target(world, entry.box, spec.style().viewDistance());
        }

        for (Seen seen : entry.viewers.values()) {
            if (resized && entry.living && seen.rig == null) outbox.add(seen.player, scale(entry, seen.factor));
            if (moved) move(entry, seen, dx, dy, dz, jump);
        }

        boolean check = rangeTick || fresh;
        if (check) range(entry, online, now);
        if (spec.idle() != null && now - entry.idled >= spec.idleMillis()) {
            entry.idled = now;
            for (Seen seen : entry.viewers.values()) {
                if (seen.emote == null) start(seen, List.of(spec.idle()), now);
            }
        }
        if (spec.pool() != null && now >= entry.pooled) pool(entry, spec.pool(), now);
        if (!check && !moved && !resized && preview == null && entry.path == null
                && allBeyond(entry, online, settings.boardAnimateDistance())) return;
        for (Map.Entry<UUID, Seen> viewing : entry.viewers.entrySet()) {
            Viewer viewer = online.get(viewing.getKey());
            if (viewer != null) animate(entry, viewing.getValue(), viewer, now, check);
        }

        names(entry, online, now, check, fresh || resized);
        for (Seen seen : entry.viewers.values()) {
            follow(entry, seen, NpcSpec.followTicks(seen.rig != null, seen.rigTicks, seen.factor, seen.followed,
                    settings.moveTicks()));
        }

        if (entry.hit != null && (check || moved || resized)) {
            Map<UUID, Player> players = new HashMap<>();
            entry.viewers.forEach((uuid, seen) -> players.put(uuid, seen.player));
            float padding = settings.hitboxPadding();
            entry.hit.sync(players, entry.x, entry.y, entry.z,
                    (float) (entry.width * scale) + padding, (float) (entry.height * scale) + padding, outbox);
        }
    }

    private Live create(DisplayObject object, World world, long now) {
        NpcSpec spec = NpcSpec.read(object.config(), settings.defaultViewDistance(), settings.pathSpeed());
        org.bukkit.entity.EntityType type = HologramEngine.entity(spec.entity());
        if (type == null) return null;
        Live entry = new Live();
        entry.source = object;
        entry.spec = spec;
        entry.world = world;
        entry.human = type == org.bukkit.entity.EntityType.PLAYER;
        entry.living = entry.human
                || type.getEntityClass() != null && LivingEntity.class.isAssignableFrom(type.getEntityClass());
        entry.type = entry.human ? EntityTypes.PLAYER : SpigotConversionUtil.fromBukkitEntityType(type);
        entry.equipment = equipment(spec);
        entry.gear.clear();
        RigSpec rig = RigSpec.read(object.config(), rigs.settings().idle());
        if (rig.enabled() && entry.human) {
            entry.rig = rig;
            entry.body = new RigBody();
            entry.body.owner(object.name());
            spec.equipment().forEach((name, raw) -> {
                org.bukkit.inventory.ItemStack item = HologramEngine.item(raw);
                Gear gear = Gear.of(name, item.getType().isBlock());
                if (gear != null) entry.gear.put(gear, SpigotConversionUtil.fromBukkitItemStack(item));
            });
        }
        entry.seat = spec.points().size() > 1 ? null : Seats.normalize(object.config().getString(Seats.KEY));
        entry.started = now;
        entry.idled = now;
        entry.idle = rig.idle();
        entry.idleSince = now;
        if (spec.pool() != null) entry.pooled = now + spec.pool().gap(ThreadLocalRandom.current().nextDouble());
        entry.scale = spec.style().scale();
        double[] size = settings.npcSize(type.name());
        entry.width = spec.width() > 0.0D ? spec.width() : size[0];
        entry.height = spec.bodyHeight(size[1], settings.poseHeight(spec.pose().name()));
        entry.seatedHeight = spec.bodyHeight(size[1], settings.poseHeight(NpcPose.SITTING.name()));
        if (spec.points().size() > 1) {
            entry.path = new WalkPath(spec.points(), spec.speed(), spec.mode(), object.position().yaw());
        }
        Location origin = object.position().toLocation(world);
        entry.board = new PacketBoard(plugin, object.name(), origin, false, settings.bedrockSpacing());
        entry.board.moveTicks(settings.moveTicks());
        entry.board.style(spec.style());
        entry.board.glowAlpha(glowAlpha);
        entry.board.counter(packets);
        entry.board.lod(settings.textLod());
        String admitted = object.name();
        entry.board.admit(uuid -> budget.allows(uuid, admitted));
        if (settings.bedrockEnabled() && spec.bedrockVisible()) {
            entry.flat = new PacketBoard(plugin, object.name() + BEDROCK_SUFFIX, origin, true,
                    settings.bedrockSpacing());
            entry.flat.style(spec.style());
            entry.flat.admit(uuid -> ApiHooks.sees(uuid, admitted));
            entry.flat.counter(packets);
            entry.flat.bedrockPop(BedrockPop.read(settings.file()));
        }
        boolean touch = object.yaml().contains(Reaction.KEY) && Reaction.clicks(object.config());
        entry.hit = touch ? new HitBox(targets, object.name()) : null;
        targets.put(entry.id, object.name());
        ClientCost.own(entry, entry.id, object.name(), false);
        ClientCost.own(entry, entry.seatId, object.name(), false);
        live.put(object.name(), entry);
        return entry;
    }

    private static List<Equipment> equipment(NpcSpec spec) {
        List<Equipment> result = new ArrayList<>();
        spec.equipment().forEach((slot, raw) -> result.add(new Equipment(slot(slot),
                SpigotConversionUtil.fromBukkitItemStack(HologramEngine.item(raw)))));
        return result;
    }

    private static EquipmentSlot slot(String name) {
        return switch (name) {
            case "off-hand" -> EquipmentSlot.OFF_HAND;
            case "helmet" -> EquipmentSlot.HELMET;
            case "chestplate" -> EquipmentSlot.CHEST_PLATE;
            case "leggings" -> EquipmentSlot.LEGGINGS;
            case "boots" -> EquipmentSlot.BOOTS;
            default -> EquipmentSlot.MAIN_HAND;
        };
    }

    private void range(Live entry, Map<UUID, Viewer> online, long now) {
        double limit = (double) entry.spec.style().viewDistance() * entry.spec.style().viewDistance();
        Location at = new Location(entry.world, entry.x, entry.y, entry.z);
        for (Map.Entry<UUID, Viewer> viewing : online.entrySet()) {
            Viewer viewer = viewing.getValue();
            boolean should = viewer.eye().getWorld() == entry.world && viewer.eye().distanceSquared(at) <= limit
                    && (entry.spec.bedrockVisible() || !viewer.bedrock())
                    && budget.allows(viewing.getKey(), entry.source.name())
                    && ApiHooks.sees(viewing.getKey(), entry.source.name());
            Seen seen = entry.viewers.get(viewing.getKey());
            if (should && seen == null) {
                seen = new Seen(viewer.player(), viewer.bedrock());
                seen.far = far(entry, seen, viewer);
                entry.viewers.put(viewing.getKey(), seen);
                resolve(entry, seen, now);
                spawn(entry, seen, texture(entry, seen));
            } else if (!should && seen != null) {
                entry.viewers.remove(viewing.getKey());
                despawn(entry, seen);
            }
        }
    }

    private void resolve(Live entry, Seen seen, long now) {
        SkinSource source = entry.spec.skin();
        if (!entry.human) return;
        if (source.type() == SkinSource.Type.VIEWER) {
            if (seen.resolvedAt != 0L) return;
            seen.resolvedAt = now;
            seen.player.getScheduler().run(plugin, task -> seen.player.getPlayerProfile().getProperties().stream()
                    .filter(property -> property.getName().equals("textures"))
                    .findFirst()
                    .ifPresent(property -> seen.own = new Texture(property.getValue(), property.getSignature())), null);
        } else if (source.type() == SkinSource.Type.TEMPLATE
                && now - seen.resolvedAt >= settings.placeholderRefreshMillis()) {
            seen.resolvedAt = now;
            seen.player.getScheduler().run(plugin,
                    Perf.main(task -> seen.resolved = SkinSource.parse(Placeholders.apply(seen.player, source.value()))), null);
        }
    }

    private Texture texture(Live entry, Seen seen) {
        if (!entry.human) return null;
        SkinSource source = entry.spec.skin();
        return switch (source.type()) {
            case VIEWER -> seen.own;
            case TEMPLATE -> {
                SkinSource resolved = seen.resolved;
                yield resolved == null ? null : skins.get(resolved);
            }
            case NAME, URL, MINESKIN -> skins.get(source);
            case NONE -> null;
        };
    }

    private void spawn(Live entry, Seen seen, Texture texture) {
        RigSkins.Parts parts = rigParts(entry, seen, texture);
        Size pinned = sizes.get(entry.source.name());
        if (pinned != null) seen.factor = parts != null ? pinned.factor() : whole(pinned.factor());
        seen.turn = 0.0F;
        seen.turned = now;
        if (parts != null) {
            long started = System.nanoTime();
            spawnRig(entry, seen, texture, parts);
            rigNanos.add(System.nanoTime() - started);
            return;
        }
        Player player = seen.player;
        NpcSpec spec = entry.spec;
        seen.applied = texture;
        seen.bare = bare(seen, texture);
        seen.seated = false;
        if (entry.human) {
            List<TextureProperty> properties = texture == null ? List.of()
                    : List.of(new TextureProperty("textures", texture.value(), texture.signature()));
            outbox.add(player, new WrapperPlayServerPlayerInfoUpdate(
                    EnumSet.of(WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                            WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED),
                    new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                            new UserProfile(entry.uuid, entry.profile, properties), false, 0,
                            GameMode.SURVIVAL, null, null)));
        }
        NamedTextColor color = GlowColors.nearest(spec.glowColor());
        outbox.add(player, new WrapperPlayServerTeams(entry.profile, WrapperPlayServerTeams.TeamMode.CREATE,
                team(color), entry.human ? entry.profile : entry.uuid.toString()));
        seen.body = angle(entry.yaw);
        seen.head = seen.body;
        seen.pitch = angle(entry.pitch);
        outbox.add(player, new WrapperPlayServerSpawnEntity(entry.id, Optional.of(entry.uuid), entry.type,
                new Vector3d(entry.x, entry.y, entry.z), entry.pitch, entry.yaw, entry.yaw, 0, Optional.empty()));
        outbox.add(player, new WrapperPlayServerEntityMetadata(entry.id, metadata(entry, seen)));
        outbox.add(player, new WrapperPlayServerEntityHeadLook(entry.id, entry.yaw));
        if (!entry.equipment.isEmpty()) {
            outbox.add(player, new WrapperPlayServerEntityEquipment(entry.id, entry.equipment));
        }
        if (entry.living && entry.scale * seen.factor != 1.0F) outbox.add(player, scale(entry, seen.factor));
        seen.lift = 0.0D;
        if (sitting(entry)) seat(entry, seen, true);
        raise(entry, seen);
        if (seen.overlay.glow() != null) glow(entry, seen);
    }

    void show(String name, UUID viewer, Overlay overlay) {
        Live entry = live.get(name);
        Seen seen = entry == null ? null : entry.viewers.get(viewer);
        if (seen == null) return;
        Overlay old = seen.overlay;
        seen.overlay = overlay;
        if (!Objects.equals(old.glow(), overlay.glow())) glow(entry, seen);
        raise(entry, seen);
        follow(entry, seen, settings.moveTicks());
        if (old.scale() != overlay.scale()) {
            seen.grownFrom = seen.factor;
            seen.grown = 0;
        }
        if (!Objects.equals(old.text(), overlay.text())) entry.board.show(seen.player, overlay.textOnly(), outbox::add);
        if (entry.flat != null) entry.flat.show(seen.player, overlay.textOnly(), outbox::add);
    }

    Object handle(String name, UUID viewer) {
        Live entry = live.get(name);
        return entry == null ? null : entry.viewers.get(viewer);
    }

    Target target(String name) {
        Live entry = live.get(name);
        return entry == null ? null : entry.target;
    }

    boolean clickable(String name) {
        Live entry = live.get(name);
        return entry != null && entry.hit != null;
    }

    void clickables(Consumer<String> sink) {
        live.forEach((name, entry) -> {
            if (entry.hit != null) sink.accept(name);
        });
    }


    void flush() {
        packets.add(outbox.flush());
    }

    PacketCounter packets() {
        return packets;
    }

    long queued() {
        return packets.pending() + outbox.size();
    }

    private void raise(Live entry, Seen seen) {
        double wanted = Math.round(seen.overlay.lift() * MOVE_UNIT) / MOVE_UNIT;
        if (wanted == seen.lift) return;
        outbox.add(seen.player, new WrapperPlayServerEntityRelativeMoveAndRotation(
                seen.seated ? entry.seatId : entry.id, 0.0D, wanted - seen.lift, 0.0D,
                seen.body * 360.0F / 256.0F, seen.pitch * 360.0F / 256.0F, true));
        seen.lift = wanted;
    }

    private void glow(Live entry, Seen seen) {
        if (seen.rig != null) {
            for (int slot : slots(seen, seen.rigShown)) {
                rigSend(seen, entry.body.glow(slot, glowing(entry, seen), glowColor(entry, seen)));
            }
            return;
        }
        String color = seen.overlay.glow();
        NamedTextColor named = GlowColors.nearest(color == null ? entry.spec.glowColor() : color);
        outbox.add(seen.player, new WrapperPlayServerTeams(entry.profile, WrapperPlayServerTeams.TeamMode.UPDATE,
                team(named), List.of()));
        List<EntityData<?>> data = metadata(entry, seen);
        if (color != null) {
            data.set(0, new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE,
                    (byte) ((Byte) data.get(0).getValue() | FLAG_GLOW)));
        }
        outbox.add(seen.player, new WrapperPlayServerEntityMetadata(entry.id, data));
    }

    private static WrapperPlayServerTeams.ScoreBoardTeamInfo team(NamedTextColor color) {
        return new WrapperPlayServerTeams.ScoreBoardTeamInfo(Component.empty(), Component.empty(), Component.empty(),
                WrapperPlayServerTeams.NameTagVisibility.NEVER, WrapperPlayServerTeams.CollisionRule.NEVER,
                color == null ? NamedTextColor.WHITE : color, WrapperPlayServerTeams.OptionData.NONE);
    }

    private boolean bare(Seen seen, Texture texture) {
        return seen.bedrock && texture != null && skins.bareHead(texture);
    }

    private static List<EntityData<?>> metadata(Live entry, Seen seen) {
        NpcSpec spec = entry.spec;
        byte flags = 0;
        if (spec.glowing()) flags |= FLAG_GLOW;
        if (spec.pose() == NpcPose.SNEAKING || seen.sneaking) flags |= FLAG_SNEAK;
        if (spec.pose() == NpcPose.SWIMMING) flags |= FLAG_SWIM;
        EntityPose pose = seen.sneaking ? EntityPose.CROUCHING : switch (spec.pose()) {
            case SNEAKING -> EntityPose.CROUCHING;
            case SLEEPING -> EntityPose.SLEEPING;
            case SWIMMING -> EntityPose.SWIMMING;
            case STANDING, SITTING -> EntityPose.STANDING;
        };
        List<EntityData<?>> data = new ArrayList<>(5);
        data.add(new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE, flags));
        data.add(new EntityData<>(IDX_SILENT, EntityDataTypes.BOOLEAN, true));
        data.add(new EntityData<>(IDX_NO_GRAVITY, EntityDataTypes.BOOLEAN, true));
        data.add(new EntityData<>(IDX_POSE, EntityDataTypes.ENTITY_POSE, pose));
        if (entry.human) data.add(new EntityData<>(IDX_SKIN_PARTS, EntityDataTypes.BYTE,
                LegacySkin.skinParts(seen.bare)));
        return data;
    }

    private static WrapperPlayServerUpdateAttributes scale(Live entry, float factor) {
        return new WrapperPlayServerUpdateAttributes(entry.id, List.of(new WrapperPlayServerUpdateAttributes.Property(
                Attributes.SCALE, entry.scale * factor, new ArrayList<>())));
    }

    private void seat(Live entry, Seen seen, boolean sit) {
        if (seen.seated == sit) return;
        seen.seated = sit;
        Player player = seen.player;
        if (sit) {
            outbox.add(player, new WrapperPlayServerSpawnEntity(entry.seatId, Optional.of(entry.seatUuid),
                    EntityTypes.ITEM_DISPLAY,
                    new Vector3d(entry.x, entry.y + settings.sitOffset() + seen.lift, entry.z),
                    0.0F, entry.yaw, entry.yaw, 0, Optional.empty()));
            outbox.add(player, new WrapperPlayServerSetPassengers(entry.seatId, new int[]{entry.id}));
        } else {
            outbox.add(player, new WrapperPlayServerSetPassengers(entry.seatId, new int[0]));
            outbox.add(player, new WrapperPlayServerDestroyEntities(entry.seatId));
            outbox.add(player, teleport(entry.id, entry.x, entry.y + seen.lift, entry.z, entry.yaw, entry.pitch));
        }
    }

    private static WrapperPlayServerEntityTeleport teleport(int id, double x, double y, double z, float yaw,
                                                            float pitch) {
        return new WrapperPlayServerEntityTeleport(id, new Vector3d(x, y, z), yaw, pitch, true);
    }

    private void move(Live entry, Seen seen, double dx, double dy, double dz, boolean jump) {
        int id = seen.seated ? entry.seatId : entry.id;
        float yaw = seen.body * 360.0F / 256.0F;
        float pitch = seen.pitch * 360.0F / 256.0F;
        if (jump) {
            double height = (seen.seated ? entry.y + settings.sitOffset() : entry.y) + seen.lift;
            outbox.add(seen.player, teleport(id, entry.x, height, entry.z, yaw, pitch));
        } else {
            outbox.add(seen.player,
                    new WrapperPlayServerEntityRelativeMoveAndRotation(id, dx, dy, dz, yaw, pitch, true));
        }
    }

    private void despawn(Live entry, Seen seen) {
        Player player = seen.player;
        if (seen.rig != null) {
            rigSend(seen, new WrapperPlayServerDestroyEntities(entry.id));
            if (seen.rigShown > 0) rigSend(seen, entry.body.destroy(slots(seen, seen.rigShown)));
            seen.worn.clear();
            seen.rig = null;
            seen.rigShown = 0;
            seen.seated = false;
            return;
        }
        outbox.add(player, seen.seated
                ? new WrapperPlayServerDestroyEntities(entry.id, entry.seatId)
                : new WrapperPlayServerDestroyEntities(entry.id));
        seen.seated = false;
        outbox.add(player, new WrapperPlayServerTeams(entry.profile, WrapperPlayServerTeams.TeamMode.REMOVE,
                Optional.empty()));
        if (entry.human) outbox.add(player, new WrapperPlayServerPlayerInfoRemove(entry.uuid));
    }

    private void animate(Live entry, Seen seen, Viewer viewer, long now, boolean check) {
        NpcSpec spec = entry.spec;
        emoteSounds(entry, seen, viewer, now);
        if (check) {
            resolve(entry, seen, now);
            Texture wanted = texture(entry, seen);
            boolean far = far(entry, seen, viewer);
            if (wanted != null && !wanted.equals(seen.applied) || far != seen.far) {
                seen.far = far;
                despawn(entry, seen);
                spawn(entry, seen, wanted == null ? seen.applied : wanted);
            } else if (seen.rig == null && !sizes.containsKey(entry.source.name())
                    && rigParts(entry, seen, seen.applied) != null) {
                despawn(entry, seen);
                spawn(entry, seen, seen.applied);
            } else if (bare(seen, seen.applied) != seen.bare) {
                seen.bare = !seen.bare;
                glow(entry, seen);
            }
        }
        if (!check && seen.rig == null && beyond(entry, viewer, settings.boardAnimateDistance())) return;
        if (seen.rig != null) {
            long started = System.nanoTime();
            rigAnimate(entry, seen, viewer, now);
            rigNanos.add(System.nanoTime() - started);
            return;
        }

        boolean sit = sitting(entry);
        float offset = 0.0F;
        float nod = 0.0F;
        boolean crouch = false;
        boolean looking = sees(entry, seen, viewer);
        if (seen.emote != null) {
            long tick = Math.max(0L, now - seen.emoteStarted) / MILLIS_PER_TICK;
            Emote.Frame frame = seen.emote.frame(timings.computeIfAbsent(seen.emote, settings::emoteTiming),
                    seen.emoteTick, tick);
            seen.emoteTick = tick;
            if (frame.done()) {
                next(seen, now);
            } else {
                sit |= frame.sit();
                offset = frame.yawOffset();
                nod = frame.pitchOffset();
                crouch = frame.sneak();
                if (frame.swing() && entry.living && looking) {
                    outbox.add(seen.player, new WrapperPlayServerEntityAnimation(entry.id,
                            WrapperPlayServerEntityAnimation.EntityAnimationType.SWING_MAIN_ARM));
                }
            }
        }
        seat(entry, seen, sit);
        sneak(entry, seen, crouch);
        grow(entry, seen);

        if (!looking || ticks % lookTicks >= settings.tickPeriod()) return;
        Facing facing = face(entry, seen, viewer, offset);
        float body = facing.body();
        float head = facing.head();
        float pitch = facing.pitch() + nod;
        if (angle(body) != seen.body || angle(pitch) != seen.pitch) {
            seen.body = angle(body);
            seen.pitch = angle(pitch);
            outbox.add(seen.player, new WrapperPlayServerEntityRotation(entry.id, body, pitch, true));
        }
        if (angle(head) != seen.head) {
            seen.head = angle(head);
            outbox.add(seen.player, new WrapperPlayServerEntityHeadLook(entry.id, head));
        }
    }

    private void emoteSounds(Live entry, Seen seen, Viewer viewer, long now) {
        if (seen.emote == null) return;
        Sounds sounds = Sounds.get();
        if (!sounds.emotes()) return;
        Clip clip = rigs.clip(seen.emote.key());
        if (clip == null || clip.sounds().isEmpty()) return;
        long tick = Math.max(0L, now - seen.emoteStarted) / MILLIS_PER_TICK;
        long last = seen.soundTick;
        if (tick <= last) return;
        seen.soundTick = tick;
        Location at = new Location(entry.world, entry.x, entry.y + entry.height * entry.scale / 2.0D, entry.z);
        for (SoundCue cue : clip.sounds().due(last, tick, clip.length(), clip.loop())) {
            sounds.playNear(seen.player, viewer.eye(), at, cue);
        }
    }

    private static boolean allBeyond(Live entry, Map<UUID, Viewer> online, double distance) {
        if (distance <= 0.0D || entry.viewers.isEmpty()) return false;
        for (UUID uuid : entry.viewers.keySet()) {
            Viewer viewer = online.get(uuid);
            if (viewer == null || !beyond(entry, viewer, distance)) return false;
        }
        return true;
    }

    private static boolean beyond(Live entry, Viewer viewer, double distance) {
        if (distance <= 0.0D || viewer.eye().getWorld() != entry.world) return false;
        double dx = viewer.eye().getX() - entry.x;
        double dy = viewer.eye().getY() - entry.y;
        double dz = viewer.eye().getZ() - entry.z;
        return dx * dx + dy * dy + dz * dz > distance * distance;
    }

    private static Seats.Spot mount(Live entry, String world) {
        Seats.Spot spot = entry.seat == null ? null : SeatManager.resolve(entry.seat);
        entry.mounted = spot != null && spot.world().equals(world);
        return entry.mounted ? spot : null;
    }

    private static boolean sitting(Live entry) {
        return entry.spec.pose() == NpcPose.SITTING || entry.mounted;
    }

    private String sitClip(Live entry) {
        if (!entry.mounted) return rigs.settings().sitting();
        String clip = settings.seatRigClip();
        return rigs.clip(clip) == null ? rigs.settings().sitting() : clip;
    }

    private boolean far(Live entry, Seen seen, Viewer viewer) {
        return entry.rig != null && !seen.bedrock
                && rigs.far(viewer.eye(), entry.world, entry.x, entry.y, entry.z, seen.far);
    }

    private void warm(Live entry) {
        if (entry.rig == null || !entry.human) return;
        SkinSource source = entry.spec.skin();
        if (!source.loadable()) return;
        Texture texture = skins.get(source);
        if (texture != null) rigs.parts(texture, entry.rig.model(), entry.source.name());
    }

    private RigSkins.Parts rigParts(Live entry, Seen seen, Texture texture) {
        if (entry.rig == null || seen.bedrock || seen.far || texture == null) return null;
        return rigs.parts(texture, entry.rig.model(), entry.source.name());
    }

    private void spawnRig(Live entry, Seen seen, Texture texture, RigSkins.Parts parts) {
        seen.applied = texture;
        seen.rig = parts;
        seen.bare = false;
        seen.seated = false;
        seen.lift = 0.0D;
        seen.rigShown = 0;
        seen.rigSent = 0L;
        seen.placed = new RigMath.Placement[PIECES.length + Gear.values().length];
        seen.worn.clear();
        seen.aimBody = entry.yaw;
        seen.aimHead = entry.yaw;
        seen.aimPitch = entry.pitch;
        rigSend(seen, RigBody.root(entry.id, entry.uuid, entry.x, entry.y, entry.z));
        rigSend(seen, RigBody.rootData(entry.id, settings.moveTicks()));
        rigShow(entry, seen);
        raise(entry, seen);
    }

    private void rigShow(Live entry, Seen seen) {
        RigMath.Placement[] placements = rigPlacements(entry, seen);
        for (int i = 0; i < PIECES.length; i++) {
            rigPart(entry, seen, i, rigs.head(seen.rig.textures().get(PIECES[i])), RigBody.NO_TRANSFORM,
                    placements[i]);
        }
        entry.gear.forEach((gear, item) -> {
            if (!seen.worn.add(gear)) return;
            int slot = RigMath.slot(gear);
            rigPart(entry, seen, slot, item,
                    HologramEngine.itemTransform(rigs.settings().gear().get(gear).display()), placements[slot]);
        });
        seen.rigShown = PIECES.length;
        rigSend(seen, entry.body.passengers(entry.id, slots(seen, seen.rigShown)));
    }

    private void rigPart(Live entry, Seen seen, int slot,
                         com.github.retrooper.packetevents.protocol.item.ItemStack item, byte transform,
                         RigMath.Placement placement) {
        DisplayStyle style = entry.spec.style();
        rigSend(seen, entry.body.spawn(slot, entry.x, entry.y + seen.lift, entry.z));
        rigSend(seen, entry.body.data(slot, item, transform, placement, rigs.settings().viewRange(),
                style.shadowRadius(), style.shadowStrength(), glowing(entry, seen), glowColor(entry, seen),
                settings.rigCull(style.scale())));
        seen.placed[slot] = placement;
    }

    private static int[] slots(Seen seen, int count) {
        return IntStream.concat(IntStream.range(0, count), seen.worn.stream().mapToInt(RigMath::slot)).toArray();
    }

    private void rigAnimate(Live entry, Seen seen, Viewer viewer, long now) {
        boolean force = false;
        if (seen.emote != null) {
            Clip clip = rigs.clip(seen.emote.key());
            if (clip == null || clip.done((now - seen.emoteStarted) / MILLIS_PER_TICK)) {
                next(seen, now);
                force = true;
            }
        }
        int duration = rigs.settings().stepTicks() + 1;
        Size pinned = sizes.get(entry.source.name());
        float wanted = pinned == null ? seen.overlay.scale() : pinned.factor();
        if (seen.factor != wanted) {
            seen.factor = wanted;
            duration = pinned == null ? Math.max(duration, seen.overlay.ticks()) : pinned.ticks();
            force = true;
        }
        if (!force && now - seen.rigSent < rigs.stepMillis() - EARLY_MILLIS) return;
        if (!sees(entry, seen, viewer) && !force) return;
        seen.rigSent = now + (duration - rigs.settings().stepTicks() - 1) * MILLIS_PER_TICK;
        seen.rigTicks = duration;
        aim(entry, seen, viewer);
        RigMath.Placement[] placements = rigPlacements(entry, seen);
        float epsilon = rigs.settings().epsilon();
        for (int slot : slots(seen, seen.rigShown)) {
            if (placements[slot].near(seen.placed[slot], epsilon)) continue;
            seen.placed[slot] = placements[slot];
            rigSend(seen, entry.body.pose(slot, placements[slot], duration));
        }
    }

    private void rigSend(Seen seen, PacketWrapper<?> packet) {
        outbox.add(seen.player, packet);
        rigPackets.add(1);
    }

    private void aim(Live entry, Seen seen, Viewer viewer) {
        Facing facing = face(entry, seen, viewer, 0.0F);
        seen.aimBody = facing.body();
        seen.aimHead = facing.head();
        seen.aimPitch = facing.pitch();
    }

    private Facing face(Live entry, Seen seen, Viewer viewer, float glance) {
        NpcSpec spec = entry.spec;
        float target = 0.0F;
        float pitch = entry.pitch;
        boolean looking = false;
        Clip.Face facing = facing(entry, seen);
        if ((spec.look() || facing != Clip.Face.NONE) && !entry.held && viewer.eye().getWorld() == entry.world) {
            double dx = viewer.eye().getX() - entry.x;
            double dy = viewer.eye().getY() - (entry.y + entry.height * entry.scale * eyeHeight);
            double dz = viewer.eye().getZ() - entry.z;
            if (dx * dx + dy * dy + dz * dz <= spec.lookRadius() * spec.lookRadius()) {
                looking = true;
                target = LookTurn.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - entry.yaw);
                pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            }
        }
        float step = bodyTurn * Math.max(0L, now - seen.turned) / MILLIS_PER_TICK;
        seen.turned = now;
        if (entry.held) {
            seen.turn = 0.0F;
        } else if (looking && spec.lookBody()) {
            seen.turn = target;
        } else if (looking && facing == Clip.Face.BODY) {
            seen.turn = LookTurn.body(seen.turn, target, true, 0.0F, step);
        } else {
            seen.turn = LookTurn.body(seen.turn, target, looking, maxHeadYaw, step);
        }
        float base = entry.yaw + seen.overlay.spin();
        return new Facing(base + seen.turn, base + LookTurn.head(seen.turn, target + glance, maxHeadYaw), pitch);
    }

    private RigMath.Placement[] rigPlacements(Live entry, Seen seen) {
        Clip clip = seen.emote == null ? null : rigs.clip(seen.emote.key());
        long since = clip == null ? now - entry.idleSince : now - seen.emoteStarted;
        if (clip == null) {
            clip = rigs.clip(sitting(entry) ? sitClip(entry) : entry.idle);
        }
        long lead = rigs.settings().leadTicks() * MILLIS_PER_TICK;
        double tick = Math.max(0L, since + lead) / (double) MILLIS_PER_TICK;
        RigPose pose = rigs.sample(clip, tick);
        if (seen.from != null) {
            float weight = RigAnimator.blend(now + lead - seen.blendStarted, rigs.settings().blendTicks());
            if (weight >= 1.0F) seen.from = null;
            else pose.blend(seen.from, weight);
        }
        seen.pose = pose.copy();
        seen.drop = Math.min(0.0F, pose.moveY());
        return rigs.placements(pose, entry.walking, entry.walked, seen.aimBody, seen.aimHead, seen.aimPitch,
                entry.scale * seen.factor, seen.rig.slim(), maxHeadYaw, seen.overlay.tilt());
    }

    private Clip.Face facing(Live entry, Seen seen) {
        if (seen.emote == null) return Clip.Face.NONE;
        if (entry.rig != null) {
            Clip clip = rigs.clip(seen.emote.key());
            if (clip != null) return clip.face();
        }
        return rigs.face(seen.emote.key());
    }

    private void pool(Live entry, IdlePool pool, long now) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        entry.pooled = now + pool.gap(random.nextDouble());
        Emote pick = pool.pick(random.nextDouble());
        if (pick == null) return;
        Clip clip = entry.rig == null ? null : rigs.clip(pick.key());
        if (clip != null && clip.loop()) {
            if (clip.name().equals(entry.idle)) return;
            entry.idle = clip.name();
            entry.idleSince = now;
            for (Seen seen : entry.viewers.values()) {
                if (seen.emote != null || seen.pose == null) continue;
                seen.from = seen.pose.copy();
                seen.blendStarted = now;
            }
            return;
        }
        if (clip == null && pick.loop()) return;
        for (Seen seen : entry.viewers.values()) {
            if (seen.emote == null) start(seen, List.of(pick), now);
        }
    }

    private void sneak(Live entry, Seen seen, boolean crouch) {
        if (seen.sneaking == crouch || !entry.living) return;
        seen.sneaking = crouch;
        outbox.add(seen.player, new WrapperPlayServerEntityMetadata(entry.id, metadata(entry, seen)));
    }

    private static boolean glowing(Live entry, Seen seen) {
        return entry.spec.glowing() || seen.overlay.glow() != null;
    }

    private static int glowColor(Live entry, Seen seen) {
        String color = seen.overlay.glow();
        TextColor exact = GlowColors.exact(color == null ? entry.spec.glowColor() : color);
        return exact == null ? NamedTextColor.WHITE.value() : exact.value();
    }

    private record Size(float factor, int ticks) {
    }

    void size(String name, float factor, int ticks) {
        sizes.put(name, new Size(factor, ticks));
    }

    private static float whole(float factor) {
        return factor >= 0.5F ? 1.0F : SPECK;
    }

    void prepare(SkinSource source) {
        if (source == null || !source.loadable() || !prepared.add(source.key())) return;
        skins.quietly(source, found -> {
            Texture texture = found ? skins.get(source) : null;
            if (texture != null) rigs.parts(texture, RigSpec.Model.AUTO, source.key());
        });
    }

    void unsize(String name) {
        sizes.remove(name);
    }

    private void grow(Live entry, Seen seen) {
        Size pinned = sizes.get(entry.source.name());
        if (pinned != null) {
            float shown = whole(pinned.factor());
            if (seen.factor == shown || !entry.living) return;
            seen.factor = shown;
            outbox.add(seen.player, scale(entry, seen.factor));
            return;
        }
        float wanted = seen.overlay.scale();
        if (seen.factor == wanted || !entry.living) return;
        seen.grown += settings.tickPeriod();
        seen.factor = NpcSpec.grow(seen.grownFrom, wanted, seen.grown, growTicks);
        outbox.add(seen.player, scale(entry, seen.factor));
    }

    private static byte angle(float degrees) {
        return (byte) Math.round(degrees * 256.0F / 360.0F);
    }

    private static void start(Seen seen, List<Emote> chain, long now) {
        if (chain.isEmpty()) return;
        seen.queue.clear();
        seen.queue.addAll(chain.subList(1, chain.size()));
        begin(seen, chain.get(0), now);
    }

    private static void next(Seen seen, long now) {
        Emote following = seen.queue.poll();
        if (following == null) {
            seen.emote = null;
            if (seen.pose != null) {
                seen.from = seen.pose.copy();
                seen.blendStarted = now;
            }
            return;
        }
        begin(seen, following, now);
    }

    private static void begin(Seen seen, Emote emote, long now) {
        if (seen.pose != null) {
            seen.from = seen.pose.copy();
            seen.blendStarted = now;
        }
        seen.emote = emote;
        seen.emoteStarted = now;
        seen.emoteTick = -1L;
        seen.soundTick = -1L;
    }

    private void names(Live entry, Map<UUID, Viewer> online, long now, boolean check, boolean dirty) {
        List<String> lines = entry.spec.name();
        List<String> replaced = entry.spec.bedrockText().isEmpty() ? lines : entry.spec.bedrockText();
        if (lines.isEmpty() && replaced.isEmpty()) return;
        double top = entry.y + entry.height * entry.scale + nameGap;
        Location origin = new Location(entry.world, entry.x, top, entry.z);
        boolean refresh = dirty || now - entry.refreshed >= settings.placeholderRefreshMillis();
        if (refresh) entry.refreshed = now;
        DisplayStyle style = entry.spec.style().with(entry.spec.style().billboard(), entry.scale);
        name(entry.board, style, origin, lines, refresh && !lines.isEmpty(), dirty);
        entry.board.sync(online, check);
        if (entry.flat == null) return;
        name(entry.flat, style, origin, replaced, refresh, dirty);
        entry.flat.sync(online, check);
    }

    private void follow(Live entry, Seen seen, int span) {
        seen.followed = seen.factor;
        double offset = nameOffset(entry, seen) + seen.lift;
        entry.board.follow(seen.player, offset, seen.factor, span, outbox::add);
        if (entry.flat != null) entry.flat.follow(seen.player, offset, seen.factor, span, outbox::add);
        followers.follow(entry.source.name(), seen.player, seen.lift, seen.factor, span, outbox::add);
    }

    private double nameOffset(Live entry, Seen seen) {
        if (seen.rig != null) {
            return rigs.settings().nameTop(seen.drop, entry.scale * seen.factor)
                    - entry.height * entry.scale - nameGap;
        }
        return NpcSpec.nameLift(entry.height, entry.seatedHeight, entry.scale, seen.seated)
                + (entry.living ? entry.height * entry.scale * (seen.factor - 1.0F) : 0.0D);
    }

    private void name(PacketBoard board, DisplayStyle style, Location origin, List<String> lines, boolean refresh,
                      boolean dirty) {
        if (!style.equals(board.style())) {
            board.style(style);
            board.refreshRows();
        }
        board.origin(origin);
        if (refresh) board.lines(lines, dirty, style.scale());
    }

    private void drop(Live entry) {
        entry.viewers.values().forEach(seen -> {
            followers.follow(entry.source.name(), seen.player, 0.0D, 1.0F, 0, outbox::add);
            despawn(entry, seen);
        });
        entry.viewers.clear();
        entry.board.remove();
        if (entry.flat != null) entry.flat.remove();
        if (entry.hit != null) entry.hit.remove(outbox);
        targets.remove(entry.id);
    }

    boolean emote(String name, UUID viewer, List<Emote> chain) {
        if (!live.containsKey(name) || chain.isEmpty()) return false;
        requests.add(new Request(name, viewer, List.copyOf(chain)));
        return true;
    }

    Position position(String name) {
        Live entry = live.get(name);
        return entry == null ? null : entry.current;
    }

    BoundingBox box(String name) {
        Live entry = live.get(name);
        BoundingBox box = entry == null ? null : entry.box;
        return box == null ? null : box.clone();
    }

    DisplayStyle style(String name) {
        Live entry = live.get(name);
        return entry == null ? null : entry.spec.style();
    }

    Stats stats() {
        int viewers = 0;
        int rigged = 0;
        int rigViewers = 0;
        int rigParts = 0;
        for (Live entry : live.values()) {
            viewers += entry.viewers.size();
            if (entry.rig != null) rigged++;
            for (Seen seen : entry.viewers.values()) {
                if (seen.rig == null) continue;
                rigViewers++;
                rigParts += seen.rigShown;
            }
        }
        return new Stats(live.size(), viewers, rigged, rigViewers, rigParts, rigPackets.last(),
                rigNanos.last() / 1000L);
    }

    void shutdown() {
        live.values().forEach(this::drop);
        live.clear();
        outbox.flush();
        rigs.close();
    }
}
