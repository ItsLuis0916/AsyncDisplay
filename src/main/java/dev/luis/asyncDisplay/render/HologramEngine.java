package dev.luis.asyncDisplay.render;

import java.util.function.BiConsumer;
import java.util.function.Function;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.image.ImageLayout;
import dev.luis.asyncDisplay.image.ImageMaps;
import dev.luis.asyncDisplay.image.ImageSpec;
import dev.luis.asyncDisplay.interact.Actions;
import dev.luis.asyncDisplay.interact.Gaze;
import dev.luis.asyncDisplay.interact.LookHint;
import dev.luis.asyncDisplay.life.LifeEngine;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.life.Panel;
import dev.luis.asyncDisplay.life.TextWidth;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.life.PlayerEffects;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.PageBar;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.life.Stage;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.seat.SeatManager;
import dev.luis.asyncDisplay.seat.Seats;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Placement;
import dev.luis.asyncDisplay.profile.ProfileSettings;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Countdowns;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Stream;

public final class HologramEngine implements Stage {

    public record Preview(Position position, byte billboard, float scale) {
    }

    public record Bounds(double bottom, double top) {
    }

    public record Stats(int objects, int rendered, int viewers, int entities, long tickMicros) {
    }

    public record ModelStats(int models, int viewers, int parts, int packets, long tickMicros) {
    }

    public record NpcStats(int npcs, int viewers, int rigs, int rigViewers, int rigParts, int rigPackets,
                           long rigMicros) {
    }

    public record PacketStats(int holograms, int npcs, int reactions) {
    }

    public record PageHint(int sign, int page, String color, String icon, String title) {
    }

    private record HintSource(DisplayObject source, LookHint.Spec spec, String kind) {
    }

    private static final String BEDROCK_SUFFIX = "~b";
    private static final String EDITOR_SUFFIX = "~e";
    private static final String NAMESPACE = "minecraft:";
    private static final int ATTACH_DEPTH = 8;
    private static final double VANILLA_REACH = 6.0D;
    private static final String ATTACH_KEY = Attach.KEY;
    private static final List<String> ITEM_TRANSFORMS = List.of("NONE", "THIRDPERSON_LEFTHAND",
            "THIRDPERSON_RIGHTHAND", "FIRSTPERSON_LEFTHAND", "FIRSTPERSON_RIGHTHAND", "HEAD", "GUI", "GROUND", "FIXED");

    private static final class Live {
        private DisplayObject source;
        private volatile HologramSpec spec;
        private volatile Attach attach;
        private boolean link;
        private PacketBoard java;
        private PacketBoard flat;
        private ImageFrames image;
        private AnimationState state;
        private HitBox hit;
        private boolean dirty;
        private long refreshed;
        private boolean touch;
        private boolean linked;
        private Position placed;
        private Target target;
        private double lift;
        private Pages pages;
        private Pages rows;
        private double rowPixels;
        private List<String> texts = List.of();
        private volatile String key;
    }

    private final Plugin plugin;
    private final Settings settings;
    private final ObjectStore store;
    private final BoardRenderer renderer;
    private final ModelEngine models;
    private final NpcEngine npcs;
    private final MenuEngine menus;
    private final PageButtons buttons;
    private final ProfileBoards profiles;
    private final Map<Integer, String> targets = new ConcurrentHashMap<>();
    private final Outbox wire = new Outbox();
    private final Set<UUID> refreshes = ConcurrentHashMap.newKeySet();
    private final Outbox outbox = new Outbox(wire::addAll);
    private final PacketCounter packets = new PacketCounter();
    private final PacketCounter reactions = new PacketCounter();
    private final LifeSettings lifeSettings;
    private final LifeEngine life;
    private final PlayerEffects effects;
    private final EditorMarks marks = new EditorMarks();
    private final CollisionEngine collisions;
    private final EntityBudget budget;
    private final ImageMaps images;

    private final Map<String, Live> live = new ConcurrentHashMap<>();
    private final Map<UUID, Viewer> online = new ConcurrentHashMap<>();
    private final Map<String, Preview> previews = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<UUID> resets = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<UUID> quits = new ConcurrentLinkedQueue<>();
    private final Map<String, World> worlds = new HashMap<>();
    private volatile Map<String, List<Live>> children = Map.of();
    private final Map<String, HintSource> hintSpecs = new HashMap<>();
    private volatile List<LookHint.Spot> hints = List.of();
    private final Gaze gaze = new Gaze();
    private boolean attachments = true;

    private long ticks;
    private volatile long lastTickNanos;
    private volatile boolean stopped;
    private boolean cleaned;
    private boolean rejoined;

    public HologramEngine(Plugin plugin, Settings settings, ObjectStore store,
                          ModelLibrary library, SkinService skins, Actions actions,
                          BiConsumer<String, String> warn) {
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        this.renderer = new BoardRenderer(settings::placeholderRefreshMillis);
        this.models = new ModelEngine(plugin, settings, store, library, targets, wire);
        this.npcs = new NpcEngine(plugin, settings, store, skins, targets, wire);
        this.menus = new MenuEngine(plugin, settings, actions, targets, wire);
        this.buttons = new PageButtons(plugin, outbox, settings.moveTicks());
        this.lifeSettings = LifeSettings.read(settings.file());
        TextEffect.configure(settings.file());
        PageBar.configure(settings.file());
        ViewCone.configure(settings.file());
        this.renderer.cacheFolds(settings.foldCache());
        this.budget = new EntityBudget(settings.budgetRules());
        Sounds.install(plugin, settings.file(), HologramEngine::real);
        this.effects = new PlayerEffects(plugin, actions);
        this.life = new LifeEngine(lifeSettings, this, effects);
        this.profiles = new ProfileBoards(plugin, outbox, store, life, ProfileSettings.read(settings.file()),
                lineHeight(), settings.textCenter(), settings.moveTicks(), targets, lifeSettings.glyphWidths(), skins, npcs);
        this.collisions = new CollisionEngine(plugin, settings, store, targets);
        this.images = new ImageMaps(
                plugin.getDataFolder().toPath().resolve(settings.file().getString("images.folder", "images")),
                settings.file(), (name, failure) -> warn.accept(failure.key(),
                        failure.value().isEmpty() ? name : name + ": " + failure.value()));
        npcs.followers(this::followAttached);
        npcs.budget(budget);
    }

    private void followAttached(String npc, Player viewer, double raise, float factor, int span,
                                BiConsumer<Player, PacketWrapper<?>> sink) {
        for (Live entry : children.getOrDefault(npc, List.of())) {
            if (entry.attach == null || !entry.attach.to().equals(npc)) continue;
            double offset = entry.attach.lift(factor, raise);
            entry.java.follow(viewer, offset, factor, span, sink);
            if (entry.flat != null) entry.flat.follow(viewer, offset, factor, span, sink);
        }
    }

    private double crown(String name, double row, int depth) {
        Bounds bounds = bounds(name);
        double top = Math.max(bounds == null ? 0.0D : bounds.top(), npcs.nameTop(name));
        if (depth <= 0) return top;
        for (Map.Entry<String, Live> other : live.entrySet()) {
            Attach attach = other.getValue().attach;
            if (attach == null || !attach.to().equals(name)) continue;
            top = EditorMarks.stacked(top, attach.y() + crown(other.getKey(), row, depth - 1), row);
        }
        return top;
    }

    public void viewer(Viewer viewer) {
        online.put(viewer.player().getUniqueId(), viewer);
    }

    public static boolean real(Player player) {
        return PacketDisplay.reachable(player);
    }

    public static int sendChunks(int configured, int server) {
        return configured <= server ? 0 : Math.min(32, configured);
    }

    public void quit(UUID uuid) {
        online.remove(uuid);
        ClientCost.quit(uuid);
        images.forget(uuid);
        Sounds.get().forget(uuid);
        menus.quit(uuid);
        buttons.forget(uuid);
        quits.add(uuid);
    }

    public void reset(Viewer viewer) {
        UUID uuid = viewer.player().getUniqueId();
        online.put(uuid, viewer);
        resets.add(uuid);
    }

    public void refresh(Viewer viewer) {
        refreshes.add(viewer.player().getUniqueId());
        reset(viewer);
    }

    private void purge(UUID uuid) {
        Viewer viewer = online.get(uuid);
        if (refreshes.remove(uuid) && viewer != null) {
            int[] shown = ClientCost.shownIds(uuid);
            if (shown.length > 0) wire.add(viewer.player(), new WrapperPlayServerDestroyEntities(shown));
        }
        ClientCost.forgetShown(uuid);
    }

    public void preview(String name, Preview preview) {
        if (preview == null) previews.remove(name);
        else previews.put(name, preview);
    }

    public void editor(UUID uuid, String highlight) {
        marks.editor(uuid, highlight);
    }

    public void editorOff(UUID uuid) {
        marks.off(uuid);
    }

    public void ghost(UUID uuid, String name) {
        collisions.ghost(uuid, name);
    }

    public void unghost(UUID uuid, String name) {
        collisions.unghost(uuid, name);
    }

    public boolean supports(Player player) {
        return collisions.supports(player);
    }

    private CollisionEngine.Shape shape(DisplayObject object) {
        String name = object.name();
        if (object.type() == ObjectType.MODEL) return models.shape(name);
        if (object.type() == ObjectType.NPC) {
            Target npc = npcs.target(name);
            return npc == null ? null : CollisionEngine.Shape.body(npc.world(), npcs.box(name));
        }
        Live entry = live.get(name);
        return entry == null || entry.target == null ? null
                : CollisionEngine.Shape.body(entry.target.world(), entry.target.box());
    }

    public HologramSpec spec(String name) {
        Live entry = live.get(name);
        return entry == null ? null : entry.spec;
    }

    public DisplayStyle style(String name) {
        HologramSpec spec = spec(name);
        if (spec != null) return spec.style();
        DisplayStyle style = models.style(name);
        return style == null ? npcs.style(name) : style;
    }

    public BoundingBox box(String name) {
        BoundingBox box = models.box(name);
        if (box == null) box = npcs.box(name);
        return box == null ? menus.box(name) : box;
    }

    public boolean click(Player player, boolean leftClick) {
        if (widget(player, leftClick, menus.hovered(player.getUniqueId()))) return true;
        String barrier = collisions.aimed(player, settings.clickReach());
        return barrier != null && clickTarget(player, barrier, leftClick);
    }

    public boolean aimed(Location eye, double limit) {
        return life.aimsAny(eye.getWorld(), eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), limit);
    }

    public boolean hinting() {
        return gaze.hints();
    }

    public Gaze.Look look(UUID uuid, Location eye, double hand, double click, double cos) {
        Gaze.Look look = gaze.look(eye, hand, click, cos);
        double card = profiles.active(uuid) ? profiles.reach() : 0.0D;
        return card <= look.widget() ? look
                : new Gaze.Look(Math.max(look.ray(), card), card, look.click(), look.facing());
    }

    public LookHint.Spot hinted(Location eye, double hand, double sight) {
        return gaze.hinted(eye, hand, sight);
    }

    private void gaze() {
        life.gaze(gaze);
        for (LookHint.Spot spot : hints) gaze.hint(spot, target(spot.name()));
        ApiHooks.looks((name, reach) -> gaze.sight(name, target(name), reach));
        menus.gaze(gaze);
        live.forEach((name, entry) -> {
            if (entry.pages != null) gaze.widget(name, entry.target, buttons.reach());
            if (entry.rows != null) gaze.widget(name, entry.target, profiles.reach());
        });
        gaze.publish(Math.max(VANILLA_REACH, settings.clientReach()), lifeSettings.holdPadding());
    }

    private void hints() {
        if (!settings.lookHint()) {
            hints = List.of();
            hintSpecs.clear();
            return;
        }
        List<LookHint.Spot> next = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        live.forEach((name, entry) -> {
            if (entry.hit != null) hint(name, next, seen);
        });
        npcs.clickables(name -> hint(name, next, seen));
        models.clickables(name -> hint(name, next, seen));
        hintSpecs.keySet().retainAll(seen);
        hints = List.copyOf(next);
    }

    private void hint(String name, List<LookHint.Spot> sink, Set<String> seen) {
        String carrier = carrier(name);
        LookHint.Spec spec = LookHint.Spec.pick(hintSpec(name, seen), carrier == null ? null : hintSpec(carrier, seen));
        if (spec == null || !spec.enabled()) return;
        double reach = Math.max(life.swingReach(name), carrier == null ? 0.0D : life.swingReach(carrier));
        String kind = hintKind(name);
        if (kind.equals(LookHint.STANDARD_KIND) && carrier != null) kind = hintKind(carrier);
        sink.add(new LookHint.Spot(name, spec.text(), reach, kind));
    }

    private LookHint.Spec hintSpec(String name, Set<String> seen) {
        DisplayObject object = store.get(name);
        if (object == null) return null;
        seen.add(name);
        HintSource cached = hintSpecs.get(name);
        if (cached != null && cached.source() == object) return cached.spec();
        LookHint.Spec spec = LookHint.Spec.read(object);
        hintSpecs.put(name, new HintSource(object, spec, LookHint.kind(List.of(object))));
        return spec;
    }

    private String hintKind(String name) {
        HintSource cached = hintSpecs.get(name);
        return cached == null ? LookHint.STANDARD_KIND : cached.kind();
    }

    public boolean aims(boolean leftClick) {
        return life.reach(leftClick) > 0.0D || menus.active();
    }

    public boolean menuAimed(UUID uuid) {
        return menus.aimed(uuid) || buttons.aimed(uuid) || profiles.aimed(uuid);
    }

    public PageHint pageHint(UUID uuid) {
        PageButtons.Hint hint = buttons.hint(uuid);
        return hint == null ? null : new PageHint(hint.sign(), hint.page() + 1, hint.color(), hint.icon(), hint.title());
    }

    public boolean aim(Player player, boolean leftClick) {
        if (widget(player, leftClick, menus.hovered(player.getUniqueId()))) return true;
        double reach = life.reach(leftClick);
        if (reach <= 0.0D) return false;
        Location eye = player.getEyeLocation();
        RayTraceResult block = player.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach,
                FluidCollisionMode.NEVER, true);
        double limit = block == null ? reach : block.getHitPosition().distance(eye.toVector());
        LifeEngine.Aim aim = life.aim(eye.getWorld(), eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(),
                eye.getPitch(), leftClick, limit);
        if (aim == null || !viewing(player.getUniqueId(), aim.name())) return false;
        if (ApiHooks.clicked(player, aim.name(), leftClick)) return true;
        return life.click(aim.name(), player.getUniqueId(), leftClick, aim.distance());
    }

    public String target(int entityId) {
        return targets.get(entityId);
    }

    public boolean clickTarget(Player player, String name, boolean leftClick) {
        if (widget(player, leftClick, null)) return true;
        DisplayObject object = store.get(name);
        if (object == null) return false;
        String carrier = object.type() == ObjectType.HOLOGRAM ? carrier(name) : null;
        if (!reachable(player, name) || carrier != null && !ApiHooks.sees(player.getUniqueId(), carrier)) return false;
        if (ApiHooks.clicked(player, carrier == null ? name : carrier, leftClick)) return true;
        SeatManager seats = SeatManager.get();
        if (!leftClick && seats != null && seats.sitOn(player, name)) return true;
        boolean handled = switch (object.type()) {
            case HOLOGRAM, MODEL, NPC -> false;
            case MENU -> menus.click(name, player, leftClick);
        };
        Location eye = player.getEyeLocation();
        double distance = life.distance(name, eye.getWorld(), eye.getX(), eye.getY(), eye.getZ());
        return life.click(name, player.getUniqueId(), leftClick, distance) || handled;
    }

    private boolean widget(Player player, boolean leftClick, String menu) {
        UUID uuid = player.getUniqueId();
        PageButtons.Hint arrow = buttons.hint(uuid);
        String name = menu != null ? menu : arrow != null && arrow.sign() != 0 ? arrow.name() : profiles.hovered(uuid);
        if (name == null) return false;
        String carrier = carrier(name);
        if (ApiHooks.clicked(player, carrier == null ? name : carrier, leftClick)) return true;
        return menu != null && menus.click(player, leftClick) || buttons.click(player, life::turn)
                || profiles.click(player);
    }

    private boolean viewing(UUID viewer, String name) {
        return ApiHooks.sees(viewer, name) && (handle(name, viewer) != null || menus.target(name, viewer) != null);
    }

    private boolean reachable(Player player, String name) {
        UUID uuid = player.getUniqueId();
        if (!viewing(uuid, name)) return false;
        Target target = menus.target(name, uuid);
        if (target == null) target = target(name);
        AttributeInstance own = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double limit = Math.max(Math.max(lifeSettings.clickRange(), life.swingReach(name)),
                Math.max(Math.max(settings.clickReach(), settings.clientReach()), own == null ? 0.0D : own.getValue()));
        Location eye = player.getEyeLocation();
        return inReach(target, eye.getWorld(), eye.getX(), eye.getY(), eye.getZ(), limit);
    }

    static boolean inReach(Target target, World world, double x, double y, double z, double limit) {
        if (target == null || target.world() != world) return false;
        BoundingBox box = target.box();
        double dx = Math.max(0.0D, Math.max(box.getMinX() - x, x - box.getMaxX()));
        double dy = Math.max(0.0D, Math.max(box.getMinY() - y, y - box.getMaxY()));
        double dz = Math.max(0.0D, Math.max(box.getMinZ() - z, z - box.getMaxZ()));
        return dx * dx + dy * dy + dz * dz <= limit * limit;
    }

    String carrier(String name) {
        String current = name;
        for (int depth = 0; depth < ATTACH_DEPTH; depth++) {
            Live entry = live.get(current);
            if (entry == null) break;
            Attach attach = entry.attach;
            if (attach == null || !entry.link || attach.to().equals(name)) break;
            current = attach.to();
        }
        return current.equals(name) || live.containsKey(current) ? null : current;
    }

    private boolean carrierClicks(String name) {
        String carrier = carrier(name);
        return carrier != null && (npcs.clickable(carrier) || models.clickable(carrier)
                || ApiHooks.carries(carrier, store.temporary(carrier)));
    }

    @Override
    public Target target(String name) {
        Live entry = live.get(name);
        if (entry != null) return entry.target;
        Target model = models.target(name);
        return model != null ? model : npcs.target(name);
    }

    @Override
    public Object handle(String name, UUID viewer) {
        Live entry = live.get(name);
        if (entry != null) {
            if (entry.image != null) return entry.image.sees(viewer) ? entry.image : null;
            if (entry.java.sees(viewer)) return entry.java;
            return entry.flat != null && entry.flat.sees(viewer) ? entry.flat : null;
        }
        Object model = models.handle(name, viewer);
        return model != null ? model : npcs.handle(name, viewer);
    }

    @Override
    public boolean turns(Object handle) {
        return handle instanceof PacketBoard board && !board.flat();
    }

    @Override
    public boolean flat(Object handle) {
        return handle instanceof PacketBoard board && board.flat();
    }

    @Override
    public void show(String name, UUID viewer, Overlay overlay) {
        long before = queued();
        apply(name, viewer, overlay);
        carry(name, viewer, overlay);
        reactions.add(Math.max(0L, queued() - before));
    }

    private void carry(String name, UUID viewer, Overlay overlay) {
        DisplayObject object = store.get(name);
        Viewer watching = online.get(viewer);
        if (object == null || watching == null || object.type() == ObjectType.NPC) return;
        followAttached(name, watching.player(), overlay.lift(), overlay.scale(), overlay.ticks(), outbox::add);
    }

    private long queued() {
        return packets.pending() + outbox.size() + models.queued() + npcs.queued();
    }

    private void apply(String name, UUID viewer, Overlay overlay) {
        Live entry = live.get(name);
        if (entry == null) {
            models.show(name, viewer, overlay);
            npcs.show(name, viewer, overlay);
            return;
        }
        Viewer watching = online.get(viewer);
        if (watching == null) return;
        if (entry.image != null) entry.image.glow(watching.player(), overlay.glow() != null);
        if (entry.java.sees(viewer)) entry.java.show(watching.player(), overlay, outbox::add);
        if (entry.flat != null && entry.flat.sees(viewer)) entry.flat.show(watching.player(), overlay, outbox::add);
    }

    @Override
    public void gesture(String name, UUID viewer, String emote) {
        List<Emote> chain = Emote.chain(emote);
        if (!chain.isEmpty()) npcs.emote(name, viewer, chain);
    }

    @Override
    public void animate(String name, UUID viewer, String clip) {
        models.play(name, viewer, clip);
    }

    @Override
    public void flush() {
        packets.add(outbox.flush());
        models.flush();
        npcs.flush();
    }

    public LifeEngine.Stats lifeStats() {
        return life.stats();
    }

    public boolean emote(String name, UUID viewer, Emote emote) {
        return npcs.emote(name, viewer, List.of(emote));
    }

    public boolean emote(String name, UUID viewer, List<Emote> chain) {
        return npcs.emote(name, viewer, chain);
    }

    public Position position(String name) {
        Preview preview = previews.get(name);
        if (preview != null) return preview.position();
        DisplayObject object = store.get(name);
        if (object == null) return null;
        Live entry = live.get(name);
        Attach attach = entry != null ? entry.attach : object.type() == ObjectType.MENU ? attach(object) : null;
        return anchored(object, attach, ATTACH_DEPTH);
    }

    private Position anchored(DisplayObject object, Attach attach, int depth) {
        if (object.type() == ObjectType.NPC) {
            Position current = npcs.position(object.name());
            return current == null ? object.position() : current;
        }
        if (attach == null || depth <= 0) return object.position();
        DisplayObject other = store.get(attach.to());
        if (other == null) return object.position();
        Preview preview = previews.get(other.name());
        Live entry = live.get(other.name());
        Position target = preview != null ? preview.position()
                : anchored(other, entry == null ? null : entry.attach, depth - 1);
        return attach.at(target, object.position());
    }

    public void place(ConfigurationSection config, Position wanted) {
        Attach attach = Attach.read(config);
        Position target = attach == null ? null : position(attach.to());
        if (target != null && target.world().equals(wanted.world())) Attach.offset(config, target, wanted);
        else Placement.move(config, wanted);
    }

    public synchronized ModelStats modelStats() {
        ModelEngine.Stats stats = models.stats();
        return new ModelStats(stats.models(), stats.viewers(), stats.parts(), stats.packets(), stats.micros());
    }

    public double nameTop(String name) {
        return npcs.nameTop(name);
    }

    public Bounds bounds(String name) {
        BoundingBox box = box(name);
        Position at = position(name);
        if (box != null && at != null) {
            return new Bounds(box.getMinY() - at.y(), box.getMaxY() - at.y());
        }
        HologramSpec spec = spec(name);
        return spec == null ? null : extent(spec);
    }

    private Bounds extent(HologramSpec spec) {
        Bounds raw = drawn(spec);
        double lift = anchor(spec, raw);
        return lift == 0.0D ? raw : new Bounds(raw.bottom() + lift, raw.top() + lift);
    }

    static double anchor(HologramSpec spec, Bounds drawn) {
        if (!spec.animated()) return 0.0D;
        if (!spec.singleDisplay()) return -drawn.bottom();
        AnimationSettings animation = spec.animation();
        int rows = animation.frames().stream().mapToInt(frame -> frame.lines().size()).max().orElse(1);
        return Math.max(0, rows - 1) * animation.rowSpacing() * spec.style().scale() * animation.scale();
    }

    private Bounds drawn(HologramSpec spec) {
        double row = settings.rowHeight();
        double scale = spec.style().scale();
        if (spec.singleDisplay()) {
            scale *= spec.animation().scale();
            double line = lineHeight();
            double start = spec.animation().rowStartOffset();
            return new Bounds(spec.animation().blockOffset(blockRows(spec), line) * scale, (start + line) * scale);
        }
        if (spec.animated()) {
            scale *= spec.animation().scale();
            int rows = spec.animation().frames().stream().mapToInt(frame -> frame.lines().size()).max().orElse(1);
            double spacing = spec.animation().rowSpacing();
            return new Bounds(-Math.max(0, rows - 1) * spacing * scale, row * scale);
        }
        return switch (spec.content()) {
            case TEXT -> new Bounds(0.0D, Math.max(1, spec.text().size()) * row * scale);
            case ITEM -> new Bounds(-0.5D * scale, 0.5D * scale);
            case BLOCK -> new Bounds(0.0D, scale);
            case IMAGE -> new Bounds(0.0D, Math.min(spec.image().height(), images.maxBlocks()));
        };
    }

    private double lineHeight() {
        return settings.textCenter() * 2.0D;
    }

    private int visualRows(String raw, DisplayStyle style) {
        return TextWidth.rows(TextFormat.parse(Placeholders.measured(TextEffect.bodies(raw))),
                lifeSettings.glyphWidths(), style.lineWidth());
    }

    private int blockRows(HologramSpec spec) {
        return spec.animation().frames().stream()
                .mapToInt(frame -> visualRows(TextEffect.bodies(frame.lines()), spec.style()))
                .max().orElse(1);
    }

    public synchronized void tick() {
        if (stopped) return;
        if (!Perf.on()) {
            run();
            return;
        }
        long bytes = Perf.allocated();
        long started = System.nanoTime();
        run();
        Perf.async(System.nanoTime() - started, Perf.allocated() - bytes);
    }

    private void run() {
        long now = System.currentTimeMillis();
        ticks += settings.tickPeriod();
        for (UUID left : ViewerReset.drain(quits)) ViewerReset.guard(() -> profiles.forget(left));
        List<UUID> reborn = ViewerReset.drain(resets);
        Map<UUID, Viewer> snapshot = ViewerReset.snapshot(online, reborn);
        for (UUID reset : reborn) {
            purge(reset);
            for (Live entry : live.values()) {
                ViewerReset.guard(() -> {
                    entry.java.forgetViewer(reset);
                    if (entry.flat != null) entry.flat.forgetViewer(reset);
                    if (entry.hit != null) entry.hit.forget(reset, outbox);
                    if (entry.image != null) entry.image.forget(reset);
                });
            }
            images.forget(reset);
            menus.reset(reset);
            buttons.reset(reset);
            profiles.forget(reset);
        }

        boolean rangeTick = ticks % settings.viewerCheckTicks() < settings.tickPeriod() || rejoined;
        rejoined = !reborn.isEmpty();
        if (rangeTick && budget.rules().on()) budget.plan(snapshot, budgetItems());
        Perf.stage(0, () -> npcs.tick(snapshot, previews, reborn, now, rangeTick));
        Perf.stage(1, () -> {
            holograms(now, snapshot, rangeTick);
            menus.tick(store.all(), snapshot, now, this::menuAt);
        });
        Perf.stage(2, () -> models.tick(snapshot, previews, reborn, now, rangeTick));
        Perf.stage(3, () -> packets.add(collisions.tick(snapshot, reborn, this::shape, now, rangeTick)));
        Perf.stage(4, () -> life.tick(store.all(), snapshot, reborn, now, settings.tickPeriod()));
        ApiHooks.ticked(snapshot, this::target);
        if (rangeTick) hints();
        gaze();
        if (rangeTick) Countdowns.sync(store.all());
        Perf.stage(5, () -> marks(snapshot, reborn, rangeTick));
        Perf.stage(6, wire::flush);
        packets.roll();
        reactions.roll();
        models.packets().roll();
        npcs.packets().roll();
    }

    private void marks(Map<UUID, Viewer> snapshot, List<UUID> reborn, boolean rangeTick) {
        if (marks.idle()) return;
        List<UUID> gone = marks.drainLeft();
        for (PacketBoard label : marks.labels.values()) {
            gone.forEach(label::forgetViewer);
            reborn.forEach(label::forgetViewer);
        }
        highlight();
        labels(marks.viewers(snapshot), rangeTick);
        flush();
    }

    private void highlight() {
        Overlay glow = new Overlay(1.0F, 0.0F, 0.0F, settings.highlightColor(), null, 0);
        Set<UUID> players = new HashSet<>(marks.lit.keySet());
        players.addAll(marks.highlights().keySet());
        for (UUID uuid : players) {
            Set<String> wanted = new HashSet<>();
            String aimed = marks.highlights().get(uuid);
            if (aimed != null && !aimed.equals(EditorMarks.NOTHING)) wanted.add(aimed);
            for (String old : marks.lit.getOrDefault(uuid, Set.of())) {
                if (!wanted.contains(old)) apply(old, uuid, Overlay.NONE);
            }
            if (wanted.isEmpty()) marks.lit.remove(uuid);
            else marks.lit.put(uuid, wanted);
            for (String name : wanted) apply(name, uuid, glow);
        }
    }

    private void labels(Map<UUID, Viewer> viewers, boolean rangeTick) {
        if (viewers.isEmpty() || !settings.editorLabels()) {
            marks.labels.values().forEach(PacketBoard::remove);
            marks.labels.clear();
            return;
        }
        marks.labels.entrySet().removeIf(entry -> {
            if (store.get(entry.getKey()) != null) return false;
            entry.getValue().remove();
            return true;
        });
        DisplayStyle style = settings.editorLabelStyle();
        for (DisplayObject object : store.all()) {
            String name = object.name();
            PacketBoard label = marks.labels.get(name);
            if (label != null && !rangeTick && !previews.containsKey(name)) continue;
            Position at = position(name);
            World world = at == null ? null : Bukkit.getWorld(at.world());
            if (world == null) {
                if (label != null) {
                    label.remove();
                    marks.labels.remove(name);
                }
                continue;
            }
            double row = settings.rowHeight() * style.scale() + settings.editorLabelOffset();
            double lift = crown(name, row, ATTACH_DEPTH) + settings.editorLabelOffset();
            org.bukkit.Location origin = new org.bukkit.Location(world, at.x(), at.y() + lift, at.z());
            boolean created = label == null;
            if (created) {
                label = board(name + EDITOR_SUFFIX, origin, false);
                label.style(style);
                label.content(display -> {
                });
                marks.labels.put(name, label);
            }
            label.origin(origin);
            label.lines(List.of(settings.editorLabelFormat().replace("{name}", name)), created, style.scale());
            label.sync(viewers, rangeTick || created);
        }
    }

    private void holograms(long now, Map<UUID, Viewer> snapshot, boolean rangeTick) {
        long started = System.nanoTime();
        if (rangeTick) worlds.clear();
        for (Iterator<Map.Entry<String, Live>> iterator = live.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Live> entry = iterator.next();
            DisplayObject kept = store.get(entry.getKey());
            if (kept != null && kept.type() == ObjectType.HOLOGRAM) continue;
            drop(entry.getKey(), entry.getValue());
            iterator.remove();
        }

        for (DisplayObject object : store.all()) {
            if (object.type() != ObjectType.HOLOGRAM) continue;
            try {
                tickOne(object, now, snapshot, rangeTick);
            } catch (RuntimeException exception) {
                Live broken = live.remove(object.name());
                if (broken != null) drop(object.name(), broken);
            }
        }
        if (attachments) {
            attachments = false;
            children = children();
        }
        packets.add(outbox.flush());
        lastTickNanos = System.nanoTime() - started;
    }

    private List<EntityBudget.Item> budgetItems() {
        Map<String, EntityBudget.Item> items = npcs.budgetItems();
        List<Live> attached = new ArrayList<>();
        for (Live entry : live.values()) {
            entry.key = root(entry);
            if (!entry.key.equals(entry.source.name())) {
                attached.add(entry);
                continue;
            }
            EntityBudget.Item item = item(entry);
            if (item != null) items.put(entry.key, item);
        }
        for (Live entry : attached) {
            EntityBudget.Item carrier = items.get(entry.key);
            if (carrier != null) {
                items.put(entry.key, carrier.plus(cost(entry)));
                continue;
            }
            EntityBudget.Item item = item(entry);
            if (item != null) items.put(entry.key, item);
        }
        return new ArrayList<>(items.values());
    }

    private EntityBudget.Item item(Live entry) {
        if (entry.target == null) return null;
        BoundingBox box = entry.target.box();
        int cost = cost(entry);
        return new EntityBudget.Item(entry.key, entry.target.world(), box.getCenterX(), box.getCenterY(),
                box.getCenterZ(), Math.max(box.getHeight(), Math.max(box.getWidthX(), box.getWidthZ())),
                entry.java.style().viewDistance(), cost, cost, Double.MAX_VALUE);
    }

    private static int cost(Live entry) {
        return Math.max(1, entry.java.rowCount()) * (entry.java.style().twinned() ? 2 : 1)
                + (entry.hit == null ? 0 : 1) + (entry.image == null ? 0 : entry.image.tileCount());
    }

    private String root(Live entry) {
        String key = entry.source.name();
        Attach attach = entry.attach;
        for (int depth = 0; attach != null && depth < ATTACH_DEPTH; depth++) {
            key = attach.to();
            Live parent = live.get(key);
            attach = parent == null ? null : parent.attach;
        }
        return key;
    }

    private Map<String, List<Live>> children() {
        return group(live.values(), entry -> entry.attach == null ? null : entry.attach.to());
    }

    static <T> Map<String, List<T>> group(Iterable<T> items, Function<T, String> parent) {
        Map<String, List<T>> found = new HashMap<>();
        for (T item : items) {
            String key = parent.apply(item);
            if (key != null) found.computeIfAbsent(key, ignored -> new ArrayList<>()).add(item);
        }
        return found;
    }

    public PacketStats packetStats() {
        return new PacketStats(packets.last(), npcs.packets().last(), reactions.last());
    }

    private void tickOne(DisplayObject object, long now, Map<UUID, Viewer> snapshot, boolean rangeTick) {
        String name = object.name();
        Live entry = live.get(name);
        Preview preview = previews.get(name);
        Attach attach = entry != null && entry.source == object ? entry.attach : attach(object);
        Position position = preview == null ? anchored(object, attach, ATTACH_DEPTH) : preview.position();
        World world = world(position.world());
        if (world == null) {
            if (entry != null) {
                live.remove(name);
                drop(name, entry);
            }
            return;
        }

        if (entry == null || entry.source != object) {
            entry = apply(object, entry, attach, position.toLocation(world), now);
        }
        HologramSpec spec = entry.spec;

        DisplayStyle style = preview == null ? spec.style() : spec.style().with(preview.billboard(), preview.scale());
        boolean restyle = !style.equals(entry.java.style());
        boolean moved = !position.equals(entry.placed) || entry.java.origin().getWorld() != world;
        if (restyle || moved) {
            restyle(entry.java, style, position, world, restyle);
            if (entry.flat != null) restyle(entry.flat, style, position, world, restyle);
        }
        if (restyle) {
            renderer.forget(name);
            renderer.forget(name + BEDROCK_SUFFIX);
                entry.dirty = true;
        }

        boolean check = rangeTick || entry.dirty;
        if (entry.dirty || !position.equals(entry.placed)) {
            entry.placed = position;
            entry.target = target(entry, position, world, style);
            entry.java.cull(cullBox(entry, position));
        }
        if (entry.pages != null) {
            Live shown = entry;
            Location origin = entry.java.origin().clone().add(0.0D, entry.lift, 0.0D);
            buttons.sync(name, spec, entry.pages, style, geometry(entry.pages, style), origin, snapshot,
                    entry.java::sees, uuid -> shown.flat != null && shown.flat.sees(uuid),
                    uuid -> life.page(name, uuid), profiles::open, now);
        }
        if (entry.rows != null) {
            Location origin = entry.java.origin().clone().add(0.0D, entry.lift, 0.0D);
            profiles.sync(name, new ProfileBoards.Board(entry.rows, style, origin, entry.rowPixels,
                    lifeSettings.charWidth() / TextWidth.GLYPH, entry.java), snapshot, entry.java::sees,
                    uuid -> life.page(name, uuid), now);
        }
        if (spec.content() == HologramSpec.Content.IMAGE) {
            if (rangeTick && entry.image != null && entry.image.failed() && images.due(spec.image())) {
                Live admitted = entry;
                entry.image.remove();
                entry.image = new ImageFrames(name, images.load(name, spec.image()), images, targets,
                        uuid -> budget.allows(uuid, admitted.key), spec.bedrockVisible());
                entry.image.counter(packets);
            }
            if (entry.image != null) entry.image.sync(snapshot, check, position, world, style, now);
            interaction(entry, name, position, style, check || preview != null || attach != null);
            entry.dirty = false;
            return;
        }
        if (idle(entry, preview, check, snapshot)) {
            if (spec.framed()) entry.state.advance(now);
            return;
        }
        if (!check && preview == null && attach == null && distant(entry)
                && (!spec.framed() || renderer.resting(entry.java, entry.state))) {
            entry.java.flushStale(TextEffect.viewCos(), TextEffect.viewNear());
            return;
        }
        boolean replaced = spec.animated() && !spec.bedrockText().isEmpty();
        PacketBoard moving = replaced ? null : entry.flat;
        if (spec.framed()) {
            boolean hold = !entry.dirty && frozen(entry.java, settings.boardAnimateDistance())
                    && (moving == null || !moving.within(settings.boardAnimateDistance()))
                    && renderer.resting(entry.java, entry.state);
            if (!hold) entry.state.advance(now);
            renderFramed(entry.java, spec, entry.state, snapshot, check, now, hold);
            if (moving != null) renderFramed(moving, spec, entry.state, snapshot, check, now, hold);
        }
        if (!spec.animated() || replaced) {
            PacketBoard still = spec.animated() ? null : entry.java;
            boolean refresh = now - entry.refreshed >= settings.placeholderRefreshMillis();
            if (entry.dirty || refresh) {
                if (still != null) renderStatic(still, spec, style, entry.dirty);
                if (entry.flat != null) renderStatic(entry.flat, spec, style, entry.dirty);
                entry.refreshed = now;
            }
            if (still != null) still.sync(snapshot, check);
            if (entry.flat != null) entry.flat.sync(snapshot, check);
        }
        interaction(entry, name, position, style, check || preview != null || attach != null);
        entry.dirty = false;
    }

    private void interaction(Live entry, String name, Position position, DisplayStyle style, boolean sync) {
        boolean linked = life.clicks(name) || carrierClicks(name) || ApiHooks.clickable(name);
        if (linked != entry.linked) {
            entry.linked = linked;
            touch(entry, name);
        }
        if (entry.hit != null && sync) hitbox(entry, position, style);
    }

    private Position menuAt(DisplayObject object, Attach attach) {
        Preview preview = previews.get(object.name());
        return preview != null ? preview.position() : anchored(object, attach, ATTACH_DEPTH);
    }

    private boolean distant(Live entry) {
        double distance = settings.boardAnimateDistance();
        if (distance <= 0.0D || entry.java.rowCount() == 0) return false;
        return !entry.java.within(distance) && (entry.flat == null || !entry.flat.within(distance));
    }

    private boolean idle(Live entry, Preview preview, boolean check, Map<UUID, Viewer> snapshot) {
        if (entry.dirty || preview != null || entry.java.viewerCount() > 0) return false;
        if (entry.flat != null && entry.flat.viewerCount() > 0) return false;
        if (!check) return true;
        return !entry.java.wanted(snapshot) && (entry.flat == null || !entry.flat.wanted(snapshot));
    }

    private World world(String name) {
        World world = worlds.get(name);
        if (world != null) return world;
        world = Bukkit.getWorld(name);
        if (world != null) worlds.put(name, world);
        return world;
    }

    private static Attach attach(DisplayObject object) {
        return object.yaml().contains(ATTACH_KEY) ? Attach.read(object.config()) : null;
    }

    private void restyle(PacketBoard board, DisplayStyle style, Position position, World world, boolean restyle) {
        if (restyle) board.style(style);
        board.origin(position.toLocation(world));
        if (restyle) board.refreshRows();
    }

    private void renderFramed(PacketBoard board, HologramSpec spec, AnimationState state,
                              Map<UUID, Viewer> snapshot, boolean check, long now, boolean hold) {
        board.flatTop(0.0D);
        if (!hold) renderer.render(board, spec.animation(), state, now);
        board.sync(snapshot, check);
        board.flushStale(TextEffect.viewCos(), TextEffect.viewNear());
    }

    static boolean frozen(PacketBoard board, double animateDistance) {
        return animateDistance > 0.0D && board.rowCount() > 0 && board.viewerCount() > 0 && !board.within(animateDistance);
    }

    private void renderStatic(PacketBoard board, HologramSpec spec, DisplayStyle style, boolean dirty) {
        float scale = style.scale();
        if (board.flat() || spec.content() == HologramSpec.Content.TEXT) {
            boolean own = board.flat()
                    && (spec.content() != HologramSpec.Content.TEXT || !spec.bedrockText().isEmpty());
            board.lines(own ? spec.bedrockText() : spec.text(), dirty, scale);
            return;
        }

        board.ensureRows(1);
        board.trimTo(1);
        if (dirty) {
            float shift = spec.content() == HologramSpec.Content.BLOCK ? -0.5F * scale : 0.0F;
            board.setTransformAndOpacity(0, new Vector3f(shift, 0.0F, shift), new Vector3f(scale, scale, scale),
                    0, 0, style.textOpacity() & 0xFF);
        }
    }

    private void hitbox(Live entry, Position position, DisplayStyle style) {
        Map<UUID, Player> players = new HashMap<>();
        entry.java.viewers().forEach(viewer -> players.put(viewer.player().getUniqueId(), viewer.player()));
        if (entry.flat != null) {
            entry.flat.viewers().forEach(viewer -> players.put(viewer.player().getUniqueId(), viewer.player()));
        }
        if (entry.image != null) players.putAll(entry.image.players());
        BoundingBox box = entry.target.box();
        double bottom = joined(box.getMinY(), entry);
        entry.hit.sync(players, box.getCenterX(), bottom, box.getCenterZ(),
                hitWidth(box, settings.maxHitboxWidth()), (float) (box.getMaxY() - bottom), outbox);
    }

    static float hitWidth(BoundingBox box, double max) {
        return (float) Math.min(max, Math.max(box.getWidthX(), box.getWidthZ()));
    }

    private double joined(double bottom, Live entry) {
        if (entry.attach == null || !entry.link) return bottom;
        String carrier = carrier(entry.source.name());
        Target below = carrier == null ? null : target(carrier);
        if (below == null || below.world() != entry.target.world()) return bottom;
        return unionBottom(bottom, below.box().getMinY(), below.box().getMaxY());
    }

    static double unionBottom(double bottom, double carrierBottom, double carrierTop) {
        if (carrierTop < carrierBottom) return bottom;
        return carrierTop < bottom ? carrierTop : bottom;
    }


    private CullBox cullBox(Live entry, Position position) {
        if (!settings.cull() || entry.spec.content() == HologramSpec.Content.IMAGE) return CullBox.OFF;
        BoundingBox box = entry.target.box();
        double base = position.y() + entry.lift;
        return CullBox.of(box.getWidthX() / 2.0D, box.getMinY() - base, box.getMaxY() - base, settings.cullFactor(),
                settings.cullMargin());
    }

    private Target target(Live entry, Position position, World world, DisplayStyle style) {
        HologramSpec spec = entry.spec;
        Bounds bounds = extent(spec);
        double scale = style.scale();
        double width = scale;
        double bottom = bounds.bottom();
        double top = bounds.top();
        boolean flat = false;
        if (spec.content() == HologramSpec.Content.IMAGE) {
            ImageLayout layout = ImageLayout.of(position.x(), position.y(), position.z(),
                    ImageLayout.facing(position.yaw()), Math.min(spec.image().width(), images.maxBlocks()),
                    Math.min(spec.image().height(), images.maxBlocks()));
            double[] box = layout.box();
            return new Target(world, new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]),
                    style.viewDistance(), null);
        } else if (spec.content() == HologramSpec.Content.TEXT) {
            double zoom = scale * (spec.framed() ? spec.animation().scale() : 1.0D);
            Stream<String> texts = spec.framed()
                    ? spec.animation().frames().stream().map(frame -> TextEffect.bodies(frame.lines()))
                    : entry.texts.stream();
            int limit = style.lineWidth();
            int widest = 0;
            int rows = 0;
            for (String text : texts.toList()) {
                for (int pixels : TextWidth.lines(TextFormat.parse(text), lifeSettings.glyphWidths())) {
                    widest = Math.max(widest, Math.min(limit, pixels));
                }
                int used = TextWidth.rows(TextFormat.parse(text), lifeSettings.glyphWidths(), limit);
                rows = Math.max(rows, used);
            }
            width = widest * lifeSettings.charWidth() / TextWidth.GLYPH * zoom;
            if (!spec.framed()) top = Math.max(top, rows * settings.rowHeight() * zoom);
            flat = true;
        }
        double half = Math.max(lifeSettings.minWidth(), width) / 2.0D;
        if (entry.pages != null) half = Math.max(half, geometry(entry.pages, style).outer());
        Panel panel = flat ? new Panel(position.x(), position.y(), position.z(),
                position.toLocation(world).getYaw(), style.billboard(), half, bottom, top) : null;
        return new Target(world, new BoundingBox(position.x() - half, position.y() + bottom,
                position.z() - half, position.x() + half, position.y() + top, position.z() + half),
                style.viewDistance(), panel);
    }

    private Live apply(DisplayObject object, Live entry, Attach attach, org.bukkit.Location origin, long now) {
        String name = object.name();
        HologramSpec spec = HologramSpec.read(name, object.config(), settings.defaultViewDistance());
        if (settings.mergeLines() && spec.framed() && LineMerge.mergeable(spec.animation(),
                spec.style(), lineHeight(), settings.mergeTolerance(), raw -> visualRows(raw, spec.style()))) {
            spec.animation().setPerLine(false);
            spec.animation().setMerged(true);
        }

        if (entry != null && entry.spec.content() != spec.content()) {
            live.remove(name);
            drop(name, entry);
            entry = null;
        }
        boolean created = entry == null;
        if (created) {
            entry = new Live();
            entry.key = name;
            entry.java = board(name, origin, false);
            Live admitted = entry;
            entry.java.admit(uuid -> budget.allows(uuid, admitted.key) && ApiHooks.sees(uuid, name));
        }
        boolean flat = settings.bedrockEnabled() && spec.bedrockVisible()
                && spec.content() != HologramSpec.Content.IMAGE;
        if (flat && entry.flat == null) {
            entry.flat = board(name + BEDROCK_SUFFIX, origin, true);
            Live carried = entry;
            entry.flat.admit(uuid -> ApiHooks.sees(uuid, carried.key) && ApiHooks.sees(uuid, name));
            entry.flat.style(spec.style());
        } else if (!flat && entry.flat != null) {
            entry.flat.remove();
            entry.flat = null;
        }

        entry.source = object;
        entry.spec = spec;
        Pages pages = spec.content() == HologramSpec.Content.TEXT ? Pages.read(object.config()) : null;
        entry.pages = pages != null && pages.barRow() >= 0 ? pages : null;
        Pages single = pages != null || spec.content() != HologramSpec.Content.TEXT ? null
                : Pages.single(object.config());
        Pages targeted = pages != null ? pages : single;
        entry.rows = targeted != null && targeted.hasTargets() ? targeted : null;
        entry.rowPixels = entry.rows == null ? 0.0D : widest(entry.rows) / 2.0D;
        entry.texts = texts(spec, pages);
        if (entry.pages == null) buttons.remove(name);
        if (entry.rows == null) unprofile(name);
        entry.attach = attach;
        entry.java.pausable(spec.animated());
        attachments = true;
        entry.link = attach != null && Attach.linked(object.config());

        Bounds drawn = drawn(spec);
        entry.lift = anchor(spec, drawn);
        entry.java.base(entry.lift);
        entry.java.pivot((float) ((drawn.bottom() + drawn.top()) / 2.0D));
        if (entry.flat != null) entry.flat.base(spec.bedrockText().isEmpty() ? entry.lift : 0.0D);
        entry.touch = object.yaml().contains(Reaction.KEY) && Reaction.clicks(object.config()) || Seats.present(object);
        touch(entry, name);
        entry.state =spec.animation() == null ? null : new AnimationState(spec.animation(), now);
        entry.dirty = true;
        renderer.forget(name);
        renderer.forget(name + BEDROCK_SUFFIX);
        content(entry.java, spec);
        if (entry.image != null) entry.image.remove();
        entry.image = null;
        boolean picture = spec.content() == HologramSpec.Content.IMAGE;
        if (picture && spec.image().source() != ImageSpec.Source.NONE) {
            Live admitted = entry;
            entry.image = new ImageFrames(name, images.load(name, spec.image()), images, targets,
                    uuid -> budget.allows(uuid, admitted.key), spec.bedrockVisible());
            entry.image.counter(packets);
        }

        if (created) {
            entry.java.style(spec.style());
            live.put(name, entry);
        } else {
            entry.java.refreshRows();
        }
        return entry;
    }

    static List<String> texts(HologramSpec spec, Pages pages) {
        if (pages == null) return List.of(String.join("\n", spec.text()));
        List<String> texts = new ArrayList<>(pages.size());
        for (int i = 0; i < pages.size(); i++) texts.add(String.join("\n", pages.page(i)));
        return List.copyOf(texts);
    }

    private void touch(Live entry, String name) {
        boolean clickable = entry.touch || entry.linked;
        if (!clickable && entry.hit != null) {
            entry.hit.remove(outbox);
            entry.hit = null;
        } else if (clickable && entry.hit == null) {
            entry.hit = new HitBox(targets, name);
        }
    }

    private PageButtons.Geometry geometry(Pages pages, DisplayStyle style) {
        Map<Integer, Integer> glyphs = lifeSettings.glyphWidths();
        PageBar.Style bar = PageBar.style();
        double widest = 0.0D;
        double flat = 0.0D;
        for (int i = 0; i < pages.size(); i++) {
            widest = Math.max(widest, pixels(pages.bar(i), glyphs));
            List<String> rows = pages.page(i, true);
            int row = rows.size() - 1 - Math.max(0, pages.below(i));
            if (row >= 0 && row < rows.size()) flat = Math.max(flat, pixels(rows.get(row), glyphs));
        }
        double arrow = Math.max(pixels(bar.next(), glyphs), pixels(bar.previous(), glyphs));
        return PageButtons.Geometry.of(widest, flat, arrow, style.scale(), pages.buttons(),
                lifeSettings.charWidth() / TextWidth.GLYPH, lineHeight());
    }

    private double widest(Pages pages) {
        Map<Integer, Integer> glyphs = lifeSettings.glyphWidths();
        double widest = 0.0D;
        for (int i = 0; i < pages.size(); i++) {
            for (String line : pages.page(i, false)) widest = Math.max(widest, pixels(Placeholders.measured(line), glyphs));
        }
        return widest;
    }

    private static double pixels(String raw, Map<Integer, Integer> glyphs) {
        int widest = 0;
        for (int pixels : TextWidth.lines(TextFormat.parse(raw), glyphs)) widest = Math.max(widest, pixels);
        return widest;
    }

    private PacketBoard board(String name, org.bukkit.Location origin, boolean flat) {
        PacketBoard board = new PacketBoard(plugin, name, origin, flat, settings.bedrockSpacing());
        board.moveTicks(settings.moveTicks());
        board.placeholderDistance(settings.placeholderDistance());
        board.metrics(lifeSettings.glyphWidths(), lineHeight());
        board.counter(packets);
        board.bedrockPop(BedrockPop.read(settings.file()));
        board.glowAlpha(lifeSettings.glowTextAlpha());
        board.glowTint(lifeSettings.glowTextTint());
        board.lod(settings.textLod());
        return board;
    }

    private void content(PacketBoard board, HologramSpec spec) {
        switch (spec.content()) {
            case TEXT -> board.content(display -> {
            });
            case ITEM -> {
                com.github.retrooper.packetevents.protocol.item.ItemStack item =
                        SpigotConversionUtil.fromBukkitItemStack(item(spec.item()));
                byte transform = itemTransform(spec.itemTransform());
                board.content(display -> display.item(item, transform));
            }
            case BLOCK -> {
                int state = blockState(spec.block());
                board.content(display -> display.block(state));
            }
            case IMAGE -> board.content(display -> {
            });
        }
    }

    public static ItemStack item(String raw) {
        try {
            return Bukkit.getItemFactory().createItemStack(raw);
        } catch (IllegalArgumentException exception) {
            return ItemStack.empty();
        }
    }

    static int blockState(String raw) {
        try {
            return SpigotConversionUtil.fromBukkitBlockData(Bukkit.createBlockData(raw)).getGlobalId();
        } catch (IllegalArgumentException exception) {
            return 0;
        }
    }

    static byte itemTransform(String name) {
        return (byte) Math.max(0, ITEM_TRANSFORMS.indexOf(name.toUpperCase(Locale.ROOT)));
    }

    public static org.bukkit.entity.EntityType entity(String raw) {
        if (raw == null) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith(NAMESPACE)) key = key.substring(NAMESPACE.length());
        for (org.bukkit.entity.EntityType type : org.bukkit.entity.EntityType.values()) {
            if (type == org.bukkit.entity.EntityType.UNKNOWN || !type.getKey().getKey().equals(key)) continue;
            return type == org.bukkit.entity.EntityType.PLAYER || type.isSpawnable() ? type : null;
        }
        return null;
    }

    private void drop(String name, Live entry) {
        attachments = true;
        buttons.remove(name);
        unprofile(name);
        entry.java.remove();
        if (entry.flat != null) entry.flat.remove();
        if (entry.hit != null) entry.hit.remove(outbox);
        entry.hit = null;
        if (entry.image != null) entry.image.remove();
        entry.image = null;
        renderer.forget(name);
        renderer.forget(name + BEDROCK_SUFFIX);
    }

    private void unprofile(String name) {
        if (!profiles.remove(name)) return;
        packets.add(outbox.flush());
        wire.flush();
    }

    public synchronized Stats stats() {
        int viewers = 0;
        int entities = 0;
        for (Live entry : live.values()) {
            viewers += entry.java.viewerCount();
            entities += entry.java.viewerCount() * entry.java.rowCount() * (entry.java.style().twinned() ? 2 : 1);
            if (entry.flat == null) continue;
            viewers += entry.flat.viewerCount();
            entities += entry.flat.viewerCount() * entry.flat.rowCount();
        }
        return new Stats(store.all().size(), live.size(), viewers, entities, lastTickNanos / 1000L);
    }

    public synchronized boolean skip(String name) {
        Live entry = live.get(name);
        if (entry == null || entry.state == null) return models.play(name);
        entry.state.skipToTransition(System.currentTimeMillis());
        return true;
    }

    public synchronized boolean replayEffect(String name) {
        Live entry = live.get(name);
        if (entry == null) return false;
        long now = System.currentTimeMillis();
        renderer.replay(name, now);
        renderer.replay(name + BEDROCK_SUFFIX, now);
        entry.dirty = true;
        return true;
    }

    public synchronized NpcStats npcStats() {
        NpcEngine.Stats stats = npcs.stats();
        return new NpcStats(stats.npcs(), stats.viewers(), stats.rigs(), stats.rigViewers(), stats.rigParts(),
                stats.rigPackets(), stats.rigMicros());
    }

    public void shutdown() {
        stopped = true;
        Thread cleanup = new Thread(() -> {
            synchronized (this) {
                cleanup();
            }
        }, "AsyncDisplay-Shutdown");
        cleanup.setDaemon(true);
        cleanup.start();
        try {
            cleanup.join(settings.shutdownWaitMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void cleanup() {
        if (cleaned) return;
        cleaned = true;
        effects.shutdown();
        marks.clear();
        collisions.shutdown();
        profiles.shutdown();
        live.forEach(this::drop);
        live.clear();
        outbox.flush();
        npcs.shutdown();
        models.shutdown();
        images.shutdown();
        menus.shutdown();
        buttons.shutdown();
        outbox.flush();
        wire.flush();
    }
}
