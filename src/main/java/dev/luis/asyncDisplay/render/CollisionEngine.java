package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.collision.CollisionBoxes;
import dev.luis.asyncDisplay.collision.CollisionBoxes.Cell;
import dev.luis.asyncDisplay.collision.CollisionBoxes.Cube;
import dev.luis.asyncDisplay.collision.CollisionMode;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.model.ModelData;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.store.ObjectStore;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

final class CollisionEngine implements Listener {

    record Shape(World world, BoundingBox body, Vector origin, float yaw, float pitch, float scale, ModelData data) {

        static Shape body(World world, BoundingBox body) {
            return world == null || body == null ? null : new Shape(world, body, null, 0.0F, 0.0F, 1.0F, null);
        }
    }

    private record Rule(DisplayObject source, CollisionMode mode, double padding) {
    }

    private record Arrival(Player player, long until) {
    }

    private static final class Live {
        private final CollisionShell shell;
        private final BarrierShell barriers;
        private final Map<UUID, Arrival> arrivals = new ConcurrentHashMap<>();
        private Rule rule;
        private volatile Shape shape;
        private volatile BoundingBox bounds;
        private volatile List<Cell> cells = List.of();
        private volatile List<BoundingBox> solid = List.of();

        private Live(CollisionShell shell, BarrierShell barriers) {
            this.shell = shell;
            this.barriers = barriers;
        }
    }

    private static final double SUPPORT_SIDE = 0.35D;
    private static final double SUPPORT_BELOW = 0.1D;
    private static final double SUPPORT_ABOVE = 1.3D;

    private final Plugin plugin;
    private final Settings settings;
    private final ObjectStore store;
    private final Map<Integer, String> targets;
    private final Map<String, Rule> rules = new HashMap<>();
    private final Map<String, Live> live = new ConcurrentHashMap<>();
    private final Map<UUID, String> ghosts = new ConcurrentHashMap<>();
    private final Outbox outbox = new Outbox();
    private final BarrierShell.Link link;
    private Predicate<UUID> bedrockPlayer;
    private Integer barrier;
    private boolean listening;

    CollisionEngine(Plugin plugin, Settings settings, ObjectStore store, Map<Integer, String> targets) {
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        this.targets = targets;
        this.link = BarrierShell.Link.server(plugin);
        listen();
    }

    CollisionEngine(Settings settings, ObjectStore store, BarrierShell.Link link, Predicate<UUID> bedrockPlayer,
                    int barrier) {
        this.plugin = null;
        this.settings = settings;
        this.store = store;
        this.targets = new HashMap<>();
        this.link = link;
        this.bedrockPlayer = bedrockPlayer;
        this.barrier = barrier;
    }

    private void listen() {
        if (listening || plugin == null || !plugin.isEnabled()) return;
        Bedrock detected = Bedrock.detect(settings.bedrockEnabled());
        bedrockPlayer = detected::is;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        listening = true;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunk(PlayerChunkLoadEvent event) {
        int x = event.getChunk().getX();
        int z = event.getChunk().getZ();
        Player player = event.getPlayer();
        arrive(player, player.getEyeLocation(), cell -> cell.x() >> 4 == x && cell.z() >> 4 == z);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to.getWorld() != event.getFrom().getWorld()) return;
        Player player = event.getPlayer();
        arrive(player, to.clone().add(0.0D, player.getEyeHeight(), 0.0D), cell -> true);
    }

    void arrive(Player player, Location eye, Predicate<Cell> which) {
        UUID uuid = player.getUniqueId();
        if (!settings.collisionBedrock() || bedrockPlayer == null || !bedrockPlayer.test(uuid)
                || !link.connected(player)) return;
        double range = settings.collisionRange();
        long until = System.currentTimeMillis() + settings.collisionBedrockRefreshMillis();
        for (Map.Entry<String, Live> found : live.entrySet()) {
            Live entry = found.getValue();
            Shape shape = entry.shape;
            BoundingBox bounds = entry.bounds;
            if (shape == null || bounds == null || eye.getWorld() != shape.world()
                    || distanceSquared(bounds, eye) > range * range
                    || found.getKey().equals(ghosts.get(uuid)) || !ApiHooks.sees(uuid, found.getKey())) continue;
            List<Cell> cells = entry.cells.stream().filter(which).toList();
            if (cells.isEmpty()) continue;
            entry.arrivals.put(uuid, new Arrival(player, until));
            entry.barriers.push(player, shape.world(), cells);
        }
    }

    void ghost(UUID viewer, String name) {
        ghosts.put(viewer, name);
    }

    void unghost(UUID viewer, String name) {
        ghosts.remove(viewer, name);
    }

    int tick(Map<UUID, Viewer> online, List<UUID> resets, Function<DisplayObject, Shape> shapes, long now,
             boolean rangeTick) {
        for (UUID uuid : resets) {
            for (Live entry : live.values()) {
                ViewerReset.guard(() -> {
                    entry.shell.forget(uuid, outbox);
                    entry.barriers.forget(uuid);
                });
            }
        }
        for (Iterator<Map.Entry<String, Live>> iterator = live.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Live> entry = iterator.next();
            if (store.get(entry.getKey()) != null) continue;
            drop(entry.getValue());
            iterator.remove();
        }
        rules.keySet().removeIf(name -> store.get(name) == null);
        for (DisplayObject object : store.all()) {
            try {
                update(object, online, shapes, now, rangeTick);
            } catch (RuntimeException exception) {
                Live broken = live.remove(object.name());
                if (broken != null) drop(broken);
            }
        }
        return outbox.flush();
    }

    private void update(DisplayObject object, Map<UUID, Viewer> online, Function<DisplayObject, Shape> shapes,
                        long now, boolean rangeTick) {
        String name = object.name();
        Rule rule = rules.get(name);
        if (rule == null || rule.source() != object) {
            rule = rule(object);
            rules.put(name, rule);
        }
        Shape shape = rule.mode() == CollisionMode.OFF ? null : shapes.apply(object);
        Live entry = live.get(name);
        if (shape == null) {
            if (entry != null) {
                live.remove(name);
                drop(entry);
            }
            return;
        }
        if (entry == null) {
            if (barrier == null) barrier = HologramEngine.blockState(settings.collisionBedrockBlock());
            entry = new Live(new CollisionShell(targets, name), new BarrierShell(link, barrier, this::held));
            live.put(name, entry);
        }
        boolean changed = entry.rule != rule || !shape.equals(entry.shape);
        if (changed) {
            entry.rule = rule;
            entry.shape = shape;
            reshape(entry);
        }
        if (!changed && !rangeTick) return;

        Map<UUID, Player> java = new HashMap<>();
        Map<UUID, Player> bedrock = new HashMap<>();
        double range = settings.collisionRange();
        for (Map.Entry<UUID, Viewer> viewing : online.entrySet()) {
            Viewer viewer = viewing.getValue();
            if (entry.bounds == null || viewer.eye().getWorld() != shape.world()
                    || distanceSquared(entry.bounds, viewer.eye()) > range * range
                    || name.equals(ghosts.get(viewing.getKey()))
                    || !ApiHooks.sees(viewing.getKey(), name)
                    || !link.connected(viewer.player())) continue;
            if (!viewer.bedrock()) java.put(viewing.getKey(), viewer.player());
            else if (settings.collisionBedrock()) bedrock.put(viewing.getKey(), viewer.player());
        }
        Map<UUID, Arrival> arrivals = entry.arrivals;
        arrivals.forEach((uuid, arrival) -> {
            if (arrival.until() <= now || !arrival.player().isOnline() || !link.connected(arrival.player())
                    || name.equals(ghosts.get(uuid)) || !ApiHooks.sees(uuid, name)) arrivals.remove(uuid);
            else bedrock.putIfAbsent(uuid, arrival.player());
        });
        entry.shell.view(java, outbox);
        entry.barriers.sync(shape.world(), entry.cells, bedrock, now, settings.collisionBedrockRefreshMillis());
    }

    private Rule rule(DisplayObject object) {
        ConfigurationSection config = object.config();
        CollisionMode mode = CollisionMode.parse(config.get("collision.mode"),
                CollisionMode.parse(settings.collisionDefault(object.type()), CollisionMode.OFF));
        return new Rule(object, mode, config.getDouble("collision.padding", 0.0D));
    }

    private void reshape(Live entry) {
        Shape shape = entry.shape;
        int limit = settings.collisionMaxBoxes();
        List<BoundingBox> boxes;
        if (shape.data() == null) {
            boxes = new ArrayList<>(List.of(shape.body().clone()));
        } else {
            List<BoundingBox> measured = CollisionBoxes.measure(shape.data().parts(), shape.yaw(), shape.pitch(),
                    shape.scale());
            boxes = entry.rule.mode() == CollisionMode.PARTS
                    ? CollisionBoxes.merge(measured, settings.collisionMinPartSize(), settings.collisionMergeSlack(),
                    Math.max(1, limit / 3))
                    : CollisionBoxes.whole(measured);
            boxes.forEach(box -> box.shift(shape.origin()));
        }
        boxes.forEach(box -> box.expand(entry.rule.padding()));
        List<Cube> cubes = CollisionBoxes.cubes(boxes, settings.collisionMinSize(), limit);
        entry.shell.shape(cubes, outbox);
        entry.cells = CollisionBoxes.cells(boxes, settings.collisionBedrockMinOverlap(),
                settings.collisionBedrockMaxBlocks());
        List<BoundingBox> solid = cubes.stream().map(Cube::box).toList();
        entry.solid = solid;
        List<BoundingBox> all = CollisionBoxes.whole(solid);
        entry.bounds = all.isEmpty() ? null : all.getFirst();
    }

    private boolean held(BarrierShell asking, UUID viewer, World world, Cell cell) {
        for (Live entry : live.values()) {
            if (entry.barriers != asking && entry.barriers.seen(viewer, world).contains(cell)) return true;
        }
        return false;
    }

    private static double distanceSquared(BoundingBox box, Location eye) {
        double x = Math.max(0.0D, Math.max(box.getMinX() - eye.getX(), eye.getX() - box.getMaxX()));
        double y = Math.max(0.0D, Math.max(box.getMinY() - eye.getY(), eye.getY() - box.getMaxY()));
        double z = Math.max(0.0D, Math.max(box.getMinZ() - eye.getZ(), eye.getZ() - box.getMaxZ()));
        return x * x + y * y + z * z;
    }

    boolean supports(Player player) {
        UUID uuid = player.getUniqueId();
        Location feet = player.getLocation();
        for (Live entry : live.values()) {
            if (entry.shell.sees(uuid)) {
                for (BoundingBox box : entry.solid) {
                    if (under(box, feet)) return true;
                }
            }
            for (Cell cell : entry.barriers.seen(uuid, feet.getWorld())) {
                if (under(cell.box(), feet)) return true;
            }
        }
        return false;
    }

    private static boolean under(BoundingBox box, Location feet) {
        return feet.getX() >= box.getMinX() - SUPPORT_SIDE && feet.getX() <= box.getMaxX() + SUPPORT_SIDE
                && feet.getZ() >= box.getMinZ() - SUPPORT_SIDE && feet.getZ() <= box.getMaxZ() + SUPPORT_SIDE
                && feet.getY() >= box.getMaxY() - SUPPORT_BELOW && feet.getY() <= box.getMaxY() + SUPPORT_ABOVE;
    }

    String aimed(Player player, double reach) {
        if (live.isEmpty()) return null;
        UUID uuid = player.getUniqueId();
        Location eye = player.getEyeLocation();
        Vector start = eye.toVector();
        Vector direction = eye.getDirection();
        String best = null;
        double nearest = reach;
        for (Map.Entry<String, Live> entry : live.entrySet()) {
            for (Cell cell : entry.getValue().barriers.seen(uuid, eye.getWorld())) {
                RayTraceResult hit = cell.box().rayTrace(start, direction, nearest);
                if (hit == null) continue;
                nearest = hit.getHitPosition().distance(start);
                best = entry.getKey();
            }
        }
        return best;
    }

    private void drop(Live entry) {
        entry.shell.remove(outbox);
        entry.barriers.remove();
    }

    void shutdown() {
        if (listening) HandlerList.unregisterAll(this);
        listening = false;
        live.values().forEach(this::drop);
        live.clear();
        rules.clear();
        ghosts.clear();
        outbox.flush();
    }
}
