package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.interact.ClickGate;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.render.DisplayStyle;
import dev.luis.asyncDisplay.render.HologramEngine;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

public final class Wand implements Listener {

    private enum Mode {
        MOVE,
        ROTATE,
        SCALE
    }

    private static final class Grab {
        private final String name;
        private Position position;
        private double distance;
        private double scale;
        private final double startScale;
        private byte billboard;
        private final double center;
        private boolean rotated;
        private boolean model;
        private Snap snap;
        private Mode mode = Mode.MOVE;
        private int ticks;
        private ScheduledTask task;

        private Grab(String name, Position position, DisplayStyle style, double center) {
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
    private final NamespacedKey key;
    private final NamespacedKey snapKey;
    private final NamespacedKey moveKey;
    private final NamespacedKey angleKey;
    private final Map<UUID, Grab> grabs = new ConcurrentHashMap<>();
    private BiConsumer<Player, String> dialog;
    private Capture capture;
    private final ClickGate gate;
    private final Map<UUID, String> recording = new ConcurrentHashMap<>();

    public Wand(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                Supplier<HologramEngine> engine, ObjectService service, ClickGate gate) {
        this.gate = gate;
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.engine = engine;
        this.service = service;
        this.key = new NamespacedKey(plugin, "wand");
        this.snapKey = new NamespacedKey(plugin, "snap");
        this.moveKey = new NamespacedKey(plugin, "snap_move");
        this.angleKey = new NamespacedKey(plugin, "snap_angle");
    }

    public void dialog(BiConsumer<Player, String> opener) {
        this.dialog = opener;
    }

    public void capture(Capture capture) {
        this.capture = capture;
    }

    public void give(Player player) {
        ItemStack item = new ItemStack(settings.get().wandMaterial());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.get().text("wand.item-name"));
        List<Component> lore = messages.get().yaml().getStringList("wand.item-lore").stream()
                .map(dev.luis.asyncDisplay.util.TextFormat::parse)
                .toList();
        meta.lore(lore);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        player.getInventory().addItem(item);
        messages.get().send(player, "wand.given");
    }

    public boolean isWand(ItemStack item) {
        return item != null && !item.isEmpty() && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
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

    public void grab(Player player, String name) {
        DisplayObject object = service.store().get(name);
        DisplayStyle style = engine.get().style(name);
        HologramEngine.Bounds bounds = engine.get().bounds(name);
        Position at = engine.get().position(name);
        if (object == null || style == null || bounds == null || at == null) {
            messages.get().send(player, "object.unknown", "name", name);
            return;
        }
        if (grabs.values().stream().anyMatch(other -> other.name.equals(object.name()))) {
            messages.get().send(player, "wand.busy", "name", object.name());
            return;
        }
        release(player, true, null);

        double center = (bounds.top() + bounds.bottom()) / 2.0D;
        Grab grab = new Grab(object.name(), at, style, center);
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
        messages.get().send(player, "wand.grabbed", "name", grab.name);
    }

    private void update(Player player, Grab grab) {
        if (service.store().get(grab.name) == null) {
            discard(player.getUniqueId());
            return;
        }
        if (grab.mode == Mode.MOVE) {
            Location eye = player.getEyeLocation();
            Vector target = eye.toVector().add(eye.getDirection().multiply(grab.distance));
            grab.position = new Position(player.getWorld().getName(), target.getX(),
                    target.getY() - grab.center * grab.scale / grab.startScale, target.getZ(),
                    grab.position.yaw(), grab.position.pitch());
        }
        engine.get().preview(grab.name,
                new HologramEngine.Preview(shown(grab), grab.billboard, (float) grab.scale));
        if (grab.ticks++ % settings.get().actionbarTicks() == 0) actionbar(player, grab);
    }

    private static Position shown(Grab grab) {
        return grab.snap.apply(grab.position, grab.rotated);
    }

    private void actionbar(Player player, Grab grab) {
        String value = switch (grab.mode) {
            case MOVE -> format(grab.distance);
            case ROTATE -> format(shown(grab).yaw());
            case SCALE -> format(grab.scale);
        };
        player.sendActionBar(messages.get().text("wand.actionbar",
                "name", grab.name,
                "mode", messages.get().raw("wand.mode." + grab.mode.name().toLowerCase(Locale.ROOT)),
                "value", value)
                .append(messages.get().text(grab.snap.on() ? "wand.grid-on" : "wand.grid-off",
                        "move", number(grab.snap.move()), "angle", number(grab.snap.angle()))));
    }

    public void release(Player player, boolean save, Runnable then) {
        Grab grab = grabs.remove(player.getUniqueId());
        if (grab == null) {
            if (then != null) then.run();
            return;
        }
        grab.task.cancel();
        if (!save) {
            engine.get().preview(grab.name, null);
            if (then != null) then.run();
            return;
        }
        Position position = shown(grab);
        service.edit(player, grab.name, config -> {
            engine.get().place(config, position);
            if (grab.scale != grab.startScale) config.set("style.scale", Math.round(grab.scale * 1000.0D) / 1000.0D);
            if (grab.rotated && !grab.model) config.set("style.billboard", "FIXED");
        }, result -> {
            engine.get().preview(grab.name, null);
            messages.get().send(player, "wand.released", "name", grab.name);
            if (then != null) then.run();
        });
    }

    private void discard(UUID uuid) {
        Grab grab = grabs.remove(uuid);
        if (grab == null) return;
        grab.task.cancel();
        engine.get().preview(grab.name, null);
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

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getAction() == Action.PHYSICAL || !isWand(player.getInventory().getItemInMainHand())) return;
        if (!player.hasPermission(ObjectService.PERMISSION)) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;

        boolean right = event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK;
        if (!gate.recent(player.getUniqueId(), !right)) use(player, right);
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

    public void use(Player player, boolean right) {
        if (right && player.isSneaking()) {
            String target = grabbed(player) != null ? grabbed(player) : aim(player);
            release(player, true, () -> dialog.accept(player, target));
        } else if (right) {
            if (grabbed(player) != null) return;
            String target = aim(player);
            if (target == null) messages.get().send(player, "wand.nothing");
            else grab(player, target);
        } else if (grabbed(player) != null) {
            release(player, true, null);
        } else if (player.isSneaking()) {
            if (settings.get().sneakLeftUndo()) service.undo(player, null);
        } else {
            String path = recording.get(player.getUniqueId());
            if (path != null) service.addPoint(player, path, 0L, null);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        Grab grab = grabs.get(player.getUniqueId());
        if (grab == null && (!player.isSneaking() || !isWand(player.getInventory().getItemInMainHand()))) return;
        if (!player.hasPermission(ObjectService.PERMISSION)) return;
        event.setCancelled(true);
        if (grab == null) {
            capture.aimed(player);
            return;
        }
        snap(player, grab.snap.toggled());
        actionbar(player, grab);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onScroll(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        Grab grab = grabs.get(player.getUniqueId());
        if (grab == null || !isWand(player.getInventory().getItem(event.getPreviousSlot()))) return;
        event.setCancelled(true);

        int difference = event.getNewSlot() - event.getPreviousSlot();
        if (difference > HOTBAR / 2) difference -= HOTBAR;
        if (difference < -HOTBAR / 2) difference += HOTBAR;
        if (difference == 0) return;

        if (player.isSneaking()) {
            Mode[] modes = Mode.values();
            grab.mode = modes[Math.floorMod(grab.mode.ordinal() + Integer.signum(difference), modes.length)];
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

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (!grabs.containsKey(event.getPlayer().getUniqueId()) || !isWand(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);
        discard(event.getPlayer().getUniqueId());
        messages.get().send(event.getPlayer(), "wand.cancelled");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        recording.remove(event.getPlayer().getUniqueId());
        gate.forget(event.getPlayer().getUniqueId());
        discard(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        discard(event.getEntity().getUniqueId());
    }

    public void clear() {
        for (UUID uuid : grabs.keySet()) discard(uuid);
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
