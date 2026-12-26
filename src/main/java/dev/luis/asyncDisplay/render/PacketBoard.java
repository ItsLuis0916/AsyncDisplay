package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.life.GlowColors;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.Fade;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.animation.SoundSettings;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.life.TextWidth;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class PacketBoard {

    private record Base(Vector3f translation, Vector3f scale) {
    }

    private static final int STREAM_TICKS = 2;
    private static final double DEFAULT_LINE = 0.25D;
    private static final double LINE_PIXELS = 10.0D;
    private static final long TICK_NANOS = 50_000_000L;

    private final Plugin plugin;
    private final String name;
    private final boolean flat;
    private final double flatSpacing;
    private final List<PacketDisplay> rows = new ArrayList<>();
    private final Set<UUID> viewers = new HashSet<>();
    private final Set<UUID> covered = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Set<Integer>> blanked = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Integer, Component>> written = new ConcurrentHashMap<>();
    private final Map<Integer, String> perViewerText = new ConcurrentHashMap<>();
    private final Map<UUID, Double> lifts = new ConcurrentHashMap<>();
    private final Map<UUID, Float> factors = new ConcurrentHashMap<>();
    private final Set<UUID> carried = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Float> goals = new ConcurrentHashMap<>();
    private final Map<UUID, Float> drawn = new ConcurrentHashMap<>();
    private final Set<UUID> retimed = new HashSet<>();
    private final Map<UUID, Map<Integer, String>> sentText = new ConcurrentHashMap<>();
    private final Map<UUID, BitSet> stale = new ConcurrentHashMap<>();

    private final Map<UUID, Overlay> overlays = new ConcurrentHashMap<>();
    private final Map<UUID, Long> settling = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Integer, Base>> own = new ConcurrentHashMap<>();
    private final Set<UUID> distant = ConcurrentHashMap.newKeySet();
    private final Map<Integer, Component> farText = new ConcurrentHashMap<>();
    private final Set<UUID> away = new HashSet<>();
    private final Map<UUID, BitSet> held = new ConcurrentHashMap<>();
    private Predicate<UUID> admit = uuid -> true;
    private TextLod lod = TextLod.OFF;
    private boolean pausable;
    private PacketCounter counter;
    private BedrockPop pop = BedrockPop.OFF;
    private int glowAlpha;
    private boolean glowTint;

    private List<Viewer> resolved = new ArrayList<>();
    private Consumer<PacketDisplay> content = display -> {
    };
    private double flatTop;
    private double base;
    private float pivot;
    private Map<Integer, Integer> glyphs = Map.of();
    private double lineHeight;
    private int moveTicks;
    private double placeholderDistance;
    private Location origin;
    private DisplayStyle style = DisplayStyle.DEFAULT;
    private CullBox cull = CullBox.OFF;

    public PacketBoard(Plugin plugin, String name, Location origin, boolean flat, double flatSpacing) {
        this.plugin = plugin;
        this.name = name;
        this.origin = origin.clone();
        this.flat = flat;
        this.flatSpacing = flatSpacing;
    }

    public String name() {
        return name;
    }

    public boolean flat() {
        return flat;
    }

    public Location origin() {
        return origin;
    }

    public DisplayStyle style() {
        return style;
    }

    public int rowCount() {
        return rows.size();
    }

    public int viewerCount() {
        return viewers.size();
    }

    public List<Viewer> viewers() {
        return resolved;
    }

    public void metrics(Map<Integer, Integer> glyphWidths, double height) {
        this.glyphs = glyphWidths;
        this.lineHeight = height;
    }

    public double lineHeight() {
        return lineHeight;
    }

    public double textWidth(String raw) {
        int widest = 0;
        for (int pixels : TextWidth.lines(TextFormat.parse(raw), glyphs)) widest = Math.max(widest, pixels);
        double height = lineHeight > 0.0D ? lineHeight : DEFAULT_LINE;
        return Math.min(widest, style.lineWidth()) * height / LINE_PIXELS;
    }

    public boolean within(double distance) {
        double limit = distance * distance;
        for (Viewer viewer : resolved) {
            if (viewer.eye().getWorld() == origin.getWorld() && viewer.eye().distanceSquared(origin) <= limit) {
                return true;
            }
        }
        return false;
    }

    public void setRotation(int index, Quaternion4f rotation) {
        if (flat) return;
        row(index).rotation(rotation, null);
    }

    public int visualRows(String raw) {
        return TextWidth.rows(TextFormat.parse(Placeholders.measured(TextEffect.bodies(raw))), glyphs,
                style.lineWidth());
    }

    public void placeholderDistance(double distance) {
        this.placeholderDistance = distance;
    }

    boolean near(Viewer viewer) {
        if (placeholderDistance <= 0.0D) return true;
        double limit = placeholderDistance * Math.max(1.0D, style.scale());
        return viewer.eye().getWorld() == origin.getWorld() && viewer.eye().distanceSquared(origin) <= limit * limit;
    }

    public void moveTicks(int ticks) {
        this.moveTicks = ticks;
    }

    public void admit(Predicate<UUID> admit) {
        this.admit = admit == null ? uuid -> true : admit;
    }

    public void lod(TextLod lod) {
        this.lod = flat || lod == null ? TextLod.OFF : lod;
    }

    public void pausable(boolean on) {
        pausable = on;
        if (on) return;
        away.clear();
        held.clear();
    }

    public boolean far(UUID viewer) {
        return distant.contains(viewer);
    }

    private boolean paused(Viewer viewer) {
        if (!pausable || !ViewCone.enabled()) return false;
        UUID uuid = viewer.player().getUniqueId();
        boolean was = away.contains(uuid);
        double height = lineHeight > 0.0D ? lineHeight : DEFAULT_LINE;
        double radius = Math.max(1.0D, rows.size() * height * style.scale());
        boolean sees = ViewCone.sees(viewer.eye(), origin.getWorld(), origin.getX(), origin.getY(), origin.getZ(),
                radius, !was);
        if (sees == was) {
            if (sees) away.remove(uuid);
            else away.add(uuid);
        }
        return !sees;
    }

    public void cover(Player viewer, boolean on, BiConsumer<Player, PacketWrapper<?>> sink) {
        UUID uuid = viewer.getUniqueId();
        if (on ? !covered.add(uuid) : !covered.remove(uuid)) return;
        if (!viewers.contains(uuid)) return;
        if (on) {
            if (!rows.isEmpty()) {
                sink.accept(viewer, new WrapperPlayServerDestroyEntities(
                        rows.stream().mapToInt(PacketDisplay::entityId).toArray()));
            }
            return;
        }
        Overlay overlay = overlays.getOrDefault(uuid, Overlay.NONE);
        for (int i = 0; i < rows.size(); i++) {
            PacketDisplay row = rows.get(i);
            sink.accept(viewer, row.spawnPacket());
            sink.accept(viewer, row.metadataPacket());
            if (!flat && transformed(uuid)) sink.accept(viewer, placedPacket(uuid, i, overlay, 0, 0, null));
            if (lifts.containsKey(uuid)) sink.accept(viewer, row.teleportPacket(lift(uuid)));
            if (drawn.containsKey(uuid)) sink.accept(viewer, swollen(i, drawn.get(uuid)));
            if (!flat && overlay.glow() != null) sink.accept(viewer, row.glowPacket(overlay.glow(), glowAlpha));
            sink.accept(viewer, row.textPacket(last(uuid, row)));
        }
        sentText.remove(uuid);
        perViewerText.forEach((index, raw) -> {
            if (index < rows.size()) resolveCurrent(viewer, index, rows.get(index), raw);
        });
    }

    public boolean covered(UUID viewer) {
        return covered.contains(viewer);
    }

    public void blank(Player viewer, Set<Integer> lines, BiConsumer<Player, PacketWrapper<?>> sink) {
        UUID uuid = viewer.getUniqueId();
        Set<Integer> next = lines.isEmpty() ? null : Set.copyOf(lines);
        Set<Integer> old = next == null ? blanked.remove(uuid) : blanked.put(uuid, next);
        if (Objects.equals(old, next) || !viewers.contains(uuid) || covered.contains(uuid)) return;
        for (PacketDisplay row : rows) {
            Component whole = last(uuid, row);
            sink.accept(viewer, row.textPacket(next == null ? whole : RowTint.blank(whole, next)));
        }
    }

    Component shown(UUID viewer) {
        return rows.isEmpty() ? Component.empty() : last(viewer, rows.get(0));
    }

    private Component last(UUID viewer, PacketDisplay row) {
        Component known = written.getOrDefault(viewer, Map.of()).get(row.entityId());
        return known == null ? row.text() : known;
    }

    private void spawnRow(Player viewer, int index) {
        if (covered.contains(viewer.getUniqueId())) return;
        PacketDisplay row = rows.get(index);
        if (distant.contains(viewer.getUniqueId())) row.spawn(viewer, farText.get(index), lod.shadow());
        else row.spawn(viewer);
    }

    private void metaRow(Player viewer, int index) {
        PacketDisplay row = rows.get(index);
        if (distant.contains(viewer.getUniqueId())) row.sendMetadata(viewer, farText.get(index), lod.shadow());
        else row.sendMetadata(viewer);
    }

    private void relod(Viewer viewer) {
        UUID uuid = viewer.player().getUniqueId();
        boolean was = distant.contains(uuid);
        boolean far = viewer.eye().getWorld() == origin.getWorld()
                && lod.far(viewer.eye().distanceSquared(origin), style.scale(), was);
        if (far == was) return;
        if (far) distant.add(uuid);
        else distant.remove(uuid);
        Player player = viewer.player();
        for (int i = 0; i < rows.size(); i++) {
            PacketDisplay row = rows.get(i);
            if (lod.shadow()) {
                PacketWrapper<?> flags = row.flagsPacket(far);
                if (flags != null) row.send(player, flags);
            }
            if (farText.containsKey(i)) {
                sendRow(player, i, row);
                continue;
            }
            String raw = perViewerText.get(i);
            if (raw != null && near(viewer)) sendCurrent(player, i, row, raw);
        }
    }

    private Component farOf(String raw) {
        if (!lod.on()) return null;
        String shortened = lod.shorten(raw, this::visualRows);
        return shortened.equals(raw) ? null : TextFormat.parse(shortened);
    }

    public void counter(PacketCounter counter) {
        this.counter = counter;
    }

    public void bedrockPop(BedrockPop pop) {
        this.pop = pop;
    }

    private boolean popping(Overlay overlay) {
        return flat && pop.styles() && overlay != null && overlay.scale() != 1.0F;
    }

    private boolean popped(UUID viewer) {
        return popping(overlays.get(viewer)) || flat && pop.styles() && carried.contains(viewer);
    }

    private boolean restyled(UUID viewer) {
        return tint(viewer) != null || popped(viewer) || blanked.containsKey(viewer);
    }

    public void glowAlpha(int alpha) {
        this.glowAlpha = alpha;
    }

    public void glowTint(boolean tint) {
        this.glowTint = tint;
    }

    private String tint(UUID viewer) {
        if (!glowTint || flat) return null;
        Overlay overlay = overlays.get(viewer);
        return overlay == null ? null : overlay.glow();
    }

    private void write(Player viewer, PacketDisplay row, Component text) {
        String glow = tint(viewer.getUniqueId());
        TextColor color = GlowColors.exact(glow);
        Component shown = color == null ? text : tinted(text, color);
        written.computeIfAbsent(viewer.getUniqueId(), ignored -> new ConcurrentHashMap<>()).put(row.entityId(), shown);
        Set<Integer> emptied = blanked.get(viewer.getUniqueId());
        if (emptied != null) shown = RowTint.blank(shown, emptied);
        row.sendTextTo(viewer, popped(viewer.getUniqueId()) ? pop.apply(shown) : shown);
    }

    static Component tinted(Component text, TextColor color) {
        return text.color(color).children(text.children().stream().map(child -> tinted(child, color)).toList());
    }

    public boolean sees(UUID viewer) {
        return viewers.contains(viewer);
    }

    public void show(Player viewer, Overlay next) {
        show(viewer, next, (player, packet) -> {
            if (!rows.isEmpty()) rows.get(0).send(player, packet);
        });
    }

    void show(Player viewer, Overlay next, BiConsumer<Player, PacketWrapper<?>> sink) {
        UUID uuid = viewer.getUniqueId();
        Overlay old = overlays.getOrDefault(uuid, Overlay.NONE);
        if (old.equals(next)) return;
        if (next.plain()) overlays.remove(uuid);
        else overlays.put(uuid, next);
        if (!viewers.contains(uuid)) return;
        if (!flat && old.moves(next)) {
            if (next.ticks() > 0) settling.put(uuid, System.nanoTime() + next.ticks() * TICK_NANOS);
            else settling.remove(uuid);
            for (int i = 0; i < rows.size(); i++) {
                sink.accept(viewer, placedPacket(uuid, i, next, 0, next.ticks(), null));
            }
        }
        if (!flat && !Objects.equals(old.glow(), next.glow())) {
            for (PacketDisplay row : rows) sink.accept(viewer, row.glowPacket(next.glow(), glowAlpha));
        }
        if (!Objects.equals(old.text(), next.text())
                || glowTint && !flat && !Objects.equals(old.glow(), next.glow())
                || popping(old) != popping(next)) text(viewer, next);
        if (flat && pop.scales() && old.scale() != next.scale()) swell(viewer, next.ticks(), sink);
    }

    private void swell(Player viewer, int ticks, BiConsumer<Player, PacketWrapper<?>> sink) {
        UUID uuid = viewer.getUniqueId();
        float goal = overlays.getOrDefault(uuid, Overlay.NONE).scale() * factor(uuid);
        if (rows.isEmpty() || goals.getOrDefault(uuid, 1.0F) == goal) return;
        goals.put(uuid, goal);
        float[] sizes = steps(drawn.getOrDefault(uuid, 1.0F), goal, ticks);
        draw(viewer, sizes[0], sink);
        for (int step = 1; step < sizes.length; step++) {
            float size = sizes[step];
            viewer.getScheduler().runDelayed(plugin, Perf.main(task -> {
                if (!Float.valueOf(goal).equals(goals.get(uuid))) return;
                draw(viewer, size, (player, packet) -> {
                    if (!rows.isEmpty()) rows.get(0).send(player, packet);
                });
            }), null, step);
        }
    }

    static float[] steps(float from, float goal, int ticks) {
        float[] sizes = new float[Math.max(1, ticks)];
        for (int i = 0; i < sizes.length; i++) sizes[i] = from + (goal - from) * (i + 1) / sizes.length;
        sizes[sizes.length - 1] = goal;
        return sizes;
    }

    private void draw(Player viewer, float size, BiConsumer<Player, PacketWrapper<?>> sink) {
        if (size == 1.0F) drawn.remove(viewer.getUniqueId());
        else drawn.put(viewer.getUniqueId(), size);
        for (int i = 0; i < rows.size(); i++) sink.accept(viewer, swollen(i, size));
    }

    private PacketWrapper<?> swollen(int index, float size) {
        PacketDisplay row = rows.get(index);
        Vector3f shift = row.translation();
        Vector3f scale = row.scale();
        float rise = (float) ((flatTop - index * flatSpacing * style.scale()) * (size - 1.0F));
        return row.placedPacket(new Vector3f(shift.getX(), shift.getY() + rise, shift.getZ()),
                new Vector3f(scale.getX() * size, scale.getY() * size, scale.getZ() * size),
                combine(new float[]{0.0F, 0.0F, 0.0F, 1.0F}, row.leftRotation()), 0, 0, null);
    }

    private void placed(Player viewer, int index, Overlay overlay, int delay, int duration, Integer alpha) {
        rows.get(index).send(viewer, placedPacket(viewer.getUniqueId(), index, overlay, delay, duration, alpha));
    }

    private PacketWrapper<?> placedPacket(UUID uuid, int index, Overlay overlay, int delay, int duration,
                                          Integer alpha) {
        PacketDisplay display = rows.get(index);
        Map<Integer, Base> bases = own.get(uuid);
        Base base = bases == null ? null : bases.get(index);
        Vector3f translation = base == null ? display.translation() : base.translation();
        Vector3f scale = base == null ? display.scale() : base.scale();
        Quaternion4f own = display.leftRotation();
        if (overlay.turn() != null) {
            Fold.Pose pose = overlay.turn().pose(index, translation, scale, height(overlay.text(), scale.getY()),
                    width(overlay.text(), scale.getX()));
            translation = pose.translation();
            scale = pose.scale();
            if (pose.rotation() != null) own = combine(quaternion(pose.rotation()), own);
        }
        float[] at = overlay.place(translation.getX(), translation.getY(), translation.getZ(), pivot);
        float[] turn = overlay.rotation();
        float factor = factor(uuid);
        float size = overlay.scale() * factor;
        return display.placedPacket(new Vector3f(at[0] * factor, at[1] * factor, at[2] * factor),
                new Vector3f(scale.getX() * size, scale.getY() * size, scale.getZ() * size),
                combine(turn, own), delay, duration, alpha);
    }

    private static float[] quaternion(Quaternion4f rotation) {
        return new float[]{rotation.getX(), rotation.getY(), rotation.getZ(), rotation.getW()};
    }

    private double height(List<String> text, float scale) {
        if (text == null || text.isEmpty()) return 0.0D;
        double line = lineHeight > 0.0D ? lineHeight : DEFAULT_LINE;
        return visualRows(String.join("\n", text)) * line * scale;
    }

    private double width(List<String> text, float scale) {
        if (text == null) return 0.0D;
        double widest = 0.0D;
        for (String line : text) widest = Math.max(widest, textWidth(line));
        return widest * scale;
    }

    static Quaternion4f combine(float[] turn, Quaternion4f own) {
        if (own == null) return new Quaternion4f(turn[0], turn[1], turn[2], turn[3]);
        float ax = turn[0];
        float ay = turn[1];
        float az = turn[2];
        float aw = turn[3];
        return new Quaternion4f(
                aw * own.getX() + ax * own.getW() + ay * own.getZ() - az * own.getY(),
                aw * own.getY() - ax * own.getZ() + ay * own.getW() + az * own.getX(),
                aw * own.getZ() + ax * own.getY() - ay * own.getX() + az * own.getW(),
                aw * own.getW() - ax * own.getX() - ay * own.getY() - az * own.getZ());
    }

    private boolean transformed(UUID uuid) {
        Overlay overlay = overlays.get(uuid);
        return factors.containsKey(uuid) || overlay != null && overlay.transforms();
    }

    private void transformAll(Player viewer) {
        if (flat) {
            if (pop.scales()) swell(viewer, 0, (player, packet) -> {
                if (!rows.isEmpty()) rows.get(0).send(player, packet);
            });
            return;
        }
        if (!transformed(viewer.getUniqueId())) return;
        Overlay overlay = overlays.getOrDefault(viewer.getUniqueId(), Overlay.NONE);
        for (int i = 0; i < rows.size(); i++) placed(viewer, i, overlay, 0, 0, null);
    }

    private void text(Player viewer, Overlay overlay) {
        Map<Integer, String> sent = sentText.get(viewer.getUniqueId());
        for (int i = 0; i < rows.size(); i++) {
            PacketDisplay row = rows.get(i);
            if (overlay.text() == null) {
                String raw = sent == null ? null : sent.get(i);
                write(viewer, row, raw == null ? row.text() : TextFormat.parse(raw));
                continue;
            }
            String line = overlay.line(i, rows.size());
            if (!Placeholders.has(line)) {
                write(viewer, row, TextFormat.parse(line));
                continue;
            }
            viewer.getScheduler().run(plugin, Perf.main(task -> {
                Overlay current = overlays.get(viewer.getUniqueId());
                if (current != null && current.text() == overlay.text()) {
                    write(viewer, row, TextFormat.parse(Placeholders.apply(viewer, line)));
                }
            }), null);
        }
    }

    private void reapply(Player viewer) {
        transformAll(viewer);
        Overlay overlay = overlays.get(viewer.getUniqueId());
        if (overlay == null) {
            if (blanked.containsKey(viewer.getUniqueId())) text(viewer, Overlay.NONE);
            return;
        }
        if (!flat && overlay.glow() != null) {
            for (PacketDisplay row : rows) row.send(viewer, row.glowPacket(overlay.glow(), glowAlpha));
        }
        if (overlay.text() != null || restyled(viewer.getUniqueId())) text(viewer, overlay);
    }

    private boolean replaced(Player viewer) {
        Overlay overlay = overlays.get(viewer.getUniqueId());
        return overlay != null && overlay.text() != null;
    }

    private void drop(UUID uuid) {
        written.remove(uuid);
        blanked.remove(uuid);
        overlays.remove(uuid);
        own.remove(uuid);
        settling.remove(uuid);
        goals.remove(uuid);
        drawn.remove(uuid);
    }

    int settlingTicks(UUID uuid) {
        Long end = settling.get(uuid);
        if (end == null) return 0;
        long left = end - System.nanoTime();
        if (left > 0L) return (int) ((left + TICK_NANOS - 1L) / TICK_NANOS);
        settling.remove(uuid, end);
        return 0;
    }

    private void resettle(Player viewer, int index) {
        if (flat || index >= rows.size()) return;
        int left = settlingTicks(viewer.getUniqueId());
        if (left > 0) placed(viewer, index, overlays.getOrDefault(viewer.getUniqueId(), Overlay.NONE), 0, left, null);
    }

    public void pivot(float pivot) {
        this.pivot = pivot;
    }

    public void base(double lift) {
        if (base == lift) return;
        base = lift;
        relocate();
    }

    public void content(Consumer<PacketDisplay> content) {
        this.content = content;
    }

    public void cull(CullBox box) {
        CullBox next = flat || box == null ? CullBox.OFF : box;
        if (next.equals(cull)) return;
        cull = next;
        for (PacketDisplay row : rows) {
            if (!row.cull(next.width(), next.height())) continue;
            for (Viewer viewer : resolved) row.send(viewer.player(), row.cullPacket());
        }
    }

    public void style(DisplayStyle style) {
        this.style = style;
    }

    public void flatTop(double top) {
        if (flatTop == top) return;
        flatTop = top;
        relocate();
    }

    public void origin(Location target) {
        if (origin.equals(target)) return;
        boolean worldChanged = origin.getWorld() != target.getWorld();
        origin = target.clone();
        if (worldChanged) {
            despawnAll();
            for (int i = 0; i < rows.size(); i++) rows.get(i).location(rowLocation(i));
            return;
        }
        relocate();
    }

    private void relocate() {
        for (Viewer viewer : resolved) {
            if (!retimed.remove(viewer.player().getUniqueId())) continue;
            for (PacketDisplay row : rows) row.send(viewer.player(), row.moveDurationPacket(moveTicks));
        }
        for (int i = 0; i < rows.size(); i++) {
            PacketDisplay row = rows.get(i);
            row.location(rowLocation(i));
            for (Viewer viewer : resolved) {
                row.sendTeleport(viewer.player(), lift(viewer.player().getUniqueId()));
            }
        }
    }

    void follow(Player viewer, double offset, float factor, int ticks, BiConsumer<Player, PacketWrapper<?>> sink) {
        UUID uuid = viewer.getUniqueId();
        float size = flat && !pop.scales() ? 1.0F : factor;
        boolean moved = lift(uuid) != offset;
        boolean resized = factor(uuid) != size;
        boolean carry = flat && factor != 1.0F;
        if (carry != carried.contains(uuid)) {
            if (carry) carried.add(uuid);
            else carried.remove(uuid);
            if (viewers.contains(uuid) && pop.styles()) {
                text(viewer, overlays.getOrDefault(uuid, Overlay.NONE));
            }
        }
        if (!moved && !resized) return;
        if (offset == 0.0D) lifts.remove(uuid);
        else lifts.put(uuid, offset);
        if (size == 1.0F) factors.remove(uuid);
        else factors.put(uuid, size);
        if (!viewers.contains(uuid)) return;
        if (moved && ticks == moveTicks) retimed.remove(uuid);
        else if (moved) retimed.add(uuid);
        Overlay overlay = overlays.getOrDefault(uuid, Overlay.NONE);
        for (int i = 0; i < rows.size(); i++) {
            PacketDisplay row = rows.get(i);
            if (moved) {
                sink.accept(viewer, row.moveDurationPacket(ticks));
                sink.accept(viewer, row.teleportPacket(offset));
            }
            if (resized && !flat) sink.accept(viewer, placedPacket(uuid, i, overlay, 0, ticks, null));
        }
        if (resized && flat) swell(viewer, ticks, sink);
    }

    private double lift(UUID uuid) {
        Double lift = lifts.get(uuid);
        return lift == null ? 0.0D : lift;
    }

    private float factor(UUID uuid) {
        Float factor = factors.get(uuid);
        return factor == null ? 1.0F : factor;
    }

    private void place(Player viewer) {
        double offset = lift(viewer.getUniqueId());
        for (PacketDisplay row : rows) row.sendTeleport(viewer, offset);
    }

    private Location rowLocation(int index) {
        if (flat) return origin.clone().add(0.0D, base + flatTop - index * flatSpacing * style.scale(), 0.0D);
        return base == 0.0D ? origin : origin.clone().add(0.0D, base, 0.0D);
    }

    private PacketDisplay row(int index) {
        ensureRows(index + 1);
        return rows.get(index);
    }

    public void ensureRows(int count) {
        while (rows.size() < count) {
            int index = rows.size();
            PacketDisplay display = new PacketDisplay(rowLocation(index));
            prepare(display);
            rows.add(display);
            forgetRow(index);
            for (Viewer viewer : resolved) {
                spawnRow(viewer.player(), index);
                Double offset = lifts.get(viewer.player().getUniqueId());
                if (offset != null) display.sendTeleport(viewer.player(), offset);
                reapply(viewer.player());
            }
        }
    }

    private void prepare(PacketDisplay display) {
        display.counter(counter);
        display.owner(name);
        style.applyTo(display);
        display.moveDuration(moveTicks);
        display.cull(cull.width(), cull.height());
        if (flat) {
            display.billboard((byte) 3);
            display.bedrock(true);
            display.twin(false);
        }
        content.accept(display);
    }

    public void trimTo(int keep) {
        while (rows.size() > keep) {
            int index = rows.size() - 1;
            perViewerText.remove(index);
            farText.remove(index);
            forgetRow(index);
            unstale(index);
            PacketDisplay display = rows.remove(index);
            for (Viewer viewer : resolved) display.despawn(viewer.player());
        }
    }

    public void refreshRows() {
        sentText.clear();
        held.clear();
        for (int i = 0; i < rows.size(); i++) {
            PacketDisplay row = rows.get(i);
            boolean twinned = row.twinned();
            prepare(row);
            boolean respawn = twinned != row.twinned();
            for (Viewer viewer : resolved) {
                if (respawn) {
                    row.despawn(viewer.player());
                    spawnRow(viewer.player(), i);
                } else {
                    metaRow(viewer.player(), i);
                }
            }
        }
        relocate();
        for (Viewer viewer : resolved) {
            sendPlaceholderLines(viewer.player());
            reapply(viewer.player());
        }
    }

    public void setText(int index, Component text) {
        setText(index, text, null);
    }

    private void setText(int index, Component text, Component far) {
        PacketDisplay display = row(index);
        display.text(text);
        perViewerText.remove(index);
        if (far == null) farText.remove(index);
        else farText.put(index, far);
        forgetRow(index);
        if (!pausable) {
            unstale(index);
            for (Viewer viewer : resolved) sendRow(viewer.player(), index, display);
            return;
        }
        for (Viewer viewer : resolved) {
            UUID uuid = viewer.player().getUniqueId();
            if (paused(viewer)) {
                stale.computeIfAbsent(uuid, ignored -> new BitSet()).set(index);
                continue;
            }
            BitSet waiting = stale.get(uuid);
            if (waiting != null) waiting.clear(index);
            sendRow(viewer.player(), index, display);
        }
    }

    public void setEffectText(int index, Component text, double viewCos, double viewNear) {
        PacketDisplay display = row(index);
        display.text(text);
        perViewerText.remove(index);
        farText.remove(index);
        forgetRow(index);
        for (Viewer viewer : resolved) {
            UUID uuid = viewer.player().getUniqueId();
            if (ClientCost.effectsHidden(uuid)) continue;
            boolean seen = facing(viewer, viewCos, viewNear);
            Perf.effectSend(seen);
            if (!seen) {
                stale.computeIfAbsent(uuid, ignored -> new BitSet()).set(index);
                continue;
            }
            BitSet rows = stale.get(uuid);
            if (rows != null) rows.clear(index);
            sendRow(viewer.player(), index, display);
            ClientCost.effect(uuid, display.entityId());
        }
    }

    public void flushStale(double viewCos, double viewNear) {
        if (stale.isEmpty() && held.isEmpty()) return;
        for (Viewer viewer : resolved) {
            UUID uuid = viewer.player().getUniqueId();
            BitSet moved = held.get(uuid);
            if (moved != null && !moved.isEmpty() && !paused(viewer)) {
                for (int index = moved.nextSetBit(0); index >= 0 && index < this.rows.size(); index = moved.nextSetBit(index + 1)) {
                    this.rows.get(index).sendCatchUp(viewer.player(), ViewCone.resumeTicks());
                }
                moved.clear();
            }
            BitSet rows = stale.get(uuid);
            if (rows == null || rows.isEmpty() || !facing(viewer, viewCos, viewNear)) continue;
            for (int index = rows.nextSetBit(0); index >= 0 && index < this.rows.size(); index = rows.nextSetBit(index + 1)) {
                sendRow(viewer.player(), index, this.rows.get(index));
            }
            rows.clear();
        }
    }

    boolean facing(Viewer viewer, double viewCos, double viewNear) {
        if (viewCos < -1.0D) return true;
        Location eye = viewer.eye();
        if (eye.getWorld() != origin.getWorld()) return true;
        double dx = origin.getX() - eye.getX();
        double dy = origin.getY() - eye.getY();
        double dz = origin.getZ() - eye.getZ();
        double distance = dx * dx + dy * dy + dz * dz;
        if (distance <= viewNear * viewNear) return true;
        double yaw = Math.toRadians(eye.getYaw());
        double pitch = Math.toRadians(eye.getPitch());
        double cos = Math.cos(pitch);
        double dot = -Math.sin(yaw) * cos * dx - Math.sin(pitch) * dy + Math.cos(yaw) * cos * dz;
        return dot >= viewCos * Math.sqrt(distance);
    }

    private void sendRow(Player viewer, int index, PacketDisplay display) {
        if (replaced(viewer)) return;
        Component far = distant.isEmpty() || !distant.contains(viewer.getUniqueId()) ? null : farText.get(index);
        if (far != null) write(viewer, display, far);
        else if (!restyled(viewer.getUniqueId())) display.sendText(viewer);
        else write(viewer, display, display.text());
        resettle(viewer, index);
    }

    private void unstale(int index) {
        if (stale.isEmpty()) return;
        for (BitSet rows : stale.values()) rows.clear(index);
    }

    public void lines(List<String> lines, boolean dirty, float scale) {
        if (flat) {
            flatTop(Math.max(0, lines.size() - 1) * flatSpacing * scale);
            ensureRows(lines.size());
            trimTo(lines.size());
            for (int i = 0; i < lines.size(); i++) line(i, lines.get(i), dirty);
            return;
        }
        ensureRows(1);
        trimTo(1);
        if (dirty) {
            setTransformAndOpacity(0, new Vector3f(0.0F, 0.0F, 0.0F), new Vector3f(scale, scale, scale),
                    0, 0, style.textOpacity() & 0xFF);
        }
        line(0, String.join("\n", lines), dirty);
    }

    private void line(int index, String raw, boolean dirty) {
        if (Placeholders.has(raw)) setPlaceholderText(index, raw);
        else if (dirty) setText(index, TextFormat.parse(raw), farOf(raw));
    }

    public void setPlaceholderText(int index, String rawLine) {
        PacketDisplay display = row(index);
        perViewerText.put(index, rawLine);
        farText.remove(index);
        display.text(Component.empty());
        List<Player> near = new ArrayList<>(resolved.size());
        for (Viewer viewer : resolved) {
            if (near(viewer)) near.add(viewer.player());
        }
        if (near.isEmpty()) return;
        if (!Placeholders.shares(rawLine)) {
            for (Player viewer : near) sendCurrent(viewer, index, display, rawLine);
            return;
        }
        Player first = near.get(0);
        first.getScheduler().run(plugin, Perf.main(task -> {
            if (!current(index, rawLine)) return;
            String line = Placeholders.applyShared(first, rawLine);
            for (Player viewer : near) sendResolved(viewer, index, display, rawLine, line);
        }), null);
    }

    private boolean current(int index, String rawLine) {
        return rawLine.equals(perViewerText.get(index));
    }

    private void sendCurrent(Player viewer, int index, PacketDisplay display, String rawLine) {
        String named = Placeholders.named(viewer, rawLine);
        if (named != null) {
            arrive(viewer, index, display, rawLine, named);
            return;
        }
        resolveCurrent(viewer, index, display, rawLine);
    }

    private void resolveCurrent(Player viewer, int index, PacketDisplay display, String rawLine) {
        viewer.getScheduler().run(plugin, Perf.main(task -> {
            if (current(index, rawLine)) arrive(viewer, index, display, rawLine, Placeholders.apply(viewer, rawLine));
        }), null);
    }

    private void sendResolved(Player viewer, int index, PacketDisplay display, String source, String line) {
        String named = Placeholders.named(viewer, line);
        if (named != null) {
            arrive(viewer, index, display, source, named);
            return;
        }
        viewer.getScheduler().run(plugin, Perf.main(task ->
                arrive(viewer, index, display, source, Placeholders.apply(viewer, line))), null);
    }

    private void arrive(Player viewer, int index, PacketDisplay display, String source, String text) {
        Map<Integer, String> sent = sentText.get(viewer.getUniqueId());
        if (sent != null && text.equals(sent.get(index)) && !(lod.on() && distant.contains(viewer.getUniqueId()))) return;
        PacketDisplay.onConnection(viewer, () -> {
            if (current(index, source)) deliver(viewer, index, display, text);
        });
    }

    private void deliver(Player viewer, int index, PacketDisplay display, String text) {
        Map<Integer, String> sent = sentText.computeIfAbsent(viewer.getUniqueId(), ignored -> new ConcurrentHashMap<>());
        String shown = lod.on() && distant.contains(viewer.getUniqueId()) ? lod.shorten(text, this::visualRows) : text;
        if (shown.equals(sent.put(index, shown)) || replaced(viewer)) return;
        write(viewer, display, TextFormat.parse(shown));
        resettle(viewer, index);
    }

    private void forgetRow(int index) {
        if (index < rows.size()) {
            int id = rows.get(index).entityId();
            for (Map<Integer, Component> known : written.values()) known.remove(id);
        }
        for (Map<Integer, String> sent : sentText.values()) sent.remove(index);
    }

    public void sendViewerTransform(Player viewer, int index, Vector3f translation, Vector3f scale,
                                    int delay, int duration, int alpha) {
        if (flat) return;
        PacketDisplay display = row(index);
        UUID uuid = viewer.getUniqueId();
        own.computeIfAbsent(uuid, ignored -> new ConcurrentHashMap<>()).put(index, new Base(translation, scale));
        Overlay overlay = overlays.get(uuid);
        int span = duration == 1 ? STREAM_TICKS : duration;
        int shade = Fade.stream(alpha, display.textOpacityValue() & 0xFF);
        if (!transformed(uuid)) {
            display.sendTransformTo(viewer, translation, scale, delay, span, shade);
        } else {
            placed(viewer, index, overlay == null ? Overlay.NONE : overlay, delay, span, shade);
        }
    }

    private void sendPlaceholderLines(Player viewer) {
        for (Map.Entry<Integer, String> entry : perViewerText.entrySet()) {
            int index = entry.getKey();
            if (index < rows.size()) sendCurrent(viewer, index, rows.get(index), entry.getValue());
        }
    }

    public void setRowLook(int index, DisplayStyle look) {
        if (flat) return;
        PacketDisplay display = row(index);
        if (display.textFlags() == look.textFlags() && display.backgroundArgb() == look.backgroundArgb()) return;
        display.textFlags(look.textFlags());
        display.backgroundArgb(look.backgroundArgb());
        forgetRow(index);
        for (Viewer viewer : resolved) {
            metaRow(viewer.player(), index);
            reapply(viewer.player());
        }
    }

    public void setOpacity(int index, int alpha) {
        if (flat) return;
        PacketDisplay display = row(index);
        byte value = (byte) Math.max(0, Math.min(255, alpha));
        if (display.textOpacityValue() == value) return;
        display.textOpacity(value);
        for (Viewer viewer : resolved) display.sendOpacity(viewer.player());
    }

    public void setTransformAndOpacity(int index, Vector3f translation, Vector3f scale,
                                       int delay, int duration, int alpha) {
        if (flat) return;
        PacketDisplay display = row(index);
        display.translation(translation);
        display.scale(scale);
        display.interpolation(delay, duration);
        display.textOpacity((byte) Math.max(0, Math.min(255, alpha)));
        for (Viewer viewer : resolved) transform(viewer, index, delay, duration, (Integer) alpha);
    }

    private void transform(Viewer seen, int index, int delay, int duration, Integer alpha) {
        Player viewer = seen.player();
        UUID uuid = viewer.getUniqueId();
        Map<Integer, Base> bases = own.get(uuid);
        if (bases != null) bases.remove(index);
        Overlay overlay = overlays.get(uuid);
        if (transformed(uuid)) {
            int span = duration == 0 ? settlingTicks(uuid) : duration;
            placed(viewer, index, overlay == null ? Overlay.NONE : overlay, delay, span, alpha);
            return;
        }
        BitSet moved = held.get(uuid);
        if (paused(seen)) {
            if (moved == null) held.put(uuid, moved = new BitSet());
            moved.set(index);
            return;
        }
        if (moved != null) moved.clear(index);
        rows.get(index).sendTransform(viewer, alpha != null);
    }

    public void setTransform(int index, Vector3f translation, Vector3f scale, int delay, int duration) {
        if (flat) return;
        PacketDisplay display = row(index);
        display.translation(translation);
        display.scale(scale);
        display.interpolation(delay, duration);
        for (Viewer viewer : resolved) transform(viewer, index, delay, duration, null);
    }

    public void playRowSound(SoundSettings sound, int index, int rowCount) {
        if (!sound.isEnabled() || sound.volume() <= 0.0F) return;
        float pitch = sound.pitchFor(index, rowCount);
        double radiusSquared = sound.radius() * sound.radius();
        Location at = origin;
        for (Viewer viewer : resolved) {
            if (viewer.eye().getWorld() != at.getWorld() || viewer.eye().distanceSquared(at) > radiusSquared) continue;
            Player player = viewer.player();
            player.getScheduler().run(plugin,
                    Perf.main(task -> player.playSound(at, sound.key(), sound.volume(), pitch)), null);
        }
    }

    public void playCue(SoundCue cue) {
        if (cue == null) return;
        Sounds sounds = Sounds.get();
        for (Viewer viewer : resolved) sounds.playNear(viewer.player(), viewer.eye(), origin, cue);
    }

    public boolean wanted(Map<UUID, Viewer> online) {
        double range = (double) style.viewDistance() * style.viewDistance();
        for (Viewer viewer : online.values()) {
            if (should(viewer, range)) return true;
        }
        return false;
    }

    private boolean should(Viewer viewer, double range) {
        return viewer.bedrock() == flat
                && viewer.eye().getWorld() == origin.getWorld()
                && viewer.eye().distanceSquared(origin) <= range
                && admit.test(viewer.player().getUniqueId());
    }

    private void prune(Map<UUID, Viewer> online) {
        viewers.removeIf(uuid -> !online.containsKey(uuid));
        sentText.keySet().removeIf(uuid -> !viewers.contains(uuid));
        stale.keySet().removeIf(uuid -> !viewers.contains(uuid));
        held.keySet().removeIf(uuid -> !viewers.contains(uuid));
        distant.removeIf(uuid -> !viewers.contains(uuid));
        away.removeIf(uuid -> !viewers.contains(uuid));
        overlays.keySet().removeIf(uuid -> !viewers.contains(uuid));
        own.keySet().removeIf(uuid -> !viewers.contains(uuid));
        settling.keySet().removeIf(uuid -> !viewers.contains(uuid));
        written.keySet().removeIf(uuid -> !viewers.contains(uuid));
        blanked.keySet().removeIf(uuid -> !viewers.contains(uuid));
    }

    private void pruneOffline(Map<UUID, Viewer> online) {
        if (!lifts.isEmpty()) lifts.keySet().removeIf(uuid -> !online.containsKey(uuid));
        if (!factors.isEmpty()) factors.keySet().removeIf(uuid -> !online.containsKey(uuid));
        if (!retimed.isEmpty()) retimed.removeIf(uuid -> !online.containsKey(uuid));
        if (!carried.isEmpty()) carried.removeIf(uuid -> !online.containsKey(uuid));
    }

    private boolean resolve(Map<UUID, Viewer> online) {
        if (viewers.isEmpty()) {
            if (!resolved.isEmpty()) resolved = new ArrayList<>();
            return false;
        }
        List<Viewer> current = resolved.size() == viewers.size() ? resolved : new ArrayList<>(viewers.size());
        current.clear();
        for (UUID uuid : viewers) {
            Viewer viewer = online.get(uuid);
            if (viewer != null) current.add(viewer);
        }
        resolved = current;
        return current.size() < viewers.size();
    }

    public void sync(Map<UUID, Viewer> online, boolean checkRange) {
        boolean left = resolve(online);
        if (left) prune(online);
        if (left || checkRange) pruneOffline(online);

        if (checkRange) {
            if (lod.on()) {
                for (Viewer viewer : resolved) relod(viewer);
            }
            boolean changed = false;
            double range = (double) style.viewDistance() * style.viewDistance();
            for (Map.Entry<UUID, Viewer> entry : online.entrySet()) {
                Viewer viewer = entry.getValue();
                boolean should = should(viewer, range);
                boolean sees = viewers.contains(entry.getKey());
                if (should && !sees) {
                    changed = true;
                    viewers.add(entry.getKey());
                    sentText.remove(entry.getKey());
                    stale.remove(entry.getKey());
                    held.remove(entry.getKey());
                    away.remove(entry.getKey());
                    if (lod.far(viewer.eye().distanceSquared(origin), style.scale(), false)) distant.add(entry.getKey());
                    else distant.remove(entry.getKey());
                    for (int i = 0; i < rows.size(); i++) spawnRow(viewer.player(), i);
                    if (lifts.containsKey(entry.getKey())) place(viewer.player());
                    transformAll(viewer.player());
                    sendPlaceholderLines(viewer.player());
                } else if (!should && sees) {
                    changed = true;
                    viewers.remove(entry.getKey());
                    sentText.remove(entry.getKey());
                    stale.remove(entry.getKey());
                    held.remove(entry.getKey());
                    away.remove(entry.getKey());
                    distant.remove(entry.getKey());
                    drop(entry.getKey());
                    for (PacketDisplay row : rows) row.despawn(viewer.player());
                }
            }
            if (changed) resolve(online);
        }
    }

    public void forgetViewer(UUID uuid) {
        lifts.remove(uuid);
        factors.remove(uuid);
        carried.remove(uuid);
        retimed.remove(uuid);
        drop(uuid);
        stale.remove(uuid);
        held.remove(uuid);
        away.remove(uuid);
        distant.remove(uuid);
        if (!viewers.remove(uuid)) return;
        sentText.remove(uuid);
        List<Viewer> remaining = new ArrayList<>(resolved.size());
        for (Viewer viewer : resolved) {
            if (viewer.player().getUniqueId().equals(uuid)) {
                for (PacketDisplay row : rows) row.despawn(viewer.player());
            } else {
                remaining.add(viewer);
            }
        }
        resolved = remaining;
    }

    public void despawnAll() {
        for (Viewer viewer : resolved) {
            for (PacketDisplay row : rows) row.despawn(viewer.player());
        }
        viewers.clear();
        sentText.clear();
        stale.clear();
        held.clear();
        away.clear();
        distant.clear();
        written.clear();
        blanked.clear();
        overlays.clear();
        own.clear();
        settling.clear();
        resolved = new ArrayList<>();
    }

    public void remove() {
        despawnAll();
        rows.clear();
        perViewerText.clear();
        farText.clear();
    }
}
