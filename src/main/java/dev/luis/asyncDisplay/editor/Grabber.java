package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.render.DisplayStyle;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.store.ObjectStore;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class Grabber {

    public enum Mode {
        MOVE,
        ROTATE,
        SCALE
    }

    private static final class Grab {
        private final Player player;
        private final String name;
        private Position position;
        private double distance;
        private double scale;
        private final double startScale;
        private byte billboard;
        private final double center;
        private boolean moved;
        private boolean rotated;
        private boolean model;
        private Snap snap;
        private Mode mode = Mode.MOVE;
        private int ticks;
        private ScheduledTask task;

        private Grab(Player player, String name, Position position, DisplayStyle style, double center) {
            this.player = player;
            this.name = name;
            this.position = position;
            this.scale = style.scale();
            this.startScale = style.scale();
            this.billboard = style.billboard();
            this.center = center;
        }
    }

    private static final int HOTBAR = 9;
    private static final double SAMPLE = 0.2D;

    private final JavaPlugin plugin;
    private final Supplier<Settings> settings;
    private final Supplier<Messages> messages;
    private final Supplier<HologramEngine> engine;
    private final ObjectService service;
    private final NamespacedKey snapKey;
    private final NamespacedKey moveKey;
    private final NamespacedKey angleKey;
    private final Map<UUID, Grab> grabs = new ConcurrentHashMap<>();
    private final Map<UUID, String> recording = new ConcurrentHashMap<>();
    private volatile Consumer<Player> dropped = player -> {
    };

    public Grabber(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                   Supplier<HologramEngine> engine, ObjectService service) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.engine = engine;
        this.service = service;
        this.snapKey = new NamespacedKey(plugin, "snap");
        this.moveKey = new NamespacedKey(plugin, "snap_move");
        this.angleKey = new NamespacedKey(plugin, "snap_angle");
    }

    public void onDropped(Consumer<Player> hook) {
        dropped = hook;
    }

    public Snap snap(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        Byte on = data.get(snapKey, PersistentDataType.BYTE);
        return new Snap(on == null ? settings.get().snapEnabled() : on == 1,
                data.getOrDefault(moveKey, PersistentDataType.DOUBLE, settings.get().snapMove()),
                data.getOrDefault(angleKey, PersistentDataType.DOUBLE, settings.get().snapAngle()));
    }

    public void snap(Player player, Snap snap) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        data.set(snapKey, PersistentDataType.BYTE, (byte) (snap.on() ? 1 : 0));
        data.set(moveKey, PersistentDataType.DOUBLE, snap.move());
        data.set(angleKey, PersistentDataType.DOUBLE, snap.angle());
        Grab grab = grabs.get(player.getUniqueId());
        if (grab != null) grab.snap = snap;
    }

    public void toggleSnap(Player player) {
        Snap next = snap(player).toggled();
        snap(player, next);
        Grab grab = grabs.get(player.getUniqueId());
        if (grab != null) actionbar(player, grab);
        else player.sendActionBar(messages.get().text(next.on() ? "editor.snap-on" : "editor.snap-off",
                "move", number(next.move()), "angle", number(next.angle())));
    }

    public void grab(Player player, String name, Mode mode) {
        DisplayObject object = service.store().get(name);
        DisplayStyle style = engine.get().style(name);
        HologramEngine.Bounds bounds = engine.get().bounds(name);
        Position at = engine.get().position(name);
        if (object == null || style == null || bounds == null || at == null) {
            messages.get().send(player, "object.unknown", "name", name);
            return;
        }
        if (grabs.entrySet().stream().anyMatch(other -> !other.getKey().equals(player.getUniqueId())
                && other.getValue().name.equals(object.name()))) {
            messages.get().send(player, "editor.busy", "name", object.name());
            return;
        }
        release(player, true, null);

        double center = (bounds.top() + bounds.bottom()) / 2.0D;
        Grab grab = new Grab(player, object.name(), at, style, center);
        grab.mode = mode;
        grab.model = object.type() != ObjectType.HOLOGRAM;
        grab.snap = snap(player);
        Location eye = player.getEyeLocation();
        double distance = at.world().equals(player.getWorld().getName())
                ? eye.toVector().distance(new Vector(at.x(), at.y() + center, at.z()))
                : settings.get().spawnDistance();
        grab.distance = clamp(distance, settings.get().distanceMin(), settings.get().distanceMax());
        grabs.put(player.getUniqueId(), grab);
        grab.task = player.getScheduler().runAtFixedRate(plugin, task -> update(player, grab),
                () -> discard(player.getUniqueId()), 1L, 1L);
        messages.get().send(player, "editor.grabbed", "name", grab.name);
    }

    private void update(Player player, Grab grab) {
        if (service.store().get(grab.name) == null) {
            drop(player);
            return;
        }
        if (grab.mode == Mode.MOVE) {
            Location eye = player.getEyeLocation();
            Vector target = eye.toVector().add(eye.getDirection().multiply(grab.distance));
            grab.position = new Position(player.getWorld().getName(), target.getX(),
                    target.getY() - grab.center * grab.scale / grab.startScale, target.getZ(),
                    grab.position.yaw(), grab.position.pitch());
            grab.moved = true;
        }
        engine.get().ghost(player.getUniqueId(), grab.name);
        engine.get().preview(grab.name,
                new HologramEngine.Preview(shown(grab), grab.billboard, (float) grab.scale));
        if (grab.ticks++ % settings.get().actionbarTicks() == 0) actionbar(player, grab);
    }

    private static Position shown(Grab grab) {
        return grab.snap.apply(grab.position, grab.moved, grab.rotated);
    }

    private void actionbar(Player player, Grab grab) {
        String value = switch (grab.mode) {
            case MOVE -> format(grab.distance);
            case ROTATE -> format(shown(grab).yaw());
            case SCALE -> format(grab.scale);
        };
        player.sendActionBar(messages.get().text("editor.actionbar",
                "name", grab.name,
                "mode", messages.get().raw("editor.mode." + grab.mode.name().toLowerCase(Locale.ROOT)),
                "value", value)
                .append(messages.get().text(grab.snap.on() ? "editor.grid-on" : "editor.grid-off",
                        "move", number(grab.snap.move()), "angle", number(grab.snap.angle())))
                .append(messages.get().text("editor.grab-keys")));
    }

    public void release(Player player, boolean save, Runnable then) {
        Grab grab = grabs.remove(player.getUniqueId());
        if (grab == null) {
            if (then != null) then.run();
            return;
        }
        grab.task.cancel();
        if (!save) {
            engine.get().unghost(player.getUniqueId(), grab.name);
            engine.get().preview(grab.name, null);
            if (then != null) then.run();
            return;
        }
        Position position = shown(grab);
        service.edit(player, grab.name, config -> {
            if (grab.moved || grab.rotated) engine.get().place(config, position);
            if (grab.scale != grab.startScale) config.set("style.scale", Math.round(grab.scale * 1000.0D) / 1000.0D);
            if (grab.rotated && !grab.model) config.set("style.billboard", "FIXED");
        }, result -> {
            engine.get().unghost(player.getUniqueId(), grab.name);
            engine.get().preview(grab.name, null);
            if (result == ObjectStore.Result.OK) messages.get().send(player, "editor.released", "name", grab.name);
            if (then != null) then.run();
        });
    }

    public void cancel(Player player) {
        discard(player.getUniqueId());
        messages.get().send(player, "editor.cancelled");
    }

    private void drop(Player player) {
        discard(player.getUniqueId());
        dropped.accept(player);
    }

    private void discard(UUID uuid) {
        Grab grab = grabs.remove(uuid);
        if (grab == null) return;
        grab.task.cancel();
        engine.get().unghost(uuid, grab.name);
        engine.get().preview(grab.name, null);
    }

    public void forget(UUID uuid) {
        recording.remove(uuid);
        discard(uuid);
    }

    public String grabbed(Player player) {
        Grab grab = grabs.get(player.getUniqueId());
        return grab == null ? null : grab.name;
    }

    public String aim(Player player) {
        Location eye = player.getEyeLocation();
        Vector origin = eye.toVector();
        Vector look = eye.getDirection();
        String best = null;
        double bestDistance = settings.get().grabRange();

        for (DisplayObject object : service.store().all()) {
            Position at = engine.get().position(object.name());
            if (at == null || !at.world().equals(player.getWorld().getName())) continue;
            if (object.type() != ObjectType.HOLOGRAM) {
                BoundingBox box = engine.get().box(object.name());
                RayTraceResult hit = box == null ? null : box.rayTrace(origin, look, bestDistance);
                if (hit == null) continue;
                bestDistance = hit.getHitPosition().distance(origin);
                best = object.name();
                continue;
            }
            HologramEngine.Bounds bounds = engine.get().bounds(object.name());
            DisplayStyle style = engine.get().style(object.name());
            if (bounds == null || style == null) continue;
            double radius = settings.get().hitRadius() * Math.max(0.5D, style.scale());

            for (double y = bounds.bottom(); y <= bounds.top() + SAMPLE; y += SAMPLE) {
                Vector point = new Vector(at.x(), at.y() + Math.min(y, bounds.top()), at.z());
                double along = point.clone().subtract(origin).dot(look);
                if (along <= 0.0D || along >= bestDistance) continue;
                if (origin.clone().add(look.clone().multiply(along)).distance(point) > radius) continue;
                bestDistance = along;
                best = object.name();
            }
        }
        return best;
    }

    public void record(Player player, String name) {
        UUID uuid = player.getUniqueId();
        if (name.equals(recording.get(uuid))) {
            recording.remove(uuid);
            messages.get().send(player, "npc.record-off", "name", name);
            return;
        }
        recording.put(uuid, name);
        messages.get().send(player, "npc.record-on", "name", name);
    }

    public String recording(Player player) {
        return recording.get(player.getUniqueId());
    }

    public void scroll(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        Grab grab = grabs.get(player.getUniqueId());
        if (grab == null) return;
        event.setCancelled(true);

        int difference = event.getNewSlot() - event.getPreviousSlot();
        if (difference > HOTBAR / 2) difference -= HOTBAR;
        if (difference < -HOTBAR / 2) difference += HOTBAR;
        if (difference == 0) return;

        if (player.isSneaking()) {
            Mode[] modes = Mode.values();
            grab.mode = modes[Math.floorMod(grab.mode.ordinal() + Integer.signum(difference), modes.length)];
            int slot = EditorTool.values()[grab.mode.ordinal()].slot();
            player.getScheduler().run(plugin, task -> player.getInventory().setHeldItemSlot(slot), null);
        } else {
            apply(grab, -difference);
        }
        actionbar(player, grab);
    }

    private void apply(Grab grab, int steps) {
        Settings values = settings.get();
        switch (grab.mode) {
            case MOVE -> grab.distance = clamp(grab.distance + steps * values.distanceStep(),
                    values.distanceMin(), values.distanceMax());
            case ROTATE -> {
                Position old = grab.position;
                float yaw = grab.snap.on() ? grab.snap.turn(old.yaw(), steps)
                        : (float) ((old.yaw() + steps * values.rotateStep()) % 360.0D);
                grab.position = new Position(old.world(), old.x(), old.y(), old.z(), yaw, old.pitch());
                grab.billboard = 0;
                grab.rotated = true;
            }
            case SCALE -> grab.scale = clamp(grab.scale + steps * values.scaleStep(),
                    values.scaleMin(), values.scaleMax());
        }
    }

    public void clear() {
        for (Grab grab : grabs.values()) drop(grab.player);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public static String number(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
