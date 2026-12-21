package dev.luis.asyncDisplay.editor;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.interact.ClickGate;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.store.ObjectStore;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class EditorMode implements Listener {

    private static final class Session {
        private ScheduledTask task;
        private String highlight;
        private int ticks;
    }

    private static final int HOTBAR = 9;
    private static final int BOOTS = 36;
    private static final int OFF_HAND = 40;

    private final JavaPlugin plugin;
    private final Supplier<Settings> settings;
    private final Supplier<Messages> messages;
    private final Supplier<HologramEngine> engine;
    private final ObjectService service;
    private final Grabber grabber;
    private final ToolItems tools;
    private final ClickGate gate;
    private final InventoryVault<ItemStack> vault;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> landing = new ConcurrentHashMap<>();
    private final Set<UUID> borrowed = ConcurrentHashMap.newKeySet();
    private Dialogs dialogs;

    public EditorMode(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                      Supplier<HologramEngine> engine, ObjectService service, Grabber grabber, ToolItems tools,
                      ClickGate gate) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.engine = engine;
        this.service = service;
        this.grabber = grabber;
        this.tools = tools;
        this.gate = gate;
        this.vault = new InventoryVault<>(plugin.getDataFolder().toPath().resolve("editor"),
                ItemStack::serializeAsBytes, ItemStack::deserializeBytes);
    }

    public void dialogs(Dialogs opener) {
        this.dialogs = opener;
    }

    public Grabber grabber() {
        return grabber;
    }

    public ToolItems tools() {
        return tools;
    }

    public boolean active(UUID uuid) {
        return sessions.containsKey(uuid);
    }

    public void toggle(Player player) {
        if (active(player.getUniqueId())) exit(player);
        else enter(player);
    }

    public boolean enter(Player player) {
        UUID uuid = player.getUniqueId();
        if (active(uuid)) return true;
        if (player.isDead()) return false;
        if (vault.has(uuid)) {
            if (restore(player, false)) messages.get().send(player, "editor.recovered");
            return false;
        }
        boolean flight = player.getAllowFlight() && !flies(player.getGameMode());
        try {
            vault.stash(uuid, new PlayerCarrier(player, tools), flight, player.isFlying(),
                    player.getInventory().getHeldItemSlot());
        } catch (IOException | RuntimeException exception) {
            failed("log.editor-save-failed", player, exception);
            messages.get().send(player, "editor.save-failed");
            return false;
        }
        Session session = new Session();
        sessions.put(uuid, session);
        PlayerInventory inventory = player.getInventory();
        for (EditorTool tool : EditorTool.values()) inventory.setItem(tool.slot(), tools.create(tool));
        inventory.setHeldItemSlot(EditorTool.MOVE.slot());
        player.setAllowFlight(true);
        landing.remove(uuid);
        session.task = player.getScheduler().runAtFixedRate(plugin, task -> tick(player, session),
                () -> sessions.remove(uuid, session), 1L, 1L);
        messages.get().send(player, "editor.entered");
        return true;
    }

    public void exit(Player player) {
        if (!active(player.getUniqueId())) return;
        grabber.release(player, true, null);
        end(player.getUniqueId());
        if (restore(player, true)) messages.get().send(player, "editor.left");
    }

    private boolean end(UUID uuid) {
        borrowed.remove(uuid);
        grabber.forget(uuid);
        Session session = sessions.remove(uuid);
        if (session == null) return false;
        if (session.task != null) session.task.cancel();
        HologramEngine current = engine.get();
        if (current != null) current.editorOff(uuid);
        return true;
    }

    private boolean restore(Player player, boolean live) {
        try {
            InventoryVault.Backup<ItemStack> backup =
                    vault.restore(player.getUniqueId(), new PlayerCarrier(player, tools), live);
            if (backup == null) return false;
            player.getInventory().setHeldItemSlot(Math.floorMod(backup.held(), HOTBAR));
            flight(player, backup);
            return true;
        } catch (IOException | RuntimeException exception) {
            failed("log.editor-restore-failed", player, exception);
            messages.get().send(player, "editor.restore-failed");
            return false;
        }
    }

    private void flight(Player player, InventoryVault.Backup<ItemStack> backup) {
        boolean allow = flies(player.getGameMode()) || backup.flight();
        boolean airborne = !((Entity) player).isOnGround();
        player.setAllowFlight(allow);
        if (allow) {
            if (backup.flying()) player.setFlying(true);
            return;
        }
        if (!airborne) return;
        player.setFallDistance(0.0F);
        landing.put(player.getUniqueId(), System.currentTimeMillis() + settings.get().landingGraceMillis());
    }

    private static boolean flies(GameMode mode) {
        return mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR;
    }

    private void failed(String key, Player player, Exception exception) {
        ObjectService.log(plugin.getLogger(), messages.get().raw(key),
                player.getName() + ": " + exception.getMessage());
    }

    private void tick(Player player, Session session) {
        if (!player.hasPermission(ObjectService.PERMISSION)) {
            exit(player);
            return;
        }
        if (session.ticks++ % settings.get().highlightTicks() == 0) {
            String held = grabber.grabbed(player);
            session.highlight = held != null ? held : grabber.aim(player);
        }
        engine.get().editor(player.getUniqueId(), session.highlight);
    }

    public void grab(Player player, String name) {
        boolean was = active(player.getUniqueId());
        if (!enter(player)) return;
        if (!was) borrowed.add(player.getUniqueId());
        player.getInventory().setHeldItemSlot(EditorTool.MOVE.slot());
        grabber.grab(player, name, Grabber.Mode.MOVE);
        if (grabber.grabbed(player) == null) released(player);
    }

    public void released(Player player) {
        if (borrowed.remove(player.getUniqueId())) player.getScheduler().run(plugin, task -> exit(player), null);
    }

    public void record(Player player, String name) {
        if (enter(player)) grabber.record(player, name);
    }

    public ItemStack[] equipped(Player player) {
        PlayerInventory inventory = player.getInventory();
        if (!active(player.getUniqueId())) {
            return new ItemStack[]{inventory.getItemInMainHand(), inventory.getItemInOffHand(), inventory.getHelmet(),
                    inventory.getChestplate(), inventory.getLeggings(), inventory.getBoots()};
        }
        try {
            InventoryVault.Backup<ItemStack> backup = vault.read(player.getUniqueId());
            return new ItemStack[]{at(backup, backup.held()), at(backup, OFF_HAND), at(backup, BOOTS + 3),
                    at(backup, BOOTS + 2), at(backup, BOOTS + 1), at(backup, BOOTS)};
        } catch (IOException exception) {
            failed("log.editor-restore-failed", player, exception);
            return new ItemStack[6];
        }
    }

    private static ItemStack at(InventoryVault.Backup<ItemStack> backup, int slot) {
        return slot < backup.slots().size() ? backup.slots().get(slot) : null;
    }

    public void click(Player player, boolean right) {
        if (!active(player.getUniqueId())) return;
        if (!player.hasPermission(ObjectService.PERMISSION)) {
            exit(player);
            return;
        }
        EditorTool tool = tools.tool(player.getInventory().getItemInMainHand());
        if (tool == null) return;
        String held = grabber.grabbed(player);
        switch (tool.action(right, player.isSneaking(), held != null)) {
            case GRAB_MOVE -> aimed(player, name -> grabber.grab(player, name, Grabber.Mode.MOVE));
            case GRAB_ROTATE -> aimed(player, name -> grabber.grab(player, name, Grabber.Mode.ROTATE));
            case GRAB_SCALE -> aimed(player, name -> grabber.grab(player, name, Grabber.Mode.SCALE));
            case PLACE -> grabber.release(player, true, () -> released(player));
            case CENTER -> {
                if (held != null) grabber.release(player, true, () -> {
                    center(player, held);
                    released(player);
                });
                else aimed(player, name -> center(player, name));
            }
            case CREATE -> dialogs.create(player, dialogs.lookPoint(player));
            case CLONE -> aimed(player, name -> service.duplicate(player, name, service.freeName(name),
                    dialogs.lookPoint(player), null));
            case EDIT -> aimed(player, name -> dialogs.open(player, name));
            case DELETE -> aimed(player, name -> dialogs.delete(player, name));
            case UNDO -> service.undo(player, null);
            case REDO -> service.redo(player, null);
            case SNAP -> grabber.toggleSnap(player);
            case SETTINGS -> dialogs.settings(player);
            case WAYPOINT -> {
                String path = grabber.recording(player);
                if (path != null) service.addPoint(player, path, 0L, null);
            }
            case EXIT -> player.getScheduler().run(plugin, task -> exit(player), null);
            case NONE -> {
            }
        }
    }

    private void aimed(Player player, Consumer<String> then) {
        String target = grabber.aim(player);
        if (target == null) messages.get().send(player, "editor.nothing");
        else then.accept(target);
    }

    private void center(Player player, String name) {
        dialogs.center(player, name, result -> {
            if (result == ObjectStore.Result.OK) messages.get().send(player, "object.centered", "name", name);
        });
    }

    public void recover(Player player) {
        if (player.isDead() || active(player.getUniqueId())) return;
        if (!vault.has(player.getUniqueId())) tools.scrub(player);
        else if (restore(player, false)) messages.get().send(player, "editor.recovered");
    }

    public void shutdown() {
        for (UUID uuid : sessions.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            end(uuid);
            if (player != null && !player.isDead()) restore(player, true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        recover(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        boolean live = end(uuid);
        gate.forget(uuid);
        landing.remove(uuid);
        if (!player.isDead() && vault.has(uuid)) restore(player, live);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(tools::is);
        end(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent event) {
        Player player = event.getPlayer();
        end(player.getUniqueId());
        if (!vault.has(player.getUniqueId())) tools.scrub(player);
        else if (restore(player, true)) messages.get().send(player, "editor.recovered");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        keepFlight(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        leave(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        leave(event.getPlayer(), event.getTo());
    }

    public void leave(Player player, Location to) {
        if (crosses(player.getWorld(), to)) exit(player);
    }

    public static boolean crosses(World from, Location to) {
        return to != null && to.getWorld() != null && !to.getWorld().equals(from);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        keepFlight(event.getPlayer());
    }

    private void keepFlight(Player player) {
        if (!active(player.getUniqueId())) return;
        player.getScheduler().run(plugin, task -> {
            if (active(player.getUniqueId())) player.setAllowFlight(true);
        }, null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Long until = landing.remove(event.getEntity().getUniqueId());
        if (until != null && System.currentTimeMillis() < until) event.setCancelled(true);
    }
}
