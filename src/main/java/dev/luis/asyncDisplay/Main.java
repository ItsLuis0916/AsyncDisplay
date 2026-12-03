package dev.luis.asyncDisplay;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import dev.luis.asyncDisplay.command.DisplayCommand;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.Wand;
import dev.luis.asyncDisplay.interact.InteractListener;
import dev.luis.asyncDisplay.interact.InteractionManager;
import dev.luis.asyncDisplay.render.Bedrock;
import dev.luis.asyncDisplay.render.EntityIds;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Main extends JavaPlugin implements Listener {

    private volatile Settings settings;
    private volatile Messages messages;
    private volatile Messages forms;
    private volatile HologramEngine engine;
    private InteractionManager interactions;
    private ObjectService service;
    private Wand wand;
    private Dialogs dialogs;
    private Bedrock bedrock;

    private ScheduledTask ticker;
    private ScheduledTask watcher;
    private final AtomicBoolean ticking = new AtomicBoolean();
    private final Map<UUID, ScheduledTask> trackers = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        load();
        Placeholders.detect();
        ObjectStore store;
        try {
            store = new ObjectStore(getDataFolder().toPath(), settings.undoLimit());
            store.scan();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        service = new ObjectService(this, store, () -> messages);
        interactions = new InteractionManager(this, () -> settings.placeholderRefreshMillis());
        wand = new Wand(this, () -> settings, () -> messages, () -> engine, service);
        dialogs = new Dialogs(this, () -> settings, () -> messages, () -> forms, () -> engine, service, wand);
        wand.dialog(dialogs::open);

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(wand, this);
        getServer().getPluginManager().registerEvents(new InteractListener(interactions, wand), this);

        PluginCommand command = getCommand("display");
        if (command != null) {
            DisplayCommand executor = new DisplayCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        start();
        getServer().getOnlinePlayers().forEach(this::track);
    }

    @Override
    public void onDisable() {
        stop();
        trackers.values().forEach(ScheduledTask::cancel);
        trackers.clear();
        if (wand != null) wand.clear();
        if (service != null) service.shutdown();
    }

    public void reload() {
        stop();
        wand.clear();
        load();
        start();
    }

    private void load() {
        saveDefaultConfig();
        reloadConfig();
        settings = new Settings(getConfig());
        messages = Messages.load(this, "messages.yml");
        forms = Messages.load(this, "gui/hologram.yml");
    }

    private void start() {
        EntityIds.start(settings.entityIdStart());
        bedrock = Bedrock.detect(settings.bedrockEnabled());
        engine = new HologramEngine(this, settings, service.store(), interactions);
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
        watcher = getServer().getAsyncScheduler().runAtFixedRate(this, task -> service.poll(),
                settings.watchMillis(), settings.watchMillis(), TimeUnit.MILLISECONDS);
    }

    private void stop() {
        if (ticker != null) ticker.cancel();
        if (watcher != null) watcher.cancel();
        if (engine != null) engine.shutdown();
        ticking.set(false);
    }

    private void track(Player player) {
        UUID uuid = player.getUniqueId();
        ScheduledTask task = player.getScheduler().runAtFixedRate(this,
                run -> engine.viewer(new Viewer(player, player.getEyeLocation(), bedrock.is(uuid))), null, 1L, 1L);
        if (task == null) return;
        ScheduledTask previous = trackers.put(uuid, task);
        if (previous != null) previous.cancel();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        track(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        ScheduledTask task = trackers.remove(uuid);
        if (task != null) task.cancel();
        engine.quit(uuid);
    }

    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent event) {
        engine.respawn(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        engine.respawn(event.getPlayer().getUniqueId());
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

    public Wand wand() {
        return wand;
    }

    public HologramEngine engine() {
        return engine;
    }
}
