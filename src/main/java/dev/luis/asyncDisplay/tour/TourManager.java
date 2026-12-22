package dev.luis.asyncDisplay.tour;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.npc.SkinService;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.event.entity.EntityDismountEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class TourManager implements Listener {

    public static final String PERMISSION = "asyncdisplay.tour";
    public static final String ADMIN = "asyncdisplay.admin";
    private static final String FILE = "tour.yml";

    public enum Start {
        OK,
        COMBAT,
        UNSAFE,
        DISABLED,
        EMPTY,
        BEDROCK,
        BUSY,
        WORLD,
        FAR,
        DEAD
    }

    private final JavaPlugin plugin;
    private final Supplier<Messages> messages;
    private final Supplier<SkinService> skins;
    private final Predicate<UUID> bedrock;
    private final Path file;
    private final SeenStore seen;
    private final NamespacedKey marker;
    private PacketListenerCommon clicks;
    private final Map<UUID, TourSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> fought = new ConcurrentHashMap<>();
    private volatile TourConfig config = TourConfig.empty();
    private volatile Tuning tuning;

    public TourManager(JavaPlugin plugin, Supplier<Messages> messages, Supplier<SkinService> skins,
                       Predicate<UUID> bedrock) {
        this.plugin = plugin;
        this.messages = messages;
        this.skins = skins;
        this.bedrock = bedrock;
        this.file = plugin.getDataFolder().toPath().resolve(FILE);
        this.seen = new SeenStore(plugin.getDataFolder().toPath().resolve("tour-seen.yml"));
        this.marker = new NamespacedKey(plugin, "tour");
        this.tuning = Tuning.read(plugin.getConfig());
    }

    static boolean clicked(PacketTypeCommon type) {
        return type == PacketType.Play.Client.SPECTATE_ENTITY
                || type == PacketType.Play.Client.ANIMATION
                || type == PacketType.Play.Client.USE_ITEM
                || type == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT
                || type == PacketType.Play.Client.INTERACT_ENTITY;
    }

    public void enable() {
        clicks = PacketEvents.getAPI().getEventManager().registerListener(new PacketListenerAbstract() {
            @Override
            public void onPacketReceive(PacketReceiveEvent event) {
                if (!clicked(event.getPacketType())) return;
                if (!(event.getPlayer() instanceof Player player)) return;
                TourSession session = sessions.get(player.getUniqueId());
                if (session != null) player.getScheduler().run(plugin, task -> session.click(), null);
            }
        });
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        load();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            player.getScheduler().run(plugin, task -> recover(player), null);
        }
    }

    public void load() {
        if (!Files.exists(file)) plugin.saveResource(FILE, false);
        if (!seen.load()) ObjectService.log(plugin.getLogger(), messages.get().raw("log.broken"), "tour-seen");
        config = TourConfig.parse(org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file.toFile()),
                note -> plugin.getLogger().warning(Messages.fill(messages.get().raw("tour.log-invalid"),
                        "file", FILE, "problem", note)));
        tuning = Tuning.read(plugin.getConfig(), config.bubble());
    }

    public Tuning tuning() {
        return tuning;
    }

    public TourConfig config() {
        return config;
    }

    public SeenStore seen() {
        return seen;
    }

    public void save(TourConfig next) throws IOException {
        next.store(file);
        config = next;
        tuning = Tuning.read(plugin.getConfig(), next.bubble());
    }

    public boolean running(UUID player) {
        return sessions.containsKey(player);
    }

    public org.bukkit.Location viewEye(UUID player) {
        TourSession session = sessions.get(player);
        return session == null ? null : session.viewEye();
    }

    public Start start(Player player, int first, boolean ignoreEnabled) {
        TourConfig current = config;
        UUID uuid = player.getUniqueId();
        if (bedrock.test(uuid)) return Start.BEDROCK;
        if (!ignoreEnabled && !current.enabled()) return Start.DISABLED;
        if (current.stations().isEmpty()) return Start.EMPTY;
        if (!player.isOnline() || player.isDead()) return Start.DEAD;
        if (sessions.containsKey(uuid) || player.isInsideVehicle() || player.isSleeping()) return Start.BUSY;
        if (inCombat(uuid)) return Start.COMBAT;
        if (player.getFallDistance() > 1.0F || player.isGliding() || player.getFireTicks() > 0) return Start.UNSAFE;
        if (!current.world().isBlank() && !player.getWorld().getName().equals(current.world())) return Start.WORLD;
        if (tooFar(player, current)) return Start.FAR;
        TourSession session = new TourSession(plugin, this, player, current, tuning, messages, skins,
                Math.max(0, Math.min(first, current.stations().size() - 1)));
        if (sessions.putIfAbsent(uuid, session) != null) return Start.BUSY;
        try {
            if (!session.start()) {
                sessions.remove(uuid, session);
                return Start.BUSY;
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Tour start failed for " + player.getName() + ": " + exception);
            session.end(TourSession.Reason.INTERRUPTED);
            return Start.BUSY;
        }
        return Start.OK;
    }

    private boolean inCombat(UUID uuid) {
        Long last = fought.get(uuid);
        return last != null && System.currentTimeMillis() - last
                < plugin.getConfig().getInt("tour.combat-seconds", 10) * 1000L;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFight(EntityDamageByEntityEvent event) {
        Object attacker = event.getDamager() instanceof Projectile shot ? shot.getShooter() : event.getDamager();
        long now = System.currentTimeMillis();
        if (event.getEntity() instanceof Player victim) fought.put(victim.getUniqueId(), now);
        if (attacker instanceof Player player && event.getEntity() instanceof LivingEntity) {
            fought.put(player.getUniqueId(), now);
        }
    }

    private static boolean tooFar(Player player, TourConfig tour) {
        org.bukkit.Location at = player.getLocation();
        double farthest = 0.0D;
        for (Station station : tour.stations()) {
            farthest = Math.max(farthest, Math.hypot(station.camera().x() - at.getX(), station.camera().z() - at.getZ()));
        }
        return Approach.far(farthest, Math.min(player.getClientViewDistance(), player.getSendViewDistance()));
    }

    public boolean skip(Player player) {
        TourSession session = sessions.get(player.getUniqueId());
        if (session == null) return false;
        session.skip();
        return true;
    }

    public void reload() {
        for (TourSession session : List.copyOf(sessions.values())) {
            Player player = session.player();
            player.getScheduler().run(plugin, task -> session.end(TourSession.Reason.RELOAD),
                    () -> session.end(TourSession.Reason.RELOAD));
        }
        load();
    }

    public void shutdown() {
        if (clicks != null) PacketEvents.getAPI().getEventManager().unregisterListener(clicks);
        for (TourSession session : List.copyOf(sessions.values())) session.end(TourSession.Reason.DISABLE);
        sessions.clear();
    }

    void forget(TourSession session) {
        sessions.remove(session.player().getUniqueId(), session);
    }

    void ended(Player player, TourSession.Reason reason) {
        if (reason == TourSession.Reason.FINISHED || reason == TourSession.Reason.SKIPPED) {
            seen.mark(player.getUniqueId());
        }
    }

    void hideFromOthers(Player player) {
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (other.equals(player)) continue;
            other.getScheduler().run(plugin, task -> other.hideEntity(plugin, player), null);
        }
    }

    void showToOthers(Player player) {
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (other.equals(player)) continue;
            if (plugin.isEnabled()) other.getScheduler().run(plugin, task -> other.showEntity(plugin, player), null);
            else other.showEntity(plugin, player);
        }
    }

    void mark(Player player, boolean invisible, boolean invulnerable) {
        player.getPersistentDataContainer().set(marker, PersistentDataType.STRING,
                (invisible ? "1" : "0") + ":" + (invulnerable ? "1" : "0"));
    }

    void unmark(Player player) {
        player.getPersistentDataContainer().remove(marker);
    }

    private void recover(Player player) {
        String stored = player.getPersistentDataContainer().get(marker, PersistentDataType.STRING);
        if (stored == null || sessions.containsKey(player.getUniqueId())) return;
        player.setInvisible(stored.startsWith("1"));
        player.setInvulnerable(stored.endsWith("1"));
        unmark(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        recover(player);
        for (TourSession session : sessions.values()) player.hideEntity(plugin, session.player());
        TourConfig current = config;
        UUID uuid = player.getUniqueId();
        if (!current.enabled() || !current.onFirstJoin() || seen.has(uuid) || bedrock.test(uuid)
                || !player.hasPermission(PERMISSION)) return;
        player.getScheduler().runDelayed(plugin, task -> {
            if (!seen.has(uuid)) start(player, 0, false);
        }, null, Math.max(1, current.joinDelayTicks()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        end(event.getPlayer(), TourSession.Reason.QUIT);
        fought.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        end(event.getEntity(), TourSession.Reason.DEATH);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        end(event.getPlayer(), TourSession.Reason.WORLD);
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        TourSession session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) session.input(event.getInput());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        TourSession session = sessions.get(player.getUniqueId());
        if (session == null) return;
        if (keepsSeat(player)) event.setCancelled(true);
        else session.end(TourSession.Reason.WORLD);
    }

    static boolean keepsSeat(Player player) {
        return player.getCurrentInput().isSneak();
    }

    private void end(Player player, TourSession.Reason reason) {
        TourSession session = sessions.get(player.getUniqueId());
        if (session != null) session.end(reason);
    }

    public List<String> names() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }
}
