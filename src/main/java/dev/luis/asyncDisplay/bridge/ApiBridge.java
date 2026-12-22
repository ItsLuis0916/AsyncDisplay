package dev.luis.asyncDisplay.bridge;

import dev.luis.asyncDisplay.api.AsyncDisplayAPI;
import dev.luis.asyncDisplay.api.Changes;
import dev.luis.asyncDisplay.api.Display;
import dev.luis.asyncDisplay.api.DisplayException;
import dev.luis.asyncDisplay.api.DisplayKind;
import dev.luis.asyncDisplay.api.event.ObjectChangeEvent;
import dev.luis.asyncDisplay.api.event.ObjectClickEvent;
import dev.luis.asyncDisplay.api.event.ObjectCreateEvent;
import dev.luis.asyncDisplay.api.event.ObjectDeleteEvent;
import dev.luis.asyncDisplay.api.event.ObjectLookEvent;
import dev.luis.asyncDisplay.api.event.ObjectNearEvent;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.render.ApiHooks;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ApiBridge implements AsyncDisplayAPI, Listener, DisplayView.Actions {

    private final JavaPlugin plugin;
    private final ObjectService service;
    private final Supplier<ValueCheck> check;
    private final Sensor sensor;
    private final Map<String, Plugin> owners = new ConcurrentHashMap<>();
    private final Object temporaryLock = new Object();

    public ApiBridge(JavaPlugin plugin, ObjectService service, Supplier<ValueCheck> check) {
        this.plugin = plugin;
        this.service = service;
        this.check = check;
        this.sensor = new Sensor(() -> new Sensor.Ranges(
                Math.max(0.0D, plugin.getConfig().getDouble("life.near.hysteresis", 1.0D)),
                Math.max(0.0D, plugin.getConfig().getDouble("life.look.hold-padding", 0.15D))), this::edge);
    }

    public void enable() {
        store().listen(this::changed);
        ApiHooks.install(this::clicked, sensor::tick);
        plugin.getServer().getServicesManager().register(AsyncDisplayAPI.class, this, plugin, ServicePriority.Normal);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void disable() {
        plugin.getServer().getServicesManager().unregister(AsyncDisplayAPI.class, this);
        store().listen(null);
        ApiHooks.reset();
        sensor.clear();
        owners.clear();
    }

    private ObjectStore store() {
        return service.store();
    }

    Display view(DisplayObject object) {
        return object == null ? null : new DisplayView(object, store().temporary(object.name()), this);
    }

    @Override
    public Optional<Display> find(String name) {
        return Optional.ofNullable(view(store().get(name)));
    }

    @Override
    public List<Display> all() {
        return store().all().stream().map(this::view).toList();
    }

    @Override
    public CompletableFuture<Display> create(DisplayKind kind, String name, Location at, Consumer<Changes> setup) {
        String yaml;
        try {
            yaml = fresh(kind, name, at, setup).saveToString();
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
        CompletableFuture<Display> future = new CompletableFuture<>();
        submit(future, () -> {
            ObjectStore store = store();
            if (store.get(name) != null || store.broken(name)) {
                throw new DisplayException(DisplayException.Reason.EXISTS, name);
            }
            return finish(store.put(name, yaml), name);
        });
        return future;
    }

    @Override
    public Display createTemporary(Plugin owner, DisplayKind kind, String name, Location at,
                                   Collection<UUID> viewers, Consumer<Changes> setup) {
        if (owner == null) throw new IllegalArgumentException("owner");
        String yaml = fresh(kind, name, at, setup).saveToString();
        synchronized (temporaryLock) {
            ObjectStore store = store();
            if (store.get(name) != null || store.broken(name)) {
                throw new DisplayException(DisplayException.Reason.EXISTS, name);
            }
            ApiHooks.audience(name, viewers);
            ObjectStore.Result result = store.putTemporary(name, yaml);
            if (result != ObjectStore.Result.OK) {
                ApiHooks.forget(name);
                throw failure(result, name);
            }
            owners.put(name, owner);
            return view(store.get(name));
        }
    }

    @Override
    public CompletableFuture<Display> edit(String name, Consumer<Changes> changes) {
        if (store().temporary(name)) {
            try {
                synchronized (temporaryLock) {
                    YamlConfiguration config = changed(name, changes);
                    return CompletableFuture.completedFuture(finish(store().putTemporary(name, config.saveToString()),
                            name));
                }
            } catch (RuntimeException exception) {
                return CompletableFuture.failedFuture(exception);
            }
        }
        CompletableFuture<Display> future = new CompletableFuture<>();
        submit(future, () -> {
            YamlConfiguration config = changed(name, changes);
            return finish(store().put(name, config.saveToString()), name);
        });
        return future;
    }

    @Override
    public CompletableFuture<Void> delete(String name) {
        if (store().temporary(name)) {
            synchronized (temporaryLock) {
                ObjectStore.Result result = store().removeTemporary(name);
                return result == ObjectStore.Result.OK ? CompletableFuture.completedFuture(null)
                        : CompletableFuture.failedFuture(failure(result, name));
            }
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        submit(future, () -> {
            ObjectStore.Result result = store().delete(name);
            if (result != ObjectStore.Result.OK) throw failure(result, name);
            return null;
        });
        return future;
    }

    @Override
    public void watch(String name, double near, double look) {
        sensor.watch(name, near, look);
    }

    private YamlConfiguration changed(String name, Consumer<Changes> changes) {
        ObjectStore store = store();
        if (store.broken(name)) throw new DisplayException(DisplayException.Reason.CONFLICT, name);
        DisplayObject object = store.get(name);
        if (object == null) throw new DisplayException(DisplayException.Reason.MISSING, name);
        YamlConfiguration before = object.config();
        YamlConfiguration config = object.config();
        if (changes != null) changes.accept(new ChangeSet(config, store::get));
        ValueCheck.Problem problem = check.get().check(before, config);
        if (problem != null) throw invalid(problem);
        return config;
    }

    private YamlConfiguration fresh(DisplayKind kind, String name, Location at, Consumer<Changes> setup) {
        if (!DisplayObject.validName(name)) throw new DisplayException(DisplayException.Reason.BAD_NAME, name);
        if (kind == null) throw new DisplayException(DisplayException.Reason.INVALID_VALUE, "type");
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", UUID.randomUUID().toString());
        config.set("type", ObjectType.valueOf(kind.name()).name());
        if (kind == DisplayKind.HOLOGRAM) config.set("content", "TEXT");
        ChangeSet.position(at).write(config);
        service.defaults(config, kind == DisplayKind.HOLOGRAM ? "text" : kind.name().toLowerCase(Locale.ROOT));
        if (setup != null) setup.accept(new ChangeSet(config, store()::get));
        ValueCheck.Problem problem = ObjectService.fresh(check.get(), config, Set.of());
        if (problem != null) throw invalid(problem);
        return config;
    }

    private <T> void submit(CompletableFuture<T> future, Supplier<T> action) {
        if (!plugin.isEnabled()) {
            future.completeExceptionally(new DisplayException(DisplayException.Reason.FAILED, plugin.getName()));
            return;
        }
        service.poll();
        service.run(() -> {
            try {
                future.complete(action.get());
            } catch (RuntimeException exception) {
                future.completeExceptionally(exception);
            }
        });
    }

    private Display finish(ObjectStore.Result result, String name) {
        if (result != ObjectStore.Result.OK) throw failure(result, name);
        return view(store().get(name));
    }

    static DisplayException failure(ObjectStore.Result result, String name) {
        return new DisplayException(switch (result) {
            case CONFLICT -> DisplayException.Reason.CONFLICT;
            case MISSING -> DisplayException.Reason.MISSING;
            case INVALID, REJECTED -> DisplayException.Reason.INVALID_VALUE;
            case OK, FAILED -> DisplayException.Reason.FAILED;
        }, name);
    }

    private static DisplayException invalid(ValueCheck.Problem problem) {
        return new DisplayException(DisplayException.Reason.INVALID_VALUE, problem.key() + "=" + problem.value());
    }

    private void changed(DisplayObject before, DisplayObject after) {
        unhide(store(), before, after);
        boolean temporary = before != null && owners.containsKey(before.name());
        if (after == null) gone(before.name());
        Event event;
        if (before == null) {
            if (!listened(ObjectCreateEvent.getHandlerList())) return;
            event = new ObjectCreateEvent(view(after));
        } else if (after == null) {
            if (!listened(ObjectDeleteEvent.getHandlerList())) return;
            event = new ObjectDeleteEvent(new DisplayView(before, temporary, this));
        } else {
            if (!listened(ObjectChangeEvent.getHandlerList())) return;
            event = new ObjectChangeEvent(view(before), view(after));
        }
        service.run(() -> plugin.getServer().getPluginManager().callEvent(event));
    }

    static void unhide(ObjectStore store, DisplayObject before, DisplayObject after) {
        if (before == null && !store.temporary(after.name())) ApiHooks.audience(after.name(), null);
    }

    private void gone(String name) {
        owners.remove(name);
        sensor.forget(name);
        ApiHooks.clickable(name, false);
        if (ApiHooks.audience(name) == null) return;
        ApiHooks.audience(name, Set.of());
        if (!plugin.isEnabled()) return;
        plugin.getServer().getAsyncScheduler().runDelayed(plugin, task -> {
            if (store().get(name) == null) ApiHooks.audience(name, null);
        }, 1L, TimeUnit.SECONDS);
    }

    private static boolean listened(HandlerList handlers) {
        return handlers.getRegisteredListeners().length > 0;
    }

    private boolean clicked(Player player, String name, boolean left) {
        if (!listened(ObjectClickEvent.getHandlerList())) return false;
        DisplayObject object = store().get(name);
        if (object == null) return false;
        ObjectClickEvent event = new ObjectClickEvent(player, view(object), left);
        plugin.getServer().getPluginManager().callEvent(event);
        return event.isCancelled();
    }

    private void edge(Viewer viewer, String name, int changed, int now) {
        boolean near = (changed & Sensor.NEAR) != 0 && listened(ObjectNearEvent.getHandlerList());
        boolean look = (changed & Sensor.LOOK) != 0 && listened(ObjectLookEvent.getHandlerList());
        if (!near && !look) return;
        Player player = viewer.player();
        player.getScheduler().run(plugin, task -> {
            DisplayObject object = store().get(name);
            if (object == null || !player.isOnline()) return;
            Display display = view(object);
            if (near) plugin.getServer().getPluginManager()
                    .callEvent(new ObjectNearEvent(player, display, (now & Sensor.NEAR) != 0));
            if (look) plugin.getServer().getPluginManager()
                    .callEvent(new ObjectLookEvent(player, display, (now & Sensor.LOOK) != 0));
        }, null);
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        Plugin gone = event.getPlugin();
        if (gone == plugin) return;
        for (Map.Entry<String, Plugin> entry : Map.copyOf(owners).entrySet()) {
            if (entry.getValue() == gone) delete(entry.getKey());
        }
    }
}
