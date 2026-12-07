package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.model.BedrockView;
import dev.luis.asyncDisplay.model.Clip;
import dev.luis.asyncDisplay.model.Lod;
import dev.luis.asyncDisplay.model.Matrices;
import dev.luis.asyncDisplay.model.ModelData;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.model.ModelPart;
import dev.luis.asyncDisplay.model.ModelSpec;
import dev.luis.asyncDisplay.model.Pose;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.seat.Seats;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

final class ModelEngine {

    record Stats(int models, int viewers, int parts, int packets, long micros) {
    }

    private record Click(String name, UUID viewer) {
    }

    private record Candidate(Live live, double distance) {
    }

    private record State(Matrix4f matrix, int duration) {
    }

    private static final class Playback {
        private final long started;
        private final boolean loop;
        private final Clip clip;
        private long cursor = -1L;

        private Playback(long started, boolean loop, Clip clip) {
            this.started = started;
            this.loop = loop;
            this.clip = clip;
        }
    }

    private static final class Watch {
        private final Player player;
        private final boolean bedrock;
        private final Map<Integer, State> states = new HashMap<>();
        private int shown;
        private boolean inside;
        private boolean near = true;
        private Playback playback;
        private Overlay overlay = Overlay.NONE;

        private Watch(Player player, boolean bedrock) {
            this.player = player;
            this.bedrock = bedrock;
        }
    }

    private static final class Live {
        private DisplayObject source;
        private ModelSpec spec;
        private ModelData data;
        private Clip clip;
        private Clip sound;
        private Location origin;
        private float yaw;
        private float pitch;
        private float scale;
        private long loopStarted;
        private long refreshed;
        private PacketBoard replacement;
        private HitBox hit;
        private volatile Target area;
        private final List<PacketDisplay> parts = new ArrayList<>();
        private final List<PacketDisplay> standins = new ArrayList<>();
        private List<BedrockView.Standin> view = List.of();
        private float[] standinVolumes = new float[0];

        private List<PacketDisplay> shownTo(Watch watch) {
            return watch.bedrock ? standins : parts;
        }
        private final Map<Matrix4f, Pose> poses = new IdentityHashMap<>();
        private final Map<UUID, Watch> watches = new HashMap<>();
    }

    private static final long MILLIS_PER_TICK = 50L;
    private static final String BEDROCK_SUFFIX = "~b";

    private final Plugin plugin;
    private final Settings settings;
    private final ObjectStore store;
    private final ModelLibrary library;
    private final List<Lod.Level> levels;
    private final int glowAlpha;

    private final Map<String, Live> live = new ConcurrentHashMap<>();
    private final Map<UUID, Long> clicked = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<Click> clicks = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<String> plays = new ConcurrentLinkedQueue<>();
    private final Outbox outbox;

    private boolean changed;
    private final PacketCounter packets = new PacketCounter();
    private long lastNanos;

    private final Map<Integer, String> targets;

    ModelEngine(Plugin plugin, Settings settings, ObjectStore store, ModelLibrary library,
                Map<Integer, String> targets, Outbox wire) {
        this.outbox = new Outbox(wire::addAll);
        this.targets = targets;
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        this.library = library;
        this.levels = settings.lodLevels();
        this.glowAlpha = LifeSettings.read(settings.file()).glowTextAlpha();
    }

    void tick(Map<UUID, Viewer> online, Map<String, HologramEngine.Preview> previews, List<UUID> resets,
              long now, boolean rangeTick) {
        long started = System.nanoTime();
        changed = false;
        forget(online, resets);

        for (Iterator<Map.Entry<String, Live>> iterator = live.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Live> entry = iterator.next();
            DisplayObject object = store.get(entry.getKey());
            if (object != null && object.type() == ObjectType.MODEL) continue;
            drop(entry.getValue());
            iterator.remove();
        }

        for (DisplayObject object : store.all()) {
            if (object.type() != ObjectType.MODEL) continue;
            try {
                update(object, previews.get(object.name()), now);
            } catch (RuntimeException exception) {
                Live broken = live.remove(object.name());
                if (broken != null) drop(broken);
            }
        }

        if (rangeTick || changed) {
            select(online, now);
            triggers(online, now);
        }
        requests(now);
        for (Live entry : live.values()) {
            animate(entry, online, now);
            replacement(entry, online, rangeTick || changed, now);
            if (rangeTick || changed) hitbox(entry);
        }

        packets.add(outbox.flush());
        lastNanos = System.nanoTime() - started;
    }

    private void forget(Map<UUID, Viewer> online, List<UUID> resets) {
        for (Live entry : live.values()) {
            for (UUID uuid : resets) {
                Watch watch = entry.watches.remove(uuid);
                ViewerReset.guard(() -> {
                    if (watch != null) hide(entry, watch, 0);
                    if (entry.replacement != null) entry.replacement.forgetViewer(uuid);
                    if (entry.hit != null) entry.hit.forget(uuid, outbox);
                });
            }
            entry.watches.keySet().removeIf(uuid -> !online.containsKey(uuid));
        }
        clicked.keySet().removeIf(uuid -> !online.containsKey(uuid));
    }

    private void update(DisplayObject object, HologramEngine.Preview preview, long now) {
        String name = object.name();
        Live entry = live.get(name);
        Position position = preview == null ? object.position() : preview.position();
        World world = Bukkit.getWorld(position.world());
        ModelSpec spec = entry != null && entry.source == object
                ? entry.spec : ModelSpec.read(object.config(), settings.defaultViewDistance());
        ModelData data = library.get(spec.model());

        if (entry != null && (world == null || data == null || entry.source != object || entry.data != data
                || entry.origin.getWorld() != world)) {
            live.remove(name);
            drop(entry);
            entry = null;
        }
        if (world == null || data == null) return;

        Location origin = new Location(world, position.x(), position.y(), position.z());
        float scale = preview == null ? spec.style().scale() : preview.scale();
        if (entry == null) {
            live.put(name, create(object, spec, data, origin, position, scale, now));
            changed = true;
            return;
        }

        boolean moved = !entry.origin.equals(origin);
        boolean turned = entry.yaw != position.yaw() || entry.pitch != position.pitch() || entry.scale != scale;
        if (!moved && !turned) return;

        entry.origin = origin;
        entry.yaw = position.yaw();
        entry.pitch = position.pitch();
        entry.scale = scale;
        if (moved) move(entry);
        if (turned) turn(entry);
        entry.area = area(entry);
        if (turned) {
            bedrock(entry);
            changed = true;
        } else {
            place(entry);
        }
    }

    private Live create(DisplayObject object, ModelSpec spec, ModelData data, Location origin, Position position,
                        float scale, long now) {
        Live entry = new Live();
        entry.source = object;
        entry.spec = spec;
        entry.data = data;
        entry.origin = origin;
        entry.yaw = position.yaw();
        entry.pitch = position.pitch();
        entry.scale = scale;
        entry.clip = data.clip(spec.clip());
        entry.sound = data.sound(spec.sound(), entry.clip);
        entry.loopStarted = now;
        for (ModelPart part : data.parts()) entry.parts.add(display(entry, part));
        entry.area = area(entry);
        if (spec.trigger() == ModelSpec.Trigger.CLICK
                || object.yaml().contains(Reaction.KEY) && Reaction.clicks(object.config())
                || Seats.present(object)) entry.hit = new HitBox(targets, object.name());
        bedrock(entry);
        return entry;
    }

    private void bedrock(Live entry) {
        for (Watch watch : entry.watches.values()) {
            if (watch.bedrock) hide(entry, watch, 0);
        }
        entry.standins.clear();
        boolean enabled = settings.bedrockEnabled() && !entry.spec.hiddenOnBedrock();
        entry.view = enabled && entry.spec.bedrock() == ModelSpec.BedrockMode.SIMPLIFIED
                ? BedrockView.select(entry.data.parts(), entry.yaw, entry.pitch, entry.scale, settings.bedrockRules(),
                ModelEngine::solid)
                : List.of();
        entry.standinVolumes = new float[entry.view.size()];
        for (int i = 0; i < entry.view.size(); i++) {
            BedrockView.Standin standin = entry.view.get(i);
            entry.standinVolumes[i] = entry.data.volumes()[standin.part()];
            if (!standin.block()) {
                entry.standins.add(entry.parts.get(standin.part()));
                continue;
            }
            PacketDisplay block = new PacketDisplay(entry.origin);
            block.falling(HologramEngine.blockState(blockData(entry.data.parts().get(standin.part()))));
            entry.standins.add(block);
        }
        boolean text = enabled && entry.view.isEmpty();
        if (!text && entry.replacement != null) {
            entry.replacement.remove();
            entry.replacement = null;
        } else if (text && entry.replacement == null) {
            entry.replacement = new PacketBoard(plugin, entry.source.name() + BEDROCK_SUFFIX, entry.origin, true,
                    settings.bedrockSpacing());
            entry.replacement.counter(packets);
            entry.replacement.bedrockPop(BedrockPop.read(settings.file()));
            entry.replacement.style(entry.spec.style()
                    .backdrop(settings.bedrockTextBackground(), settings.bedrockTextShadow())
                    .with(DisplayStyle.billboard("CENTER"), settings.bedrockTextScale()));
        }
        place(entry);
    }

    private void place(Live entry) {
        for (int i = 0; i < entry.view.size(); i++) {
            BedrockView.Standin standin = entry.view.get(i);
            if (!standin.block()) continue;
            org.joml.Vector3f offset = standin.offset();
            entry.standins.get(i).location(entry.origin.clone().add(offset.x, offset.y, offset.z));
        }
        for (Watch watch : entry.watches.values()) {
            if (!watch.bedrock) continue;
            for (int i = 0; i < watch.shown; i++) outbox.add(watch.player, entry.standins.get(i).teleportPacket());
        }
        if (entry.replacement == null) return;
        BoundingBox box = entry.area.box();
        entry.replacement.origin(BedrockView.textAnchor(entry.origin.getWorld(), box, settings.bedrockTextGap()));
    }

    private static boolean solid(String key) {
        Material material = Material.matchMaterial(key);
        return material != null && material.isBlock();
    }

    private static String blockData(ModelPart part) {
        return part.kind() == ModelPart.Kind.BLOCK ? part.content() : "minecraft:" + BedrockView.key(part.content());
    }

    private PacketDisplay display(Live entry, ModelPart part) {
        PacketDisplay display = new PacketDisplay(entry.origin);
        switch (part.kind()) {
            case BLOCK -> display.block(HologramEngine.blockState(part.content()));
            case ITEM -> display.item(SpigotConversionUtil.fromBukkitItemStack(HologramEngine.item(part.content())),
                    HologramEngine.itemTransform(part.itemTransform()));
            case TEXT -> {
                display.text(part.text());
                display.backgroundArgb(part.background());
                display.textFlags(part.textFlags());
                display.lineWidth(part.lineWidth());
                display.textOpacity(part.textOpacity());
            }
        }
        display.billboard(DisplayStyle.billboard(part.billboard()));
        display.viewRange(Math.max(4.0F, entry.spec.style().viewDistance() / 32.0F));
        display.shadow(entry.spec.style().shadowRadius(), entry.spec.style().shadowStrength());
        display.brightness(part.brightness());
        display.glow(part.glowing(), part.glowColor());
        display.moveDuration(settings.moveTicks());
        base(entry, display, part);
        return display;
    }

    private void base(Live entry, PacketDisplay display, ModelPart part) {
        Pose pose = pose(entry, part.matrix());
        display.translation(vector(pose.translation()));
        display.scale(vector(pose.scale()));
        display.rotation(quaternion(pose.left()), quaternion(pose.right()));
    }

    private Pose pose(Live entry, Matrix4f matrix) {
        return entry.poses.computeIfAbsent(matrix,
                part -> Matrices.decompose(Matrices.placed(entry.yaw, entry.pitch, entry.scale, part)));
    }

    private PacketWrapper<?> posePacket(Live entry, Watch watch, int index, Matrix4f matrix, Integer delay,
                                        Integer duration) {
        if (matrix == null) {
            return entry.parts.get(index).posePacket(null, null, null, null, delay, duration);
        }
        Overlay overlay = watch.overlay;
        Pose pose = overlay.transforms() ? Matrices.decompose(Matrices.placed(entry.yaw + overlay.spin(),
                entry.pitch, entry.scale * overlay.scale(), overlay.tilt() == 0.0F ? matrix
                        : new Matrix4f().rotateZ((float) Math.toRadians(overlay.tilt())).mul(matrix)))
                : pose(entry, matrix);
        Vector3f translation = vector(pose.translation());
        if (overlay.lift() != 0.0F) {
            translation = new Vector3f(translation.getX(), translation.getY() + overlay.lift(), translation.getZ());
        }
        return entry.parts.get(index).posePacket(translation, vector(pose.scale()),
                quaternion(pose.left()), quaternion(pose.right()), delay, duration);
    }

    private static Vector3f vector(org.joml.Vector3f value) {
        return new Vector3f(value.x, value.y, value.z);
    }

    private static Quaternion4f quaternion(org.joml.Quaternionf value) {
        return new Quaternion4f(value.x, value.y, value.z, value.w);
    }

    private void move(Live entry) {
        for (PacketDisplay part : entry.parts) part.location(entry.origin);
        for (Watch watch : entry.watches.values()) {
            if (watch.bedrock) continue;
            for (int i = 0; i < watch.shown; i++) outbox.add(watch.player, entry.parts.get(i).teleportPacket());
        }
    }

    private void turn(Live entry) {
        entry.poses.clear();
        List<ModelPart> parts = entry.data.parts();
        for (int i = 0; i < parts.size(); i++) base(entry, entry.parts.get(i), parts.get(i));
        for (Watch watch : entry.watches.values()) {
            if (watch.bedrock) continue;
            for (int i = 0; i < watch.shown; i++) {
                State state = watch.states.get(i);
                Matrix4f matrix = state == null || state.matrix() == null ? parts.get(i).matrix() : state.matrix();
                outbox.add(watch.player, posePacket(entry, watch, i, matrix, 0, settings.moveTicks()));
            }
        }
    }

    void show(String name, UUID viewer, Overlay overlay) {
        Live entry = live.get(name);
        Watch watch = entry == null ? null : entry.watches.get(viewer);
        if (watch == null) return;
        Overlay old = watch.overlay;
        watch.overlay = overlay;
        if (!watch.bedrock && old.moves(overlay)) {
            for (int i = 0; i < watch.shown; i++) {
                outbox.add(watch.player, posePacket(entry, watch, i, current(entry, watch, i), 0, overlay.ticks()));
            }
        }
        if (!watch.bedrock && !Objects.equals(old.glow(), overlay.glow())) {
            for (int i = 0; i < watch.shown; i++) {
                outbox.add(watch.player, entry.parts.get(i).glowPacket(overlay.glow(), glowAlpha));
            }
        }
        if (entry.replacement != null) entry.replacement.show(watch.player, overlay, outbox::add);
    }

    private static Matrix4f current(Live entry, Watch watch, int index) {
        State state = watch.states.get(index);
        return state == null || state.matrix() == null ? entry.data.parts().get(index).matrix() : state.matrix();
    }

    Object handle(String name, UUID viewer) {
        Live entry = live.get(name);
        Watch watch = entry == null ? null : entry.watches.get(viewer);
        return watch == null || watch.shown == 0 && entry.replacement == null ? null : watch;
    }

    Target target(String name) {
        Live entry = live.get(name);
        return entry == null ? null : entry.area;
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

    void play(String name, UUID viewer, String reference) {
        Live entry = live.get(name);
        Watch watch = entry == null ? null : entry.watches.get(viewer);
        if (watch == null) return;
        Clip clip = reference.isBlank() ? entry.clip : entry.data.clip(reference);
        if (clip == null) return;
        if (watch.playback != null) rest(entry, watch);
        watch.playback = new Playback(System.currentTimeMillis(), false, clip);
    }

    private static Target area(Live entry) {
        Matrix4f placed = Matrices.placed(entry.yaw, entry.pitch, entry.scale, new Matrix4f());
        org.joml.Vector3f min = entry.data.min();
        org.joml.Vector3f max = entry.data.max();
        org.joml.Vector3f low = new org.joml.Vector3f(Float.MAX_VALUE);
        org.joml.Vector3f high = new org.joml.Vector3f(-Float.MAX_VALUE);
        for (int corner = 0; corner < 8; corner++) {
            org.joml.Vector3f point = placed.transformPosition(new org.joml.Vector3f(
                    (corner & 1) == 0 ? min.x : max.x,
                    (corner & 2) == 0 ? min.y : max.y,
                    (corner & 4) == 0 ? min.z : max.z));
            low.min(point);
            high.max(point);
        }
        Vector origin = entry.origin.toVector();
        return new Target(entry.origin.getWorld(), BoundingBox.of(
                origin.clone().add(new Vector(low.x, low.y, low.z)),
                origin.clone().add(new Vector(high.x, high.y, high.z))), entry.spec.style().viewDistance());
    }

    private void select(Map<UUID, Viewer> online, long now) {
        Map<Live, Map<UUID, Integer>> desired = new IdentityHashMap<>();
        for (Map.Entry<UUID, Viewer> viewing : online.entrySet()) {
            Viewer viewer = viewing.getValue();
            List<Candidate> candidates = new ArrayList<>();
            for (Live entry : live.values()) {
                if (viewer.eye().getWorld() != entry.origin.getWorld()) continue;
                if (viewer.bedrock() && entry.spec.hiddenOnBedrock()) continue;
                if (!ApiHooks.sees(viewing.getKey(), entry.source.name())) continue;
                double distance = viewer.eye().distance(entry.origin);
                if (distance <= entry.spec.style().viewDistance()) candidates.add(new Candidate(entry, distance));
            }
            candidates.sort(Comparator.comparingDouble(Candidate::distance));

            int budget = viewer.bedrock() ? settings.bedrockMaxParts() : settings.maxPartsPerPlayer();
            for (Candidate candidate : candidates) {
                Live entry = candidate.live();
                Watch shown = entry.watches.get(viewing.getKey());
                int count = viewer.bedrock() ? Math.max(0, Math.min(budget, entry.standinVolumes.length))
                        : Lod.held(entry.data.volumes(), candidate.distance(), entry.spec.style().viewDistance(),
                        levels, budget, shown == null ? 0 : shown.shown, settings.lodHysteresis());
                budget -= count;
                if (count > 0 || viewer.bedrock() && entry.replacement != null) desired.computeIfAbsent(entry, ignored -> new HashMap<>()).put(viewing.getKey(), count);
            }
        }

        for (Live entry : live.values()) {
            Map<UUID, Integer> counts = desired.getOrDefault(entry, Map.of());
            for (Iterator<Map.Entry<UUID, Watch>> iterator = entry.watches.entrySet().iterator(); iterator.hasNext(); ) {
                Map.Entry<UUID, Watch> watching = iterator.next();
                if (counts.containsKey(watching.getKey())) continue;
                hide(entry, watching.getValue(), 0);
                iterator.remove();
            }
            for (Map.Entry<UUID, Integer> count : counts.entrySet()) {
                Watch watch = entry.watches.get(count.getKey());
                if (watch == null) {
                    Viewer viewer = online.get(count.getKey());
                    watch = new Watch(viewer.player(), viewer.bedrock());
                    entry.watches.put(count.getKey(), watch);
                    if (entry.clip != null && entry.spec.trigger() == ModelSpec.Trigger.LOOP) {
                        watch.playback = new Playback(entry.loopStarted, true, entry.clip);
                        watch.playback.cursor = Math.max(-1L,
                                (now - entry.loopStarted) / MILLIS_PER_TICK - entry.clip.length());
                        advance(entry, watch, now, false, false);
                    }
                }
                if (count.getValue() < watch.shown) hide(entry, watch, count.getValue());
                else show(entry, watch, count.getValue());
            }
        }
    }

    private void show(Live entry, Watch watch, int count) {
        for (int i = watch.shown; i < count; i++) {
            PacketDisplay part = entry.shownTo(watch).get(i);
            outbox.add(watch.player, part.spawnPacket());
            outbox.add(watch.player, part.metadataPacket());
            if (watch.bedrock) continue;
            State state = watch.states.get(i);
            if (watch.overlay.transforms()) {
                outbox.add(watch.player, posePacket(entry, watch, i, current(entry, watch, i), 0, 0));
            } else if (state != null && state.matrix() != null) {
                outbox.add(watch.player, posePacket(entry, watch, i, state.matrix(), 0, 0));
            }
            if (watch.overlay.glow() != null) {
                outbox.add(watch.player, part.glowPacket(watch.overlay.glow(), glowAlpha));
            }
        }
        watch.shown = count;
    }

    private void hide(Live entry, Watch watch, int keep) {
        if (watch.shown <= keep) return;
        int[] ids = new int[watch.shown - keep];
        for (int i = keep; i < watch.shown; i++) ids[i - keep] = entry.shownTo(watch).get(i).entityId();
        outbox.add(watch.player, new WrapperPlayServerDestroyEntities(ids));
        watch.shown = keep;
    }

    private void triggers(Map<UUID, Viewer> online, long now) {
        for (Live entry : live.values()) {
            if (entry.clip == null || entry.spec.trigger() != ModelSpec.Trigger.NEAR) continue;
            double radius = entry.spec.nearRadius() * entry.spec.nearRadius();
            for (Map.Entry<UUID, Watch> watching : entry.watches.entrySet()) {
                Viewer viewer = online.get(watching.getKey());
                Watch watch = watching.getValue();
                if (viewer == null || viewer.eye().getWorld() != entry.origin.getWorld()) continue;
                boolean inside = viewer.eye().distanceSquared(entry.origin) <= radius;
                if (inside == watch.inside) continue;
                watch.inside = inside;
                if (inside) watch.playback = new Playback(now, entry.spec.repeat(), entry.clip);
                else rest(entry, watch);
            }
        }
    }

    private void rest(Live entry, Watch watch) {
        watch.playback = null;
        for (Integer index : watch.states.keySet()) {
            if (watch.bedrock || index >= watch.shown) continue;
            outbox.add(watch.player, posePacket(entry, watch, index, entry.data.parts().get(index).matrix(),
                    0, settings.moveTicks()));
        }
        watch.states.clear();
    }

    private void requests(long now) {
        Click click;
        while ((click = clicks.poll()) != null) {
            Live entry = live.get(click.name());
            if (entry == null || entry.clip == null) continue;
            Watch watch = entry.watches.get(click.viewer());
            if (watch == null) continue;
            if (entry.spec.repeat() && watch.playback != null) rest(entry, watch);
            else watch.playback = new Playback(now, entry.spec.repeat(), entry.clip);
        }

        String name;
        while ((name = plays.poll()) != null) {
            Live entry = live.get(name);
            if (entry == null || entry.clip == null) continue;
            boolean loop = entry.spec.trigger() == ModelSpec.Trigger.LOOP;
            if (loop) entry.loopStarted = now;
            for (Watch watch : entry.watches.values()) watch.playback = new Playback(now, loop, entry.clip);
        }
    }

    private void animate(Live entry, Map<UUID, Viewer> online, long now) {
        double limit = settings.animateDistance();
        for (Map.Entry<UUID, Watch> watching : entry.watches.entrySet()) {
            Watch watch = watching.getValue();
            if (watch.playback == null) continue;
            Viewer viewer = online.get(watching.getKey());
            boolean near = viewer == null || near(viewer.eye(), entry.origin, limit);
            boolean active = near && (viewer == null || sees(entry, viewer, watch.near));
            if (active && !watch.near) {
                advance(entry, watch, now, false, near);
                resync(entry, watch);
            } else {
                advance(entry, watch, now, active, near);
            }
            watch.near = active;
        }
    }

    private static boolean sees(Live entry, Viewer viewer, boolean shown) {
        BoundingBox box = entry.area.box();
        double radius = Math.sqrt(box.getWidthX() * box.getWidthX() + box.getHeight() * box.getHeight()
                + box.getWidthZ() * box.getWidthZ()) / 2.0D;
        return ViewCone.sees(viewer.eye(), entry.origin.getWorld(), box.getCenterX(), box.getCenterY(),
                box.getCenterZ(), radius, shown);
    }

    static boolean near(Location eye, Location origin, double limit) {
        if (limit <= 0.0D) return true;
        if (eye.getWorld() != origin.getWorld()) return false;
        return eye.distanceSquared(origin) <= limit * limit;
    }

    private void resync(Live entry, Watch watch) {
        if (watch.bedrock) return;
        for (Map.Entry<Integer, State> state : watch.states.entrySet()) {
            int index = state.getKey();
            if (index >= watch.shown || state.getValue().matrix() == null) continue;
            outbox.add(watch.player, posePacket(entry, watch, index, state.getValue().matrix(), 0,
                    ViewCone.resumeTicks()));
        }
    }


    private void advance(Live entry, Watch watch, long now, boolean send, boolean audible) {
        Playback playback = watch.playback;
        int length = playback.clip.length();
        long elapsed = Math.max(0L, now - playback.started + MILLIS_PER_TICK / 2L) / MILLIS_PER_TICK;
        long target = playback.loop ? elapsed : Math.min(elapsed, length - 1L);
        long from = Math.max(playback.cursor, target - length);

        for (long tick = from + 1L; tick <= target; tick++) {
            int at = (int) (tick % length);
            Clip.Step step = playback.clip.steps().get(at);
            if (step != null) {
                for (Clip.Change change : step.changes()) apply(entry, watch, change, send);
                if (audible) play(entry, watch.player, step.sounds());
            }
            Clip.Step noise = entry.sound == null || playback.clip != entry.clip ? null : entry.sound.steps().get(at);
            if (noise != null && audible) play(entry, watch.player, noise.sounds());
        }

        playback.cursor = Math.max(playback.cursor, target);
        if (playback.loop || playback.cursor < length - 1L) return;
        watch.playback = null;
        if (entry.clip == null || entry.spec.trigger() != ModelSpec.Trigger.LOOP) return;
        watch.playback = new Playback(entry.loopStarted, true, entry.clip);
        watch.playback.cursor = Math.max(-1L, (now - entry.loopStarted) / MILLIS_PER_TICK - 1L);
    }

    private void apply(Live entry, Watch watch, Clip.Change change, boolean send) {
        for (int index : entry.data.tagged(change.tag())) {
            State old = watch.states.get(index);
            Matrix4f matrix = change.matrix() != null ? change.matrix() : old == null ? null : old.matrix();
            int duration = change.duration() != null ? change.duration() : old == null ? 0 : old.duration();
            watch.states.put(index, new State(matrix, duration));
            if (!send || watch.bedrock || index >= watch.shown) continue;
            if (change.matrix() != null) {
                int delay = change.delay() == null ? 0 : change.delay();
                outbox.add(watch.player, posePacket(entry, watch, index, change.matrix(), delay, duration));
            } else {
                outbox.add(watch.player, posePacket(entry, watch, index, null, change.delay(), change.duration()));
            }
        }
    }

    private void play(Live entry, Player player, List<Clip.Sound> sounds) {
        if (sounds.isEmpty()) return;
        Location at = entry.origin.clone();
        player.getScheduler().run(plugin, Perf.main(task -> {
            for (Clip.Sound sound : sounds) player.playSound(at, sound.key(), sound.volume(), sound.pitch());
        }), null);
    }

    private void replacement(Live entry, Map<UUID, Viewer> online, boolean check, long now) {
        PacketBoard board = entry.replacement;
        if (board == null) return;
        List<String> lines = (entry.spec.bedrockText().isEmpty() ? settings.bedrockFallbackText()
                : entry.spec.bedrockText()).stream()
                .map(line -> line.replace("{name}", entry.source.name()))
                .toList();
        boolean first = board.rowCount() == 0;
        if (first || now - entry.refreshed >= settings.placeholderRefreshMillis()) {
            board.flatTop(BedrockView.textTop(lines.size(), settings.bedrockSpacing(), settings.bedrockTextScale()));
            board.ensureRows(lines.size());
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (Placeholders.has(line)) board.setPlaceholderText(i, line);
                else if (first) board.setText(i, TextFormat.parse(line));
            }
            entry.refreshed = now;
        }
        board.sync(online, check);
    }

    private void drop(Live entry) {
        for (Watch watch : entry.watches.values()) hide(entry, watch, 0);
        entry.watches.clear();
        if (entry.replacement != null) entry.replacement.remove();
        if (entry.hit != null) entry.hit.remove(outbox);
    }

    private void hitbox(Live entry) {
        if (entry.hit == null) return;
        Map<UUID, Player> players = new HashMap<>();
        entry.watches.forEach((uuid, watch) -> {
            if (watch.shown > 0 || watch.bedrock) players.put(uuid, watch.player);
        });
        BoundingBox box = entry.area.box();
        float width = (float) Math.min(settings.maxHitboxWidth(), Math.max(box.getWidthX(), box.getWidthZ()));
        entry.hit.sync(players, box.getCenterX(), box.getMinY(), box.getCenterZ(), width,
                (float) box.getHeight(), outbox);
    }

    boolean click(Player player, boolean leftClick) {
        Location eye = player.getEyeLocation();
        String world = player.getWorld().getName();
        String best = null;
        double nearest = settings.clickReach();
        for (Map.Entry<String, Live> candidate : live.entrySet()) {
            Live entry = candidate.getValue();
            ModelSpec spec = entry.spec;
            Target area = entry.area;
            if (spec == null || area == null || spec.trigger() != ModelSpec.Trigger.CLICK
                    || !spec.button().matches(leftClick) || !area.world().getName().equals(world)) continue;
            RayTraceResult hit = area.box().rayTrace(eye.toVector(), eye.getDirection(), nearest);
            if (hit == null) continue;
            nearest = hit.getHitPosition().distance(eye.toVector());
            best = candidate.getKey();
        }
        return best != null && trigger(best, player);
    }

    boolean click(String name, Player player, boolean leftClick) {
        Live entry = live.get(name);
        if (entry == null || entry.spec.trigger() != ModelSpec.Trigger.CLICK
                || !entry.spec.button().matches(leftClick)) return false;
        return trigger(name, player);
    }

    private boolean trigger(String name, Player player) {
        long now = System.currentTimeMillis();
        Long last = clicked.get(player.getUniqueId());
        if (last != null && now - last < settings.clickCooldownMillis()) return settings.clickCancel();
        clicked.put(player.getUniqueId(), now);
        clicks.add(new Click(name, player.getUniqueId()));
        return settings.clickCancel();
    }

    boolean play(String name) {
        Live entry = live.get(name);
        if (entry == null || entry.clip == null) return false;
        plays.add(name);
        return true;
    }

    CollisionEngine.Shape shape(String name) {
        Live entry = live.get(name);
        return entry == null ? null : new CollisionEngine.Shape(entry.origin.getWorld(), null,
                entry.origin.toVector(), entry.yaw, entry.pitch, entry.scale, entry.data);
    }

    BoundingBox box(String name) {
        Live entry = live.get(name);
        Target area = entry == null ? null : entry.area;
        return area == null ? null : area.box().clone();
    }

    DisplayStyle style(String name) {
        Live entry = live.get(name);
        return entry == null ? null : entry.spec.style();
    }

    Stats stats() {
        int viewers = 0;
        int parts = 0;
        for (Live entry : live.values()) {
            viewers += entry.watches.size();
            for (Watch watch : entry.watches.values()) parts += watch.shown;
        }
        return new Stats(live.size(), viewers, parts, packets.last(), lastNanos / 1000L);
    }

    void shutdown() {
        live.values().forEach(this::drop);
        live.clear();
        outbox.flush();
    }
}
