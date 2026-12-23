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
import dev.luis.asyncDisplay.render.ClientCost;
import dev.luis.asyncDisplay.util.Similar;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import com.google.common.base.Suppliers;
import java.util.Arrays;
import java.util.function.Supplier;
import dev.luis.asyncDisplay.editor.Capture;
import dev.luis.asyncDisplay.editor.ModelImport;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.editor.EditorGuard;
import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.editor.Grabber;
import dev.luis.asyncDisplay.editor.ToolItems;
import dev.luis.asyncDisplay.interact.Gaze;
import dev.luis.asyncDisplay.interact.InteractListener;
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
import dev.luis.asyncDisplay.tour.TourCommand;
import dev.luis.asyncDisplay.tour.TourManager;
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
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.GameMode;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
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
import java.time.ZoneId;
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
import java.util.logging.Level;

public final class Main extends JavaPlugin implements Listener {

    private static final double NO_HINT = -1.0D;

    private volatile FileConfiguration config;
    private volatile Settings settings;
    private volatile Messages messages;
    private volatile Messages forms;
    private volatile ValueCheck check;
    private volatile HologramEngine engine;
    private ClickGate uses;
    private ObjectService service;
    private Grabber grabber;
    private EditorMode editor;
    private volatile Messages toolTexts;
    private Dialogs dialogs;
    private volatile Bedrock bedrock;
    private SeatManager seats;
    private ModelLibrary library;
    private BdeClient bde;
    private ModelImport modelImport;
    private Capture capture;
    private Actions actions;
    private SkinService skins;
    private Templates templates;
    private PacketListenerCommon packets;
    private PacketListenerCommon perf;
    private PacketListenerCommon reachPackets;
    private ClientReach clientReach;
    private final LookHint lookHint = new LookHint();
    private ApiBridge api;
    private TourManager tours;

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
        apply(read());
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
        if (store.brokenHistory() != null) service.warn("log.history-broken", store.brokenHistory());
        ClientCost.types(name -> {
            DisplayObject object = store.get(name);
            return object == null ? null : object.type();
        });
        service.announce(found.stream().filter(ObjectStore.Change::broken).toList());
        actions = new Actions(this, () -> settings);
        getServer().getMessenger().registerOutgoingPluginChannel(this, Actions.proxyChannel(settings));
        skins = new SkinService(getDataFolder().toPath().resolve("skins"), () -> settings, service::warn);
        ClickGate gate = new ClickGate(() -> settings.clickDedupeMillis());
        uses = new ClickGate(() -> settings.clickDedupeMillis());
        grabber = new Grabber(this, () -> settings, () -> messages, () -> engine, service);
        editor = new EditorMode(this, () -> settings, () -> messages, () -> engine, service, grabber,
                new ToolItems(this, () -> settings, () -> toolTexts), gate);
        dialogs = new Dialogs(this, () -> settings, () -> messages, () -> forms, () -> engine, service, editor,
                templates, () -> skins);
        editor.dialogs(dialogs);
        grabber.onDropped(editor::released);
        bde = new BdeClient();
        modelImport = new ModelImport(this, () -> settings, () -> messages, service, dialogs, library, bde);
        capture = new Capture(this, () -> settings, () -> messages, service, library);

        seats = new SeatManager(this, service.store(), this::getConfig, () -> messages,
                uuid -> bedrock != null && bedrock.is(uuid), getDataFolder().toPath());
        getServer().getPluginManager().registerEvents(seats, this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(editor, this);
        getServer().getPluginManager().registerEvents(new EditorGuard(editor, gate, capture), this);
        getServer().getPluginManager().registerEvents(
                new InteractListener(editor, () -> engine, gate, uses, this::touring), this);
        packets = PacketEvents.getAPI().getEventManager()
                .registerListener(new ClickPackets(this, () -> engine, editor, gate, uses, this::touring));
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
        tours = new TourManager(this, () -> messages, () -> skins, uuid -> bedrock != null && bedrock.is(uuid));
        tours.enable();
        dialogs.tours(tours);
        getServer().getCommandMap().register(getName().toLowerCase(Locale.ROOT),
                new TourCommand(this, tours, () -> messages));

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
        if (service != null) service.await(settings.shutdownWaitMillis());
        if (tours != null) tours.shutdown();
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
        ClientCost.clear();
        if (bde != null) bde.close();
    }

    @Override
    public FileConfiguration getConfig() {
        FileConfiguration current = config;
        return current == null ? super.getConfig() : current;
    }

    public void reload(Consumer<Map<String, YamlMerge.Broken>> then, Consumer<RuntimeException> failed) {
        service.run(() -> {
            if (!isEnabled()) return;
            try {
                then.accept(reload());
            } catch (RuntimeException exception) {
                getLogger().log(Level.SEVERE, messages.raw("log.reload-failed"), exception);
                failed.accept(exception);
            }
        });
    }

    private Map<String, YamlMerge.Broken> reload() {
        Loaded next = read();
        stop();
        ClientCost.clear();
        grabber.clear();
        try {
            apply(next);
            service.store().undoLimit(settings.undoLimit());
            service.poll();
            seats.reload();
            templates.reload();
            library.clear();
            skins.forgetFailures();
            tours.reload();
            getServer().getMessenger().registerOutgoingPluginChannel(this, Actions.proxyChannel(settings));
            if (isEnabled()) getServer().getGlobalRegionScheduler().execute(this, this::typeCommands);
            return next.broken();
        } finally {
            if (isEnabled()) {
                start();
                getServer().getOnlinePlayers().forEach(this::reach);
            }
        }
    }

    private record Loaded(boolean running, Map<String, Integer> merged, Map<String, YamlMerge.Broken> broken,
                          FileConfiguration config, Messages messages, Messages forms, Messages toolTexts) {
    }

    private Loaded read() {
        saveDefaultConfig();
        Map<String, Integer> merged = new LinkedHashMap<>();
        Map<String, YamlMerge.Broken> broken = new LinkedHashMap<>();
        for (String resource : MERGED) merge(resource, merged, broken);
        boolean running = settings != null;
        FileConfiguration next = config;
        if (!(running && broken.containsKey("config.yml"))) {
            reloadConfig();
            next = super.getConfig();
        }
        next.set(MineSkinKey.KEY, mineSkinKey(next));
        return new Loaded(running, merged, broken, next, Messages.load(this, "messages.yml"),
                Messages.load(this, "gui/hologram.yml"), Messages.load(this, "gui/editor.yml"));
    }

    private void apply(Loaded next) {
        config = next.config();
        settings = new Settings(getConfig());
        Placeholders.shared(getConfig().getStringList("render.shared-placeholders"));
        Placeholders.measureAs(getConfig().getInt("render.placeholder-measure-chars", 8));
        Conditions.configure(getConfig().getLong("conditions.cache-millis", 1000L));
        PacketDisplay.textCache(getConfig().getInt("render.text-packet-cache", 4096));
        TextFormat.objectSymbol(settings.bedrockObjectSymbol());
        messages = next.messages();
        Countdowns.configure(new Countdown.Units(messages.raw("countdown.days"), messages.raw("countdown.hours"),
                messages.raw("countdown.minutes"), messages.raw("countdown.seconds"), messages.raw("countdown.invalid"),
                messages.raw("countdown.waiting")), ZoneId.systemDefault());
        forms = next.forms();
        toolTexts = next.toolTexts();
        next.merged().forEach((resource, count) -> getLogger().info(Messages.fill(messages.raw("log.merged"),
                "name", resource, "count", String.valueOf(count))));
        next.broken().forEach((resource, error) -> getLogger().warning(TextFormat.plain(Messages.fill(
                messages.raw(brokenKey("log.yml-", resource, error, next.running())), brokenValues(resource, error)))));
        check = new ValueCheck(schema(), getConfig().getConfigurationSection("limits"),
                raw -> !HologramEngine.item(raw).isEmpty(), Main::blockData, name -> library.exists(name),
                raw -> HologramEngine.entity(raw) != null, this::attachable, false)
                .similarItems(raw -> Similar.closest(Labels.shortId(raw), ITEMS.get(), 3));
    }

    public static String brokenKey(String prefix, String resource, YamlMerge.Broken error, boolean running) {
        if (running && resource.equals("config.yml")) return prefix + (error.line() > 0 ? "kept" : "kept-unreadable");
        return prefix + (error.line() > 0 ? "broken" : "unreadable");
    }

    public static String[] brokenValues(String resource, YamlMerge.Broken error) {
        return new String[]{"name", resource, "line", String.valueOf(error.line()), "problem", error.problem()};
    }

    private String mineSkinKey(FileConfiguration config) {
        try {
            return MineSkinKey.load(getDataFolder().toPath(), config);
        } catch (IOException exception) {
            return config.getString(MineSkinKey.KEY, "");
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
        engine = new HologramEngine(this, settings, service.store(), library, skins, actions,
                service::warn);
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
    }

    private void stop() {
        if (ticker != null) ticker.cancel();
        if (watcher != null) watcher.cancel();
        if (folderWatch != null) folderWatch.close();
        if (engine != null) engine.shutdown();
        ticking.set(false);
    }

    private boolean typeCommand(String label, ObjectType type) {
        return TypeCommand.sync(getServer().getCommandMap(), getName().toLowerCase(Locale.ROOT), label,
                getConfig().getBoolean("commands." + label, true),
                () -> new TypeCommand(this, label, type, messages.raw("type-command.description-" + label)));
    }

    private void typeCommands() {
        if (!(typeCommand("npc", ObjectType.NPC) | typeCommand("hologram", ObjectType.HOLOGRAM))) return;
        getServer().getOnlinePlayers().forEach(
                player -> player.getScheduler().run(this, task -> player.updateCommands(), null));
    }

    private Viewer view(Player player) {
        return view(player, NO_HINT);
    }

    private Viewer view(Player player, double hand) {
        Location camera = tours == null ? null : tours.viewEye(player.getUniqueId());
        if (camera != null) return new Viewer(player, camera, bedrock.is(player.getUniqueId()), Double.MAX_VALUE);
        Location eye = player.getEyeLocation();
        boolean flat = bedrock.is(player.getUniqueId());
        if (engine == null) return new Viewer(player, eye, flat);
        double click = clientReach == null ? 0.0D : clientReach.reach(player);
        Gaze.Look look = engine.look(player.getUniqueId(), eye, hand, click, settings.clientReachCone());
        double sight = Double.MAX_VALUE;
        if (look.ray() > 0.0D) {
            RayTraceResult block = player.getWorld().rayTraceBlocks(eye, eye.getDirection(), look.ray(),
                    FluidCollisionMode.NEVER, true);
            if (block != null) sight = block.getHitPosition().distance(eye.toVector());
        }
        if (clientReach != null) clientReach.aim(player, click > 0.0D && (look.facing()
                || look.click() && engine.aimed(eye, Math.min(sight, click))
                || look.widget() > 0.0D && engine.menuAimed(player.getUniqueId())));
        return new Viewer(player, eye, flat, sight, front(player, eye, sight, look.widget()));
    }

    static double front(Player player, Location eye, double sight, double reach) {
        if (reach <= 0.0D) return sight;
        RayTraceResult body = player.getWorld().rayTraceEntities(eye, eye.getDirection(), Math.min(sight, reach),
                entity -> covers(player, entity));
        return body == null ? sight : body.getHitPosition().distance(eye.toVector());
    }

    static boolean covers(Player player, Entity entity) {
        return entity != player && entity != player.getVehicle() && entity instanceof LivingEntity living
                && !(living instanceof ArmorStand) && !living.isInvisible()
                && !(living instanceof Player other && other.getGameMode() == GameMode.SPECTATOR)
                && player.canSee(living);
    }

    private void track(Player player) {
        UUID uuid = player.getUniqueId();
        Consumer<ScheduledTask> body = run -> {
            boolean hinting = player.getTicksLived() % settings.lookHintTicks() == 0
                    && (tours == null || !tours.running(uuid));
            double hand = hinting && engine.hinting() ? playerReach(player) : NO_HINT;
            Viewer seen = view(player, hand);
            engine.viewer(seen);
            if (hinting) hint(player, seen, hand);
            if (player.getTicksLived() % settings.conditionRefreshTicks() == 0) {
                Conditions.refresh(player);
            }
        };
        ScheduledTask task = player.getScheduler().runAtFixedRate(this,
                run -> Perf.main(body).accept(run), null, 1L, 1L);
        if (task == null) return;
        ScheduledTask previous = trackers.put(uuid, task);
        if (previous != null) previous.cancel();
    }

    private void hint(Player player, Viewer seen, double hand) {
        boolean off = !settings.lookHint() || editor.active(player.getUniqueId());
        HologramEngine.PageHint page = off ? null : engine.pageHint(player.getUniqueId());
        LookHint.Spot spot = off || page != null || hand < 0.0D ? null : engine.hinted(seen.eye(), hand, seen.sight());
        if (spot != null && LookHint.BAR_KIND.equals(spot.kind())) spot = null;
        if (page == null && spot == null) {
            lookHint.show(player, null, null, 0L);
            return;
        }
        String kind = page != null ? LookHint.BAR_KIND : spot.kind();
        String own = "look-hint." + kind + (seen.bedrock() ? LookHint.BEDROCK_SUFFIX : "");
        String standard = messages.yaml().isString(own) ? messages.yaml().getString(own)
                : messages.yaml().getString("look-hint." + kind, messages.raw("look-hint.standard"));
        if (page != null && page.sign() != 0) {
            String key = LookHint.pageKey(page.sign(), seen.bedrock());
            standard = LookHint.page(messages.yaml().getString(key, messages.raw(LookHint.pageKey(page.sign(), false))),
                    page.color(), page.icon(), page.title(), page.page());
        }
        if (page != null) spot = new LookHint.Spot("", standard, 0.0D, kind);
        lookHint.show(player, spot, standard, settings.lookHintRefreshMillis());
    }

    private double playerReach(Player player) {
        AttributeInstance own = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        return Math.max(own == null ? 0.0D : own.getValue(), clientReach == null ? 0.0D : clientReach.reach(player));
    }

    public void refresh(Player player) {
        engine.refresh(view(player));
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

    private boolean touring(UUID uuid) {
        return tours != null && tours.running(uuid);
    }

    public TourManager tours() {
        return tours;
    }

    public HologramEngine engine() {
        return engine;
    }
}
