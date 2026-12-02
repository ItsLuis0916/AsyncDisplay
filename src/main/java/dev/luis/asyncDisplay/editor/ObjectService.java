package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

public final class ObjectService {

    public static final String PERMISSION = "asyncdisplay.admin";

    private final JavaPlugin plugin;
    private final ObjectStore store;
    private final Supplier<Messages> messages;
    private final Supplier<ValueCheck> check;
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "AsyncDisplay-IO");
        thread.setDaemon(true);
        return thread;
    });

    public ObjectService(JavaPlugin plugin, ObjectStore store, Supplier<Messages> messages,
                         Supplier<ValueCheck> check) {
        this.check = check;
        this.plugin = plugin;
        this.store = store;
        this.messages = messages;
    }

    public ObjectStore store() {
        return store;
    }

    public void poll() {
        if (!io.isShutdown()) io.execute(this::scan);
    }

    private void scan() {
        try {
            announce(store.scan());
        } catch (IOException exception) {
            String reason = String.valueOf(exception.getMessage());
            log(plugin.getLogger(), messages.get().raw("log.scan-failed"), reason);
            announce("store.scan-failed", reason);
        }
    }

    public void announce(List<ObjectStore.Change> changes) {
        for (ObjectStore.Change change : changes) {
            if (change.broken()) log(plugin.getLogger(), messages.get().raw("log.broken"), change.name());
            announce(change.broken() ? "store.broken" : "store.reloaded", change.name());
        }
    }

    public static void log(Logger logger, String template, String name) {
        logger.warning(Messages.fill(template, "name", name));
    }

    public static String conflictKey(boolean broken) {
        return broken ? "store.damaged" : "store.conflict";
    }

    private void announce(String key, String name) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(PERMISSION)) messages.get().send(player, key, "name", name);
        }
    }

    public void edit(CommandSender sender, String name, Consumer<YamlConfiguration> change,
                     Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            if (store.broken(name)) return ObjectStore.Result.CONFLICT;
            DisplayObject object = store.get(name);
            if (object == null) return ObjectStore.Result.MISSING;
            YamlConfiguration config = object.config();
            change.accept(config);
            ValueCheck.Problem problem = check.get().check(object.config(), config);
            if (problem != null) {
                messages.get().send(sender, problem.message(),
                        "key", problem.key(), "value", problem.value(), "allowed", problem.allowed());
                return ObjectStore.Result.REJECTED;
            }
            return store.put(object.name(), config.saveToString());
        }, name, then);
    }

    public void create(CommandSender sender, String name, String content, Position position,
                       Consumer<ObjectStore.Result> then) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", UUID.randomUUID().toString());
        config.set("type", ObjectType.HOLOGRAM.name());
        config.set("content", content);
        position.write(config);
        defaults(config, content.toLowerCase(java.util.Locale.ROOT));
        insert(sender, name, config.saveToString(), then);
    }

    public void createModel(CommandSender sender, String name, String model, Position position,
                            Consumer<ObjectStore.Result> then) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", UUID.randomUUID().toString());
        config.set("type", ObjectType.MODEL.name());
        config.set("model", model);
        position.write(config);
        defaults(config, "model");
        insert(sender, name, config.saveToString(), then);
    }

    private void defaults(YamlConfiguration config, String key) {
        ConfigurationSection defaults = plugin.getConfig().getConfigurationSection("defaults." + key);
        if (defaults == null) return;
        for (Map.Entry<String, Object> entry : defaults.getValues(true).entrySet()) {
            if (!(entry.getValue() instanceof ConfigurationSection)) config.set(entry.getKey(), entry.getValue());
        }
    }

    public void run(Runnable task) {
        if (!io.isShutdown()) io.execute(task);
    }

    private void insert(CommandSender sender, String name, String yaml, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            if (!DisplayObject.validName(name)) {
                messages.get().send(sender, "object.bad-name", "name", name);
                return ObjectStore.Result.REJECTED;
            }
            if (store.get(name) != null || store.broken(name)) {
                messages.get().send(sender, "object.exists", "name", name);
                return ObjectStore.Result.REJECTED;
            }
            ObjectStore.Result result = store.put(name, yaml);
            if (result == ObjectStore.Result.OK) messages.get().send(sender, "object.created", "name", name);
            return result;
        }, name, then);
    }

    public void duplicate(CommandSender sender, String source, String target, Position position,
                          Consumer<ObjectStore.Result> then) {
        DisplayObject object = store.get(source);
        if (object == null) {
            messages.get().send(sender, "object.unknown", "name", source);
            return;
        }
        YamlConfiguration config = object.config();
        config.set("id", UUID.randomUUID().toString());
        if (position != null) position.write(config);
        insert(sender, target, config.saveToString(), then);
    }

    public String freeName(String base) {
        String stem = base.length() > 44 ? base.substring(0, 44) : base;
        int number = 2;
        while (store.get(stem + "-" + number) != null) number++;
        return stem + "-" + number;
    }

    public void delete(CommandSender sender, String name, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            ObjectStore.Result result = store.delete(name);
            if (result == ObjectStore.Result.OK) messages.get().send(sender, "object.deleted", "name", name);
            return result;
        }, name, then);
    }

    public void undo(CommandSender sender, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            ObjectStore.Undone undone = store.undo();
            if (undone == null) {
                messages.get().send(sender, "undo.empty");
                return ObjectStore.Result.OK;
            }
            if (undone.result() == ObjectStore.Result.OK) messages.get().send(sender, "undo.done", "name", undone.name());
            else report(sender, undone.result(), undone.name());
            return ObjectStore.Result.OK;
        }, "", then);
    }

    private void submit(CommandSender sender, Supplier<ObjectStore.Result> action, String name,
                        Consumer<ObjectStore.Result> then) {
        if (io.isShutdown()) return;
        io.execute(() -> {
            ObjectStore.Result result;
            try {
                result = action.get();
            } catch (RuntimeException exception) {
                result = ObjectStore.Result.FAILED;
            }
            report(sender, result, name);
            if (then == null) return;
            ObjectStore.Result done = result;
            if (sender instanceof Player player) {
                player.getScheduler().run(plugin, task -> then.accept(done), null);
            } else {
                then.accept(done);
            }
        });
    }

    private void report(CommandSender sender, ObjectStore.Result result, String name) {
        switch (result) {
            case CONFLICT -> {
                if (store.broken(name) || store.get(name) != null) {
                    messages.get().send(sender, conflictKey(store.broken(name)), "name", name);
                }
            }
            case MISSING -> messages.get().send(sender, "object.unknown", "name", name);
            case FAILED -> messages.get().send(sender, "store.failed", "name", name);
            case INVALID -> messages.get().send(sender, "store.invalid", "name", name);
            case OK, REJECTED -> {
            }
        }
    }

    public void shutdown() {
        io.shutdown();
        try {
            if (!io.awaitTermination(5L, TimeUnit.SECONDS)) io.shutdownNow();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
