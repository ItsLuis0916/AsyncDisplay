package dev.luis.asyncDisplay.seat;

import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class SeatManager implements Listener {

    private record Mount(Entity stand, Seats.Spot spot) {
    }

    private record Cached(DisplayObject object, List<Seats.Spot> spots) {
    }

    private static volatile SeatManager current;

    private final Plugin plugin;
    private final ObjectStore store;
    private final Supplier<FileConfiguration> config;
    private final Supplier<Messages> messages;
    private final Predicate<UUID> bedrock;
    private final Predicate<Entity> owned;
    private final SeatBook book = new SeatBook();
    private final SeatBlocks blocks;
    private final Map<UUID, Mount> mounts = new ConcurrentHashMap<>();
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public SeatManager(Plugin plugin, ObjectStore store, Supplier<FileConfiguration> config,
                       Supplier<Messages> messages, Predicate<UUID> bedrock, Path folder) {
        this(plugin, store, config, messages, bedrock, folder, Bukkit::isOwnedByCurrentRegion);
    }

    SeatManager(Plugin plugin, ObjectStore store, Supplier<FileConfiguration> config, Supplier<Messages> messages,
                Predicate<UUID> bedrock, Path folder, Predicate<Entity> owned) {
        this.plugin = plugin;
        this.store = store;
        this.config = config;
        this.messages = messages;
        this.bedrock = bedrock;
        this.owned = owned;
        this.blocks = new SeatBlocks(folder.resolve("seats.yml"));
        loadBlocks();
        current = this;
    }

    public static SeatManager get() {
        return current;
    }

    public static Seats.Spot resolve(String key) {
        SeatManager manager = current;
        return manager == null ? null : manager.spot(key);
    }

    public SeatBlocks blocks() {
        return blocks;
    }

    public void saveBlocks(CommandSender sender) {
        Bukkit.getAsyncScheduler().runNow(plugin, task -> {
            try {
                blocks.save();
            } catch (IOException exception) {
                messages.get().send(sender, "seat.save-failed");
            }
        });
    }

    public Seats.Spot spot(String key) {
        String name = Seats.object(key);
        if (name == null) return null;
        DisplayObject object = store.get(name);
        if (object == null) return null;
        List<Seats.Spot> spots = spots(object);
        int index = Seats.index(key);
        return index < spots.size() ? spots.get(index) : null;
    }

    public List<Seats.Spot> spots(DisplayObject object) {
        if (object.type() == ObjectType.NPC || !Seats.declares(object.yaml())) return List.of();
        Cached cached = cache.get(object.name());
        if (cached != null && cached.object() == object) return cached.spots();
        Position at = object.position();
        List<Seats.Spot> spots = List.copyOf(Seats.of(object.name(), object.config(), at.world(), at.x(), at.y(),
                at.z(), at.yaw(), config.get().getInt("seats.max-per-object", 16)));
        cache.put(object.name(), new Cached(object, spots));
        return spots;
    }

    public Set<String> reserved() {
        Set<String> keys = new HashSet<>();
        for (DisplayObject object : store.all()) {
            if (object.type() != ObjectType.NPC || !Seats.declares(object.yaml())) continue;
            String target = Seats.normalize(object.config().getString(Seats.KEY));
            if (target != null) keys.add(target);
        }
        return keys;
    }

    public boolean sitOn(Player player, String name) {
        if (!enabled()) return false;
        DisplayObject object = store.get(name);
        if (object == null) return false;
        List<Seats.Spot> spots = spots(object);
        if (spots.isEmpty()) return false;
        Set<String> reserved = reserved();
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection();
        Location feet = player.getLocation();
        return sit(player, Seats.pick(spots, spot -> book.free(spot.key(), reserved),
                eye.getX(), eye.getY(), eye.getZ(), look.getX(), look.getY(), look.getZ(),
                feet.getX(), feet.getY(), feet.getZ(),
                config.get().getDouble("seats.hit-radius", 0.55D), config.get().getDouble("seats.reach", 4.5D)));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        if (event.useInteractedBlock() == Event.Result.DENY || !enabled()) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        Seats.Spot spot = blockSpot(block, event.getPlayer().getLocation().getYaw());
        if (spot != null && sit(event.getPlayer(), spot)) event.setCancelled(true);
    }

    private Seats.Spot blockSpot(Block block, float yaw) {
        SeatBlocks.Entry entry = blocks.get(Seats.blockKey(block.getWorld().getName(), block.getX(), block.getY(),
                block.getZ()));
        if (entry == null || !block.getRelative(BlockFace.UP).isPassable()) return null;
        Seats.Spot spot = shape(block, yaw);
        if (spot == null || Float.isNaN(entry.yaw())) return spot;
        return new Seats.Spot(spot.key(), spot.world(), spot.x(), spot.y(), spot.z(), Seats.wrap(entry.yaw()));
    }

    public Seats.Spot shape(Block block, float yaw) {
        BlockData data = block.getBlockData();
        FileConfiguration file = config.get();
        double height = file.getDouble("seats.blocks.height", 0.5D);
        String world = block.getWorld().getName();
        if (data instanceof Stairs stairs && file.getBoolean("seats.blocks.stairs", true)
                && stairs.getHalf() == Bisected.Half.BOTTOM) {
            return Seats.block(world, block.getX(), block.getY(), block.getZ(), height, stairs.getFacing(), yaw);
        }
        if (data instanceof Slab slab && file.getBoolean("seats.blocks.slabs", true)
                && slab.getType() == Slab.Type.BOTTOM) {
            return Seats.block(world, block.getX(), block.getY(), block.getZ(), height, null, yaw);
        }
        return null;
    }

    public boolean sit(Player player, Seats.Spot spot) {
        FileConfiguration file = config.get();
        UUID uuid = player.getUniqueId();
        if (player.isInsideVehicle() || player.isSneaking() || player.isDead()
                || player.getGameMode() == GameMode.SPECTATOR) return false;
        if (file.getBoolean("seats.require-empty-hand", true)
                && !player.getInventory().getItemInMainHand().getType().isAir()) return false;
        if (!player.getWorld().getName().equals(spot.world())) return false;
        double reach = file.getDouble("seats.reach", 4.5D) + 1.0D;
        Location eye = player.getEyeLocation();
        if (spot.distanceSquared(eye.getX(), eye.getY(), eye.getZ()) > reach * reach) return false;
        if (book.seatOf(uuid) != null) return true;
        if (bedrock.test(uuid) && !file.getBoolean("seats.bedrock", true)) {
            messages.get().send(player, "seat.bedrock");
            return true;
        }
        if (!book.claim(spot.key(), uuid, reserved())) {
            messages.get().send(player, "seat.taken");
            return true;
        }
        mount(player, spot);
        return true;
    }

    public void force(CommandSender sender, Player target, String key) {
        if (owned.test(target)) {
            forced(sender, target, key, force(target, key));
            return;
        }
        CompletableFuture<Boolean> done = new CompletableFuture<>();
        if (target.getScheduler().run(plugin, task -> done.complete(force(target, key)),
                () -> done.complete(false)) == null) done.complete(false);
        if (sender instanceof Player) {
            done.thenAccept(sat -> forced(sender, target, key, sat));
            return;
        }
        try {
            forced(sender, target, key,
                    done.get(config.get().getLong("commands.console-wait-millis", 1500L), TimeUnit.MILLISECONDS));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ignored) {
            done.thenAccept(sat -> forced(sender, target, key, sat));
        }
    }

    private void forced(CommandSender sender, Player target, String key, boolean sat) {
        messages.get().send(sender, sat ? "seat.forced" : "seat.not-free", "player", target.getName(), "seat", key);
    }

    public boolean force(Player player, String key) {
        Seats.Spot spot = spot(key);
        if (spot == null || player.isInsideVehicle() || player.isDead()) return false;
        if (!book.claim(spot.key(), player.getUniqueId(), reserved())) return false;
        mount(player, spot);
        return true;
    }

    private void mount(Player player, Seats.Spot spot) {
        World world = Bukkit.getWorld(spot.world());
        UUID uuid = player.getUniqueId();
        if (world == null) {
            book.release(uuid);
            return;
        }
        double offset = config.get().getDouble("seats.mount-offset", 0.0D);
        Location at = new Location(world, spot.x(), spot.y() + offset, spot.z(), spot.yaw(), 0.0F);
        Location face = new Location(world, spot.x(), spot.y(), spot.z(), spot.yaw(), player.getLocation().getPitch());
        player.teleportAsync(face).thenAccept(moved -> {
            ScheduledTask next = player.getScheduler().run(plugin, task -> {
                if (!moved || !player.isOnline() || player.isDead() || !spot.key().equals(book.seatOf(uuid))) {
                    fail(player, spot);
                    return;
                }
                ArmorStand stand = world.spawn(at, ArmorStand.class, created -> {
                    created.setMarker(true);
                    created.setInvisible(true);
                    created.setGravity(false);
                    created.setInvulnerable(true);
                    created.setPersistent(false);
                    created.setSilent(true);
                    created.setSmall(true);
                    AttributeInstance health = created.getAttribute(Attribute.MAX_HEALTH);
                    if (health != null) {
                        health.setBaseValue(1.0D);
                        created.setHealth(1.0D);
                    }
                    created.setRotation(spot.yaw(), 0.0F);
                });
                if (!stand.addPassenger(player)) {
                    stand.remove();
                    fail(player, spot);
                    return;
                }
                seated(uuid, stand, spot);
                player.sendActionBar(messages.get().text("seat.sat"));
                long every = Math.max(1L, config.get().getLong("seats.check-ticks", 10L));
                stand.getScheduler().runAtFixedRate(plugin, check -> watch(check, stand, player, spot),
                        () -> lost(uuid, stand), every, every);
            }, () -> book.release(uuid));
            if (next == null) book.release(uuid);
        });
    }

    private void fail(Player player, Seats.Spot spot) {
        UUID uuid = player.getUniqueId();
        if (spot.key().equals(book.seatOf(uuid))) book.release(uuid);
        if (player.isOnline()) messages.get().send(player, bedrock.test(uuid) ? "seat.bedrock" : "seat.failed");
    }

    void seated(UUID player, Entity stand, Seats.Spot spot) {
        book.claim(spot.key(), player, Set.of());
        mounts.put(player, new Mount(stand, spot));
    }

    private void lost(UUID player, Entity stand) {
        Mount mount = mounts.get(player);
        if (mount == null || mount.stand() != stand) return;
        mounts.remove(player);
        book.release(player);
    }

    void watch(ScheduledTask task, Entity stand, Player player, Seats.Spot spot) {
        Mount mount = mounts.get(player.getUniqueId());
        if (mount == null || mount.stand() != stand) {
            task.cancel();
            if (stand.isValid()) stand.remove();
            return;
        }
        if (player.isOnline() && !player.isDead() && enabled() && stand.getPassengers().contains(player)
                && valid(spot, stand)) return;
        task.cancel();
        end(player.getUniqueId());
    }

    private boolean valid(Seats.Spot spot, Entity stand) {
        if (Seats.isBlock(spot.key())) {
            double height = config.get().getDouble("seats.blocks.height", 0.5D);
            Block seat = stand.getWorld().getBlockAt((int) Math.floor(spot.x()), (int) Math.round(spot.y() - height),
                    (int) Math.floor(spot.z()));
            Seats.Spot now = blockSpot(seat, spot.yaw());
            return now != null && now.yaw() == spot.yaw();
        }
        Seats.Spot now = spot(spot.key());
        double drift = config.get().getDouble("seats.max-drift", 0.05D);
        return now != null && now.distanceSquared(spot.x(), spot.y(), spot.z()) <= drift * drift;
    }

    public String seatOf(UUID player) {
        return book.seatOf(player);
    }

    public UUID occupant(String key) {
        return book.occupant(key);
    }

    public void end(UUID player) {
        Mount mount = mounts.remove(player);
        book.release(player);
        if (mount != null) later(mount.stand());
    }

    private void later(Entity stand) {
        stand.getScheduler().run(plugin, task -> clear(stand), null);
    }

    private static void clear(Entity stand) {
        stand.eject();
        stand.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Mount mount = mounts.get(player.getUniqueId());
        if (mount != null && mount.stand() == event.getDismounted()) end(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (mounts.containsKey(event.getPlayer().getUniqueId())) end(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        if (mounts.containsKey(event.getPlayer().getUniqueId())) end(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        end(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        Mount mount = mounts.remove(uuid);
        book.release(uuid);
        if (mount == null) return;
        if (owned.test(mount.stand())) clear(mount.stand());
        else later(mount.stand());
    }

    private void loadBlocks() {
        if (!blocks.load()) ObjectService.log(plugin.getLogger(), messages.get().raw("log.broken"), "seats");
    }

    public void reload() {
        loadBlocks();
        cache.clear();
        Set<UUID> pending = new HashSet<>(book.sitters());
        pending.removeAll(mounts.keySet());
        pending.forEach(this::end);
        mounts.forEach((uuid, mount) -> mount.stand().getScheduler().run(plugin, task -> {
            Mount current = mounts.get(uuid);
            if (current == mount && (!enabled() || !valid(mount.spot(), mount.stand()))) end(uuid);
        }, null));
    }

    public void shutdown() {
        for (UUID player : Set.copyOf(mounts.keySet())) {
            Mount mount = mounts.remove(player);
            if (mount != null && owned.test(mount.stand())) clear(mount.stand());
        }
        book.sitters().forEach(book::release);
        if (current == this) current = null;
    }

    private boolean enabled() {
        return config.get().getBoolean("seats.enabled", true);
    }
}
