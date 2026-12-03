package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.collision.CollisionBoxes;
import dev.luis.asyncDisplay.collision.CollisionBoxes.Cell;
import dev.luis.asyncDisplay.collision.CollisionBoxes.Cube;
import dev.luis.asyncDisplay.collision.CollisionMode;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.model.ModelData;
import dev.luis.asyncDisplay.model.ModelSpec;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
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

final class CollisionEngine {

    record Shape(World world, BoundingBox body, Vector origin, float yaw, float pitch, float scale, ModelData data) {

        static Shape body(World world, BoundingBox body) {
            return world == null || body == null ? null : new Shape(world, body, null, 0.0F, 0.0F, 1.0F, null);
        }
    }

    private record Rule(DisplayObject source, CollisionMode mode, double padding, boolean bedrock) {
    }

    private static final class Live {
        private final CollisionShell shell;
        private final BarrierShell barriers;
        private Rule rule;
        private Shape shape;
        private BoundingBox bounds;
        private List<Cell> cells = List.of();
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
    private Integer barrier;

    CollisionEngine(Plugin plugin, Settings settings, ObjectStore store, Map<Integer, String> targets) {
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        this.targets = targets;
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
            entry = new Live(new CollisionShell(targets, name), new BarrierShell(plugin, barrier));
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
                    || !PacketDisplay.reachable(viewer.player())) continue;
            if (!viewer.bedrock()) java.put(viewing.getKey(), viewer.player());
            else if (entry.rule.bedrock()) bedrock.put(viewing.getKey(), viewer.player());
        }
        entry.shell.view(java, outbox);
        entry.barriers.sync(shape.world(), entry.cells, bedrock, now, settings.collisionBedrockRefreshMillis());
    }

    private Rule rule(DisplayObject object) {
        ConfigurationSection config = object.config();
        CollisionMode mode = CollisionMode.parse(config.get("collision.mode"),
                CollisionMode.parse(settings.collisionDefault(object.type()), CollisionMode.OFF));
        boolean bedrock = settings.collisionBedrock() && config.getBoolean("bedrock.visible", true)
                && (object.type() != ObjectType.MODEL
                || !ModelSpec.read(config, settings.defaultViewDistance()).hiddenOnBedrock());
        return new Rule(object, mode, config.getDouble("collision.padding", 0.0D), bedrock);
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
        live.values().forEach(this::drop);
        live.clear();
        rules.clear();
        ghosts.clear();
        outbox.flush();
    }
}
