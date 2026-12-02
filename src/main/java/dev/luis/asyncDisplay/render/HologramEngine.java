package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.interact.InteractionManager;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class HologramEngine {

    public record Preview(Position position, byte billboard, float scale) {
    }

    public record Bounds(double bottom, double top) {
    }

    public record Stats(int objects, int rendered, int viewers, int entities, long tickMicros) {
    }

    public record ModelStats(int models, int viewers, int parts, int packets, long tickMicros) {
    }

    private static final String BEDROCK_SUFFIX = "~b";
    private static final List<String> ITEM_TRANSFORMS = List.of("NONE", "THIRDPERSON_LEFTHAND",
            "THIRDPERSON_RIGHTHAND", "FIRSTPERSON_LEFTHAND", "FIRSTPERSON_RIGHTHAND", "HEAD", "GUI", "GROUND", "FIXED");

    private static final class Live {
        private DisplayObject source;
        private volatile HologramSpec spec;
        private PacketBoard java;
        private PacketBoard flat;
        private AnimationState state;
        private boolean dirty;
        private long refreshed;
    }

    private final Plugin plugin;
    private final Settings settings;
    private final ObjectStore store;
    private final InteractionManager interactions;
    private final BoardRenderer renderer;
    private final ModelEngine models;

    private final Map<String, Live> live = new ConcurrentHashMap<>();
    private final Map<UUID, Viewer> online = new ConcurrentHashMap<>();
    private final Map<String, Preview> previews = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<UUID> resets = new ConcurrentLinkedQueue<>();

    private long ticks;
    private volatile long lastTickNanos;
    private boolean stopped;

    public HologramEngine(Plugin plugin, Settings settings, ObjectStore store, InteractionManager interactions,
                          ModelLibrary library) {
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        this.interactions = interactions;
        this.renderer = new BoardRenderer(settings::placeholderRefreshMillis);
        this.models = new ModelEngine(plugin, settings, store, library);
    }

    public void viewer(Viewer viewer) {
        online.put(viewer.player().getUniqueId(), viewer);
    }

    public void quit(UUID uuid) {
        online.remove(uuid);
        interactions.forget(uuid);
    }

    public void respawn(UUID uuid) {
        resets.add(uuid);
    }

    public void preview(String name, Preview preview) {
        if (preview == null) previews.remove(name);
        else previews.put(name, preview);
    }

    public HologramSpec spec(String name) {
        Live entry = live.get(name);
        return entry == null ? null : entry.spec;
    }

    public DisplayStyle style(String name) {
        HologramSpec spec = spec(name);
        return spec == null ? models.style(name) : spec.style();
    }

    public BoundingBox box(String name) {
        return models.box(name);
    }

    public boolean click(Player player, boolean leftClick) {
        return models.click(player, leftClick);
    }

    public synchronized ModelStats modelStats() {
        ModelEngine.Stats stats = models.stats();
        return new ModelStats(stats.models(), stats.viewers(), stats.parts(), stats.packets(), stats.micros());
    }

    public Bounds bounds(String name) {
        BoundingBox box = models.box(name);
        DisplayObject object = store.get(name);
        if (box != null && object != null) {
            return new Bounds(box.getMinY() - object.position().y(), box.getMaxY() - object.position().y());
        }
        HologramSpec spec = spec(name);
        if (spec == null) return null;
        double row = settings.rowHeight();
        double scale = spec.style().scale();
        if (spec.animated()) {
            scale *= spec.animation().scale();
            int rows = spec.paged() ? spec.animation().interactive().rowCount()
                    : spec.animation().frames().stream().mapToInt(frame -> frame.lines().size()).max().orElse(1);
            double spacing = spec.animation().rowSpacing();
            return new Bounds(-Math.max(0, rows - 1) * spacing * scale, row * scale);
        }
        return switch (spec.content()) {
            case TEXT -> new Bounds(0.0D, Math.max(1, spec.text().size()) * row * scale);
            case ITEM -> new Bounds(-0.5D * scale, 0.5D * scale);
            case BLOCK -> new Bounds(0.0D, scale);
        };
    }

    public synchronized void tick() {
        if (stopped) return;
        long started = System.nanoTime();
        long now = System.currentTimeMillis();
        ticks += settings.tickPeriod();
        Map<UUID, Viewer> snapshot = new HashMap<>(online);

        List<UUID> reborn = new ArrayList<>();
        UUID reset;
        while ((reset = resets.poll()) != null) {
            reborn.add(reset);
            for (Live entry : live.values()) {
                entry.java.forgetViewer(reset);
                if (entry.flat != null) entry.flat.forgetViewer(reset);
            }
            interactions.forget(reset);
        }

        for (Iterator<Map.Entry<String, Live>> iterator = live.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Live> entry = iterator.next();
            DisplayObject kept = store.get(entry.getKey());
            if (kept != null && kept.type() == ObjectType.HOLOGRAM) continue;
            drop(entry.getKey(), entry.getValue());
            iterator.remove();
        }

        boolean rangeTick = ticks % settings.viewerCheckTicks() < settings.tickPeriod();
        for (DisplayObject object : store.all()) {
            if (object.type() != ObjectType.HOLOGRAM) continue;
            try {
                tickOne(object, now, snapshot, rangeTick);
            } catch (RuntimeException exception) {
                Live broken = live.remove(object.name());
                if (broken != null) drop(object.name(), broken);
            }
        }
        lastTickNanos = System.nanoTime() - started;
        models.tick(snapshot, previews, reborn, now, rangeTick);
    }

    private void tickOne(DisplayObject object, long now, Map<UUID, Viewer> snapshot, boolean rangeTick) {
        String name = object.name();
        Live entry = live.get(name);
        Preview preview = previews.get(name);
        Position position = preview == null ? object.position() : preview.position();
        World world = Bukkit.getWorld(position.world());
        if (world == null) {
            if (entry != null) {
                live.remove(name);
                drop(name, entry);
            }
            return;
        }

        if (entry == null || entry.source != object) entry = apply(object, entry, position.toLocation(world), now);
        HologramSpec spec = entry.spec;

        DisplayStyle style = preview == null ? spec.style() : spec.style().with(preview.billboard(), preview.scale());
        boolean restyle = !style.equals(entry.java.style());
        restyle(entry.java, style, position, world, restyle);
        if (entry.flat != null) restyle(entry.flat, style, position, world, restyle);
        if (restyle) {
            renderer.forget(name);
            renderer.forget(name + BEDROCK_SUFFIX);
            interactions.forgetBoard(name);
            entry.dirty = true;
        }

        boolean check = rangeTick || entry.dirty;
        if (spec.paged()) {
            renderPaged(entry.java, spec, snapshot, check, now);
            if (entry.flat != null) renderPaged(entry.flat, spec, snapshot, check, now);
        } else if (spec.framed()) {
            entry.state.advance(now);
            renderFramed(entry.java, spec, entry.state, snapshot, check, now);
            if (entry.flat != null) renderFramed(entry.flat, spec, entry.state, snapshot, check, now);
        } else {
            boolean refresh = now - entry.refreshed >= settings.placeholderRefreshMillis();
            if (entry.dirty || refresh) {
                renderStatic(entry.java, spec, style, entry.dirty);
                if (entry.flat != null) renderStatic(entry.flat, spec, style, entry.dirty);
                entry.refreshed = now;
            }
            entry.java.sync(snapshot, check);
            if (entry.flat != null) entry.flat.sync(snapshot, check);
        }
        entry.dirty = false;
    }

    private void restyle(PacketBoard board, DisplayStyle style, Position position, World world, boolean restyle) {
        if (restyle) board.style(style);
        board.origin(position.toLocation(world));
        if (restyle) board.refreshRows();
    }

    private void renderPaged(PacketBoard board, HologramSpec spec, Map<UUID, Viewer> snapshot, boolean check, long now) {
        int rows = spec.animation().interactive().rowCount();
        board.flatTop(0.0D);
        board.ensureRows(rows);
        board.trimTo(rows);
        board.sync(snapshot, check);
        interactions.render(board, spec.animation(), now);
    }

    private void renderFramed(PacketBoard board, HologramSpec spec, AnimationState state,
                              Map<UUID, Viewer> snapshot, boolean check, long now) {
        board.flatTop(0.0D);
        renderer.render(board, spec.animation(), state, now);
        board.sync(snapshot, check);
    }

    private void renderStatic(PacketBoard board, HologramSpec spec, DisplayStyle style, boolean dirty) {
        float scale = style.scale();
        if (board.flat()) {
            List<String> lines = spec.content() == HologramSpec.Content.TEXT ? spec.text() : spec.bedrockText();
            board.flatTop(Math.max(0, lines.size() - 1) * settings.bedrockSpacing() * scale);
            board.ensureRows(lines.size());
            board.trimTo(lines.size());
            for (int i = 0; i < lines.size(); i++) push(board, i, lines.get(i), dirty);
            return;
        }

        board.ensureRows(1);
        board.trimTo(1);
        if (dirty) {
            float shift = spec.content() == HologramSpec.Content.BLOCK ? -0.5F * scale : 0.0F;
            board.setTransformAndOpacity(0, new Vector3f(shift, 0.0F, shift), new Vector3f(scale, scale, scale),
                    0, 0, style.textOpacity() & 0xFF);
        }
        if (spec.content() == HologramSpec.Content.TEXT) push(board, 0, String.join("\n", spec.text()), dirty);
    }

    private void push(PacketBoard board, int index, String line, boolean dirty) {
        if (Placeholders.has(line)) board.setPlaceholderText(index, line);
        else if (dirty) board.setText(index, TextFormat.parse(line));
    }

    private Live apply(DisplayObject object, Live entry, org.bukkit.Location origin, long now) {
        String name = object.name();
        HologramSpec spec = HologramSpec.read(name, object.config(), settings.defaultViewDistance());

        if (entry != null && entry.spec.content() != spec.content()) {
            live.remove(name);
            drop(name, entry);
            entry = null;
        }
        boolean created = entry == null;
        if (created) {
            entry = new Live();
            entry.java = board(name, origin, false);
            if (settings.bedrockEnabled()) entry.flat = board(name + BEDROCK_SUFFIX, origin, true);
        }

        entry.source = object;
        entry.spec = spec;
        entry.state = spec.animation() == null ? null : new AnimationState(spec.animation(), now);
        entry.dirty = true;
        renderer.forget(name);
        renderer.forget(name + BEDROCK_SUFFIX);
        interactions.forgetBoard(name);
        content(entry.java, spec);

        if (created) {
            entry.java.style(spec.style());
            if (entry.flat != null) entry.flat.style(spec.style());
            live.put(name, entry);
        } else {
            entry.java.refreshRows();
        }
        return entry;
    }

    private PacketBoard board(String name, org.bukkit.Location origin, boolean flat) {
        PacketBoard board = new PacketBoard(plugin, name, origin, flat, settings.bedrockSpacing());
        board.moveTicks(settings.moveTicks());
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

    private void drop(String name, Live entry) {
        entry.java.remove();
        if (entry.flat != null) entry.flat.remove();
        renderer.forget(name);
        renderer.forget(name + BEDROCK_SUFFIX);
        interactions.forgetBoard(name);
    }

    public synchronized Stats stats() {
        int viewers = 0;
        int entities = 0;
        for (Live entry : live.values()) {
            viewers += entry.java.viewerCount();
            entities += entry.java.viewerCount() * entry.java.rowCount();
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

    public synchronized void shutdown() {
        stopped = true;
        live.forEach(this::drop);
        live.clear();
        interactions.clear();
        models.shutdown();
    }
}
