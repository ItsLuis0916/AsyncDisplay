package dev.luis.asyncDisplay;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import dev.luis.asyncDisplay.bridge.ApiBridge;
import dev.luis.asyncDisplay.command.DisplayCommand;
import dev.luis.asyncDisplay.command.TypeCommand;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.config.YamlMerge;
import dev.luis.asyncDisplay.rig.MineSkinKey;
import dev.luis.asyncDisplay.stats.ObjectStats;
import dev.luis.asyncDisplay.stats.StatsSettings;
import dev.luis.asyncDisplay.object.GroupVisibility;
import java.time.Clock;
import dev.luis.asyncDisplay.interact.Actions;
import dev.luis.asyncDisplay.interact.ClickGate;
import dev.luis.asyncDisplay.interact.ClientReach;
import dev.luis.asyncDisplay.interact.ClickPackets;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import java.util.LinkedHashMap;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.dialog.Labels;
import dev.luis.asyncDisplay.util.Similar;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import com.google.common.base.Suppliers;
import java.util.Arrays;
import java.util.function.Supplier;
import dev.luis.asyncDisplay.editor.Capture;
import dev.luis.asyncDisplay.editor.Packs;
import dev.luis.asyncDisplay.editor.ModelImport;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.editor.EditorGuard;
import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.editor.Grabber;
import dev.luis.asyncDisplay.editor.ToolItems;
import dev.luis.asyncDisplay.editor.Selection;
import dev.luis.asyncDisplay.interact.InteractListener;
import dev.luis.asyncDisplay.interact.InteractionManager;
import dev.luis.asyncDisplay.interact.LookHint;
import dev.luis.asyncDisplay.life.Templates;
import dev.luis.asyncDisplay.model.BdeClient;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.render.Bedrock;
import dev.luis.asyncDisplay.render.EntityIds;
import dev.luis.asyncDisplay.seat.SeatManager;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.render.PacketDisplay;
import dev.luis.asyncDisplay.render.Perf;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Conditions;
import dev.luis.asyncDisplay.util.Countdown;
import dev.luis.asyncDisplay.util.Countdowns;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.Location;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import dev.luis.asyncDisplay.store.FolderWatch;
import java.io.File;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import dev.luis.asyncDisplay.config.ShippedFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Main extends JavaPlugin implements Listener {

    private volatile Settings settings;
    private volatile Messages messages;
    private volatile Messages forms;
    private volatile ValueCheck check;
    private volatile HologramEngine engine;
    private InteractionManager interactions;
    private ClickGate uses;
    private ObjectService service;
    private Grabber grabber;
    private EditorMode editor;
    private volatile Messages toolTexts;
    private Dialogs dialogs;
    private final Selection selection = new Selection();
    private Bedrock bedrock;
    private SeatManager seats;
    private ModelLibrary library;
    private BdeClient bde;
    private ModelImport modelImport;
    private Capture capture;
    private Packs packs;
    private Actions actions;
    private SkinService skins;
    private Templates templates;
    private PacketListenerCommon packets;
    private PacketListenerCommon perf;
    private PacketListenerCommon reachPackets;
    private ClientReach clientReach;
    private final LookHint lookHint = new LookHint();
    private Messages spawnTemplate;
    private Messages symbolLibrary;
    private ApiBridge api;
    private volatile StatsSettings statsSettings;
    private ObjectStats stats;
    private ScheduledTask statsSaver;
    private GroupVisibility groups;
    private ScheduledTask groupCheck;

    private static final String SPAWN_TEMPLATE = "templates/npc/spawn-npc.yml";
    private static final String SHIPPED = ".shipped";
    private static final List<String> MERGED = List.of("config.yml", "messages.yml", "gui/hologram.yml",
            "gui/editor.yml", "templates.yml");

    private static final Supplier<List<String>> ITEMS = Suppliers.memoize(() ->
            Arrays.stream(Material.values()).filter(material -> material.isItem() && !material.isLegacy())
                    .map(material -> material.getKey().getKey()).toList());

    private ScheduledTask ticker;
    private ScheduledTask watcher;
    private FolderWatch folderWatch;
    private final AtomicBoolean ticking = new AtomicBoolean();
    private final Map<UUID, ScheduledTask> trackers = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        load();
        stats = new ObjectStats(getDataFolder().toPath().resolve("stats"), () -> statsSettings, Clock.systemDefaultZone(),
                reason -> getLogger().warning(Messages.fill(messages.raw("log.stats-failed"), "reason", reason)));
        stats.load();
        templates = new Templates(getDataFolder().toPath());
        templates.reload();
        Placeholders.detect();
        ObjectStore store;
        List<ObjectStore.Change> found;
        try {
            store = new ObjectStore(getDataFolder().toPath(), settings.undoLimit());
            found = store.scan();
            library = new ModelLibrary(getDataFolder().toPath(),
                    () -> settings.defaultStepTicks(), () -> settings.maxPartsPerModel());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        service = new ObjectService(this, store, () -> messages, () -> check);
        store.onCreate(stats::forget);
        groups = new GroupVisibility(getDataFolder().toPath().resolve("groups.yml"), Clock.systemDefaultZone(),
                reason -> getLogger().warning(Messages.fill(messages.raw("log.groups-failed"), "reason", reason)),
                store::visibility);
        groups.load();
        groups.refresh();
        service.announce(found.stream().filter(ObjectStore.Change::broken).toList());
        actions = new Actions(this, () -> settings);
        getServer().getMessenger().registerOutgoingPluginChannel(this, Actions.proxyChannel(settings));
        skins = new SkinService(getDataFolder().toPath().resolve("skins"), () -> settings, service::warn);
        interactions = new InteractionManager(actions, () -> settings.placeholderRefreshMillis(),
                () -> settings.textCenter());
        ClickGate gate = new ClickGate(() -> settings.clickDedupeMillis());
        uses = new ClickGate(() -> settings.clickDedupeMillis());
        grabber = new Grabber(this, () -> settings, () -> messages, () -> engine, service);
        editor = new EditorMode(this, () -> settings, () -> messages, () -> engine, service, grabber,
                new ToolItems(this, () -> settings, () -> toolTexts), gate);
        dialogs = new Dialogs(this, () -> settings, () -> messages, () -> forms, () -> engine, service, editor,
                templates, () -> spawnTemplate, () -> symbolLibrary, () -> skins, selection);
        editor.dialogs(dialogs);
        dialogs.stats(stats);
        dialogs.groups(groups);
        bde = new BdeClient();
        modelImport = new ModelImport(this, () -> settings, () -> messages, service, dialogs, library, bde);
        capture = new Capture(this, () -> settings, () -> messages, service, library);
        packs = new Packs(this, () -> messages, service, library, this::reload);
        dialogs.packs(packs);

        seats = new SeatManager(this, service.store(), this::getConfig, () -> messages,
                uuid -> bedrock != null && bedrock.is(uuid), getDataFolder().toPath());
        getServer().getPluginManager().registerEvents(seats, this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(editor, this);
        getServer().getPluginManager().registerEvents(new EditorGuard(editor, gate, capture), this);
        getServer().getPluginManager().registerEvents(
                new InteractListener(interactions, editor, () -> engine, gate), this);
        packets = PacketEvents.getAPI().getEventManager()
                .registerListener(new ClickPackets(this, () -> engine, editor, gate, uses));
        perf = PacketEvents.getAPI().getEventManager().registerListener(new Perf());
        clientReach = new ClientReach(this, () -> settings, uuid -> bedrock != null && bedrock.is(uuid));
        getServer().getPluginManager().registerEvents(clientReach, this);
        reachPackets = PacketEvents.getAPI().getEventManager().registerListener(clientReach);

        PluginCommand command = getCommand("display");
        if (command != null) {
            DisplayCommand executor = new DisplayCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        typeCommand("npc", ObjectType.NPC);
        typeCommand("hologram", ObjectType.HOLOGRAM);

        start();
        api = new ApiBridge(this, service, () -> check);
        api.enable();
        getServer().getOnlinePlayers().forEach(this::track);
        getServer().getOnlinePlayers().forEach(
                player -> player.getScheduler().run(this, task -> {
                    editor.recover(player);
                }, null));
    }

    @Override
    public void onDisable() {
        if (api != null) api.disable();
        if (editor != null) editor.shutdown();
        if (clientReach != null) clientReach.shutdown(getServer().getOnlinePlayers());
        if (seats != null) seats.shutdown();
        if (packets != null) PacketEvents.getAPI().getEventManager().unregisterListener(packets);
        if (perf != null) PacketEvents.getAPI().getEventManager().unregisterListener(perf);
        if (reachPackets != null) PacketEvents.getAPI().getEventManager().unregisterListener(reachPackets);
        stop();
        if (skins != null) skins.close();
        trackers.values().forEach(ScheduledTask::cancel);
        trackers.clear();
        if (grabber != null) grabber.clear();
        if (service != null) service.shutdown();
        if (bde != null) bde.close();
    }

    public Map<String, YamlMerge.Broken> reload() {
        seats.standAll();
        stop();
        grabber.clear();
        Map<String, YamlMerge.Broken> broken = load();
        seats.blocks().load();
        groups.load();
        groups.refresh();
        service.poll();
        templates.reload();
        library.clear();
        skins.forgetFailures();
        start();
        getServer().getOnlinePlayers().forEach(this::reach);
        return broken;
    }

    private Map<String, YamlMerge.Broken> load() {
        saveDefaultConfig();
        Map<String, Integer> merged = new LinkedHashMap<>();
        Map<String, YamlMerge.Broken> broken = new LinkedHashMap<>();
        for (String resource : MERGED) merge(resource, merged, broken);
        reloadConfig();
        getConfig().set(MineSkinKey.KEY, mineSkinKey());
        settings = new Settings(getConfig());
        statsSettings = StatsSettings.read(getConfig().getConfigurationSection("stats"));
        Placeholders.shared(getConfig().getStringList("render.shared-placeholders"));
        Placeholders.measureAs(getConfig().getInt("render.placeholder-measure-chars", 8));
        Conditions.configure(getConfig().getLong("conditions.cache-millis", 1000L));
        PacketDisplay.textCache(getConfig().getInt("render.text-packet-cache", 4096));
        TextFormat.objectSymbol(settings.bedrockObjectSymbol());
        messages = Messages.load(this, "messages.yml");
        Countdowns.configure(new Countdown.Units(messages.raw("countdown.days"), messages.raw("countdown.hours"),
                messages.raw("countdown.minutes"), messages.raw("countdown.seconds"), messages.raw("countdown.invalid"),
                messages.raw("countdown.waiting")), ZoneId.systemDefault());
        forms = Messages.load(this, "gui/hologram.yml");
        toolTexts = Messages.load(this, "gui/editor.yml");
        refreshShipped(SPAWN_TEMPLATE);
        spawnTemplate = Messages.load(this, SPAWN_TEMPLATE);
        symbolLibrary = Messages.load(this, "gui/symbols.yml");
        merged.forEach((resource, count) -> getLogger().info(Messages.fill(messages.raw("log.merged"),
                "name", resource, "count", String.valueOf(count))));
        broken.forEach((resource, error) -> getLogger().warning(TextFormat.plain(Messages.fill(
                messages.raw(brokenKey("log.yml-", error)), brokenValues(resource, error)))));
        check = new ValueCheck(schema(), getConfig().getConfigurationSection("limits"),
                raw -> !HologramEngine.item(raw).isEmpty(), Main::blockData, name -> library.exists(name),
                raw -> HologramEngine.entity(raw) != null, this::attachable, false)
                .similarItems(raw -> Similar.closest(Labels.shortId(raw), ITEMS.get(), 3));
        return broken;
    }

    public static String brokenKey(String prefix, YamlMerge.Broken error) {
        return prefix + (error.line() > 0 ? "broken" : "unreadable");
    }

    public static String[] brokenValues(String resource, YamlMerge.Broken error) {
        return new String[]{"name", resource, "line", String.valueOf(error.line()), "problem", error.problem()};
    }

    private void refreshShipped(String resource) {
        try (InputStream shipped = getResource(resource);
             InputStream known = getResource(resource.replace(".yml", ".known"))) {
            if (shipped == null || known == null) return;
            Set<String> hashes = Set.copyOf(new String(known.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::trim).filter(line -> !line.isEmpty()).toList());
            Path trash = getDataFolder().toPath().resolve("trash")
                    .resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")))
                    .resolve(resource).getParent();
            if (ShippedFile.refresh(getDataFolder().toPath().resolve(resource), shipped.readAllBytes(), hashes, trash)) {
                getLogger().info(Messages.fill(messages.raw("log.shipped-updated"), "name", resource));
            }
        } catch (IOException exception) {
            getLogger().warning(Messages.fill(messages.raw("log.shipped-failed"), "name", resource));
        }
    }

    private String mineSkinKey() {
        try {
            return MineSkinKey.load(getDataFolder().toPath(), getConfig());
        } catch (IOException exception) {
            return getConfig().getString(MineSkinKey.KEY, "");
        }
    }

    private void merge(String resource, Map<String, Integer> merged, Map<String, YamlMerge.Broken> broken) {
        Path data = getDataFolder().toPath();
        if (!Files.exists(data.resolve(resource))) saveResource(resource, false);
        try (Reader reader = new InputStreamReader(getResource(resource), StandardCharsets.UTF_8)) {
            int added = YamlMerge.apply(data.resolve(resource), reader, data.resolve(SHIPPED).resolve(resource));
            if (added > 0) merged.put(resource, added);
        } catch (YamlMerge.Broken exception) {
            broken.put(resource, exception);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private boolean attachable(String name) {
        DisplayObject object = service.store().get(name);
        return object != null && object.type() != ObjectType.HOLOGRAM;
    }

    private YamlConfiguration schema() {
        try (Reader reader = new InputStreamReader(getResource("schema.yml"), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static boolean blockData(String raw) {
        try {
            Bukkit.createBlockData(raw);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private void start() {
        EntityIds.start(settings.entityIdStart());
        bedrock = Bedrock.detect(settings.bedrockEnabled());
        engine = new HologramEngine(this, settings, service.store(), interactions, library, skins, actions, selection,
                stats, service::warn);
        long period = settings.tickPeriod();
        ticker = getServer().getGlobalRegionScheduler().runAtFixedRate(this, task -> {
            if (!ticking.compareAndSet(false, true)) return;
            HologramEngine current = engine;
            getServer().getAsyncScheduler().runNow(this, async -> {
                try {
                    current.tick();
                } finally {
                    ticking.set(false);
                }
            });
        }, 1L, period);
        Path root = getDataFolder().toPath();
        folderWatch = new FolderWatch(List.of(root, root.resolve("objects"), root.resolve("models"),
                root.resolve("templates")), System::currentTimeMillis, () -> settings.fullScanMillis());
        watcher = getServer().getAsyncScheduler().runAtFixedRate(this, task -> {
            if (!folderWatch.due()) return;
            service.poll();
            library.refresh();
            templates.reload();
        },
                settings.watchMillis(), settings.watchMillis(), TimeUnit.MILLISECONDS);
        long save = statsSettings.saveSeconds();
        statsSaver = getServer().getAsyncScheduler().runAtFixedRate(this, task -> stats.flush(), save, save,
                TimeUnit.SECONDS);
        groupCheck = getServer().getAsyncScheduler().runAtFixedRate(this, task -> {
            groups.reloadIfChanged();
            groups.refresh();
        }, 60L, 60L, TimeUnit.SECONDS);
    }

    private void stop() {
        if (ticker != null) ticker.cancel();
        if (watcher != null) watcher.cancel();
        if (statsSaver != null) statsSaver.cancel();
        if (stats != null) stats.flush();
        if (groupCheck != null) groupCheck.cancel();
        if (folderWatch != null) folderWatch.close();
        if (engine != null) engine.shutdown();
        ticking.set(false);
    }

    private void typeCommand(String label, ObjectType type) {
        if (!getConfig().getBoolean("commands." + label, true)) return;
        getServer().getCommandMap().register(getName().toLowerCase(Locale.ROOT),
                new TypeCommand(this, label, type, messages.raw("type-command.description-" + label)));
    }

    private Viewer view(Player player) {
        Location eye = player.getEyeLocation();
        double click = engine == null || clientReach == null ? 0.0D : clientReach.reach(player);
        double reach = engine == null ? 0.0D : Math.max(Math.max(engine.lookReach(), engine.hintReach()), click);
        double sight = Double.MAX_VALUE;
        if (reach > 0.0D) {
            RayTraceResult block = player.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach,
                    FluidCollisionMode.NEVER, true);
            if (block != null) sight = block.getHitPosition().distance(eye.toVector());
        }
        if (click > 0.0D) clientReach.aim(player, engine.facing(eye, settings.clientReachCone(), click)
                || engine.aimed(eye, Math.min(sight, click)) || engine.menuAimed(player.getUniqueId()));
        return new Viewer(player, eye, bedrock.is(player.getUniqueId()), sight);
    }

    private void track(Player player) {
        UUID uuid = player.getUniqueId();
        Consumer<ScheduledTask> body = run -> {
            Viewer seen = view(player);
            engine.viewer(seen);
            if (player.getTicksLived() % settings.lookHintTicks() == 0) hint(player, seen);
            if (player.getTicksLived() % Math.max(1, getConfig().getInt("conditions.refresh-ticks", 20)) == 0) {
                Conditions.refresh(player);
            }
        };
        ScheduledTask task = player.getScheduler().runAtFixedRate(this,
                run -> Perf.main(body).accept(run), null, 1L, 1L);
        if (task == null) return;
        ScheduledTask previous = trackers.put(uuid, task);
        if (previous != null) previous.cancel();
    }

    private void hint(Player player, Viewer seen) {
        LookHint.Spot spot = !settings.lookHint() || editor.active(player.getUniqueId()) ? null
                : engine.hinted(seen.eye(), playerReach(player), seen.sight());
        String kind = spot == null ? LookHint.STANDARD_KIND : spot.kind();
        String standard = messages.yaml().getString("look-hint." + kind, messages.raw("look-hint.standard"));
        lookHint.show(player, spot, standard, settings.lookHintRefreshMillis());
    }

    private double playerReach(Player player) {
        AttributeInstance own = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        return Math.max(own == null ? 0.0D : own.getValue(), clientReach == null ? 0.0D : clientReach.reach(player));
    }

    private void reset(Player player) {
        if (!player.isOnline()) return;
        engine.reset(view(player));
        track(player);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        track(event.getPlayer());
        reach(event.getPlayer());
    }

    private void reach(Player player) {
        int chunks = HologramEngine.sendChunks(getConfig().getInt("render.send-view-distance", 0),
                getServer().getViewDistance());
        if (chunks <= 0) return;
        player.getScheduler().run(this, task -> {
            if (!player.isOnline() || !HologramEngine.real(player)) return;
            if (player.getViewDistance() < chunks) player.setViewDistance(chunks);
            player.setSendViewDistance(chunks);
        }, null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (uses != null) uses.forget(uuid);
        Conditions.forget(uuid);
        lookHint.forget(uuid);
        ScheduledTask task = trackers.remove(uuid);
        if (task != null) task.cancel();
        engine.quit(uuid);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerPostRespawnEvent event) {
        reset(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        reset(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        if (event.getCause() == PlayerKickEvent.Cause.FLYING_PLAYER && engine != null && settings.collisionStanding()
                && engine.supports(event.getPlayer())) event.setCancelled(true);
    }

    public Messages messages() {
        return messages;
    }

    public ObjectService service() {
        return service;
    }

    public Dialogs dialogs() {
        return dialogs;
    }

    public ModelImport modelImport() {
        return modelImport;
    }

    public Packs packs() {
        return packs;
    }

    public Capture capture() {
        return capture;
    }

    public SeatManager seats() {
        return seats;
    }

    public Templates templates() {
        return templates;
    }

    public EditorMode editor() {
        return editor;
    }

    public ObjectStats stats() {
        return stats;
    }

    public GroupVisibility groups() {
        return groups;
    }

    public HologramEngine engine() {
        return engine;
    }
}
