package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.store.Versions;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.hologram.AnimationReader;
import dev.luis.asyncDisplay.store.UndoStack;
import dev.luis.asyncDisplay.store.YamlPaths;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Placement;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.TextFormat;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.EmoteSupport;
import java.util.LinkedHashSet;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.LinkedHashMap;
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
            try {
                change.accept(config);
            } catch (YamlPaths.Rejected rejected) {
                messages.get().send(sender, "invalid.index", "key", rejected.getMessage());
                return ObjectStore.Result.REJECTED;
            }
            YamlConfiguration before = object.config();
            if (looped(sender, object.name(), before, config)) return ObjectStore.Result.REJECTED;
            String adopted = Groups.adopted(before, config, store::get);
            if (adopted != null) Groups.set(config, adopted);
            ValueCheck.Problem problem = check.get().check(before, config);
            if (problem != null) {
                messages.get().send(sender, problem.message(),
                        "key", problem.key(), "value", problem.value(), "allowed", problem.allowed());
                return ObjectStore.Result.REJECTED;
            }
            Map<String, String> contents = new LinkedHashMap<>();
            contents.put(object.name(), config.saveToString());
            String group = Groups.of(config);
            if (!group.equals(Groups.of(before))) follow(contents, object.name(), group);
            ObjectStore.Result result = contents.size() == 1
                    ? store.put(source(sender), object.name(), contents.get(object.name())) : store.putAll(source(sender), contents);
            if (result == ObjectStore.Result.OK && object.type() == ObjectType.NPC) {
                emoteHint(sender, object.name(), object.config(), config);
            }
            if (result == ObjectStore.Result.OK) animationHint(sender, object, config);
            return result;
        }, name, then);
    }

    private boolean looped(CommandSender sender, String name, ConfigurationSection before, ConfigurationSection after) {
        if (!Attach.loops(name, after, store::get) || Attach.loops(name, before, store::get)) return false;
        messages.get().send(sender, "invalid.attach-loop", "name", name,
                "target", after.getString("attach.to", ""));
        return true;
    }

    private void follow(Map<String, String> contents, String name, String group) {
        for (String follower : Groups.followers(store.all(), name)) {
            DisplayObject other = store.get(follower);
            if (contents.containsKey(follower) || other == null || store.broken(follower)) continue;
            YamlConfiguration moved = other.config();
            if (Groups.of(moved).equals(group)) continue;
            Groups.set(moved, group);
            contents.put(follower, moved.saveToString());
        }
    }

    public void editAll(CommandSender sender, Collection<String> names,
                        BiConsumer<DisplayObject, YamlConfiguration> change, Consumer<ObjectStore.Result> then) {
        editAll(sender, names, change, List.of(), then);
    }

    public void editAll(CommandSender sender, Collection<String> names,
                        BiConsumer<DisplayObject, YamlConfiguration> change, Collection<String> riding,
                        Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            Map<String, String> contents = new LinkedHashMap<>();
            Map<String, String> regrouped = new LinkedHashMap<>();
            for (String name : names) {
                if (store.broken(name)) {
                    messages.get().send(sender, conflictKey(true), "name", name);
                    return ObjectStore.Result.REJECTED;
                }
                DisplayObject object = store.get(name);
                if (object == null) continue;
                YamlConfiguration before = object.config();
                YamlConfiguration config = object.config();
                try {
                    change.accept(object, config);
                } catch (YamlPaths.Rejected rejected) {
                    messages.get().send(sender, "invalid.index", "key", rejected.getMessage());
                    return ObjectStore.Result.REJECTED;
                }
                if (looped(sender, name, before, config)) return ObjectStore.Result.REJECTED;
                String adopted = Groups.adopted(before, config, store::get);
                if (adopted != null) Groups.set(config, adopted);
                ValueCheck.Problem problem = check.get().check(before, config);
                if (problem != null) {
                    messages.get().send(sender, problem.message(),
                            "key", problem.key(), "value", problem.value(), "allowed", problem.allowed());
                    return ObjectStore.Result.REJECTED;
                }
                String yaml = config.saveToString();
                if (yaml.equals(before.saveToString())) continue;
                contents.put(name, yaml);
                if (!Groups.of(config).equals(Groups.of(before))) regrouped.put(name, Groups.of(config));
            }
            regrouped.forEach((name, group) -> follow(contents, name, group));
            if (contents.isEmpty()) {
                messages.get().send(sender, "selection.nothing");
                return ObjectStore.Result.REJECTED;
            }
            ObjectStore.Result result = store.putAll(source(sender), contents);
            long along = riding.stream().filter(name -> !contents.containsKey(name)).count();
            if (result == ObjectStore.Result.OK && along > 0) {
                messages.get().send(sender, "selection.changed-riding",
                        "count", String.valueOf(contents.size() + along), "riding", String.valueOf(along));
            } else if (result == ObjectStore.Result.OK) {
                messages.get().send(sender, "selection.changed", "count", String.valueOf(contents.size()));
            }
            return result;
        }, "", then);
    }

    public void deleteAll(CommandSender sender, Collection<String> names, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            Map<String, String> contents = new LinkedHashMap<>();
            for (String name : names) {
                if (store.get(name) != null) contents.put(name, null);
            }
            if (contents.isEmpty()) {
                messages.get().send(sender, "selection.nothing");
                return ObjectStore.Result.REJECTED;
            }
            int count = contents.size();
            Map<String, String> freed = freed(contents.keySet());
            contents.putAll(freed);
            ObjectStore.Result result = store.putAll(source(sender), contents);
            if (result == ObjectStore.Result.OK) {
                messages.get().send(sender, "selection.deleted", "count", String.valueOf(count));
                detached(sender, freed.keySet());
            }
            return result;
        }, "", then);
    }

    private Map<String, String> freed(Set<String> gone) {
        Map<String, String> freed = Attach.freed(store.all(), gone, store::get);
        freed.keySet().removeIf(store::broken);
        return freed;
    }

    private void detached(CommandSender sender, Set<String> names) {
        if (!names.isEmpty()) messages.get().send(sender, "object.detached", "names", String.join(", ", names));
    }

    private void animationHint(CommandSender sender, DisplayObject object, YamlConfiguration after) {
        String hint = AnimationReader.hint(object.type(), after);
        if (hint == null || animation(object.config()).equals(animation(after))) return;
        messages.get().send(sender, hint, "name", object.name());
    }

    private static String animation(ConfigurationSection config) {
        ConfigurationSection section = config.getConfigurationSection("animation");
        return section == null ? "" : section.getValues(true).toString();
    }

    private void emoteHint(CommandSender sender, String name, YamlConfiguration before, YamlConfiguration after) {
        Set<Emote> added = new LinkedHashSet<>(EmoteSupport.unsupported(after, plugin.getConfig()));
        if (EmoteSupport.entity(before).equals(EmoteSupport.entity(after))) {
            added.removeAll(EmoteSupport.unsupported(before, plugin.getConfig()));
        }
        if (added.isEmpty()) return;
        String entity = EmoteSupport.entity(after);
        messages.get().send(sender, "npc.emote-unsupported", "name", name,
                "emote", EmoteSupport.keys(List.copyOf(added)), "entity", entity,
                "allowed", EmoteSupport.keys(EmoteSupport.supported(entity, plugin.getConfig())));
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

    public void createAttached(CommandSender sender, String name, String target, double lift, Position position,
                               Consumer<ObjectStore.Result> then) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", UUID.randomUUID().toString());
        config.set("type", ObjectType.HOLOGRAM.name());
        config.set("content", "TEXT");
        new Position(position.world(), position.x(), position.y() + lift, position.z(), position.yaw(), 0.0F)
                .write(config);
        defaults(config, "text");
        config.set("attach.to", target);
        config.set("attach.offset.x", 0.0D);
        config.set("attach.offset.y", lift);
        config.set("attach.offset.z", 0.0D);
        DisplayObject carrier = store.get(target);
        if (carrier != null) Groups.set(config, Groups.of(carrier.config()));
        insert(sender, name, config.saveToString(), then);
    }

    public void createMenu(CommandSender sender, String name, Position position, Consumer<ObjectStore.Result> then) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", UUID.randomUUID().toString());
        config.set("type", ObjectType.MENU.name());
        position.write(config);
        defaults(config, "menu");
        insert(sender, name, config.saveToString(), then);
    }

    public void createNpc(CommandSender sender, String name, String entity, Position position,
                          Consumer<ObjectStore.Result> then) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", UUID.randomUUID().toString());
        config.set("type", ObjectType.NPC.name());
        defaults(config, "npc");
        if (entity != null) config.set("entity", entity);
        ValueCheck.Problem problem = check.get().check(new YamlConfiguration(), only(config, "entity"));
        if (problem != null) {
            messages.get().send(sender, problem.message(),
                    "key", problem.key(), "value", problem.value(), "allowed", problem.allowed());
            return;
        }
        grounded(ObjectType.NPC, position, (world, landed) -> {
            landed.write(config);
            String type = config.getString("entity", "minecraft:player").toLowerCase(Locale.ROOT);
            String plain = type.substring(type.indexOf(':') + 1);
            boolean hidden = world != null && world.getDifficulty() == Difficulty.PEACEFUL
                    && plugin.getConfig().getStringList("npc.hidden-in-peaceful").contains(plain);
            insert(sender, name, config.saveToString(), result -> {
                if (hidden && result == ObjectStore.Result.OK) {
                    messages.get().send(sender, "npc.peaceful", "name", name, "entity", plain);
                }
                if (then != null) then.accept(result);
            });
        });
    }

    public List<String> copyKeys(String part) {
        return plugin.getConfig().getStringList("copy.parts." + part);
    }

    public void copy(CommandSender sender, String from, List<String> targets, String part,
                     Consumer<ObjectStore.Result> then) {
        List<String> keys = copyKeys(part);
        submit(sender, () -> {
            scan();
            DisplayObject source = store.get(from);
            if (source == null || keys.isEmpty()) {
                messages.get().send(sender, source == null ? "object.unknown" : "copy.bad-part", "name", from,
                        "part", part);
                return ObjectStore.Result.REJECTED;
            }
            Map<String, String> contents = new LinkedHashMap<>();
            for (String target : targets) {
                DisplayObject object = store.get(target);
                if (object == null) {
                    messages.get().send(sender, "object.unknown", "name", target);
                    return ObjectStore.Result.REJECTED;
                }
                if (target.equals(from)) continue;
                YamlConfiguration config = object.config();
                if (!StyleCopy.apply(source.config(), config, keys)) continue;
                ValueCheck.Problem problem = check.get().check(object.config(), config);
                if (problem != null) {
                    messages.get().send(sender, problem.message(),
                            "key", problem.key(), "value", problem.value(), "allowed", problem.allowed());
                    return ObjectStore.Result.REJECTED;
                }
                contents.put(target, config.saveToString());
            }
            if (contents.isEmpty()) {
                messages.get().send(sender, "copy.nothing", "name", from);
                return ObjectStore.Result.REJECTED;
            }
            ObjectStore.Result result = store.putAll(source(sender), contents);
            if (result == ObjectStore.Result.OK) {
                messages.get().send(sender, "copy.done", "name", from, "part",
                        messages.get().raw("copy.part." + part), "targets", String.join(", ", contents.keySet()));
            }
            return result;
        }, from, then);
    }

    private static final List<String> IDENTITY = List.of("type", "id");
    private static final String ATTACH_TO = "attach.to";

    public static ValueCheck.Problem fresh(ValueCheck check, ConfigurationSection config, Set<String> group) {
        YamlConfiguration known = new YamlConfiguration();
        for (String key : IDENTITY) {
            if (config.contains(key)) known.set(key, config.get(key));
        }
        String target = config.getString(ATTACH_TO);
        if (target != null && group.contains(target)) known.set(ATTACH_TO, target);
        return check.check(known, config);
    }

    public void createGroup(CommandSender sender, Map<String, String> contents, Consumer<ObjectStore.Result> then) {
        for (String yaml : contents.values()) {
            YamlConfiguration config = new YamlConfiguration();
            try {
                config.loadFromString(yaml);
            } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
                return;
            }
            ValueCheck.Problem problem = fresh(check.get(), config, contents.keySet());
            if (problem != null) {
                messages.get().send(sender, problem.message(),
                        "key", problem.key(), "value", problem.value(), "allowed", problem.allowed());
                if (then != null) then.accept(ObjectStore.Result.REJECTED);
                return;
            }
        }
        submit(sender, () -> {
            scan();
            for (String name : contents.keySet()) {
                if (!DisplayObject.validName(name)) {
                    messages.get().send(sender, "object.bad-name", "name", name);
                    return ObjectStore.Result.REJECTED;
                }
                if (store.get(name) != null || store.broken(name)) {
                    messages.get().send(sender, "object.exists", "name", name);
                    return ObjectStore.Result.REJECTED;
                }
            }
            ObjectStore.Result result = store.putAll(source(sender), contents);
            if (result == ObjectStore.Result.OK) {
                for (String name : contents.keySet()) messages.get().send(sender, "object.created", "name", name);
            }
            return result;
        }, contents.keySet().iterator().next(), then);
    }

    public String changes(List<String> parts) {
        if (parts.isEmpty()) return messages.get().raw("dialog.versions.nothing");
        return String.join(", ", parts.stream()
                .map(part -> messages.get().yaml().getString("dialog.changes." + part, part)).distinct().toList());
    }

    public List<Versions.Version> versions(String name) {
        return Versions.of(store.history(), name, store.content(name),
                Math.max(1, plugin.getConfig().getInt("dialog.versions.max", 10)));
    }

    public void restore(CommandSender sender, String name, String content, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            if (store.get(name) == null) {
                messages.get().send(sender, "object.unknown", "name", name);
                return ObjectStore.Result.REJECTED;
            }
            ObjectStore.Result result = store.put(source(sender), name, content);
            if (result == ObjectStore.Result.OK) messages.get().send(sender, "versions.restored", "name", name);
            return result;
        }, name, then);
    }

    public void landing(DisplayObject object, Position wanted, Consumer<Position> then) {
        if (Attach.read(object.config()) != null) then.accept(wanted);
        else grounded(object.type(), wanted, (world, landed) -> then.accept(landed));
    }

    public void grounded(ObjectType type, Position position, BiConsumer<World, Position> then) {
        World world = Bukkit.getWorld(position.world());
        if (world == null) {
            then.accept(null, position);
            return;
        }
        Location at = new Location(world, position.x(), position.y(), position.z());
        Bukkit.getRegionScheduler().run(plugin, at, task -> {
            int range = plugin.getConfig().getInt("create.ground-range", 64);
            then.accept(world, Placement.settled(type, position, range, height -> {
                Block block = world.getBlockAt(at.getBlockX(), height, at.getBlockZ());
                return block.isPassable() ? Double.NaN : block.getBoundingBox().getMaxY();
            }));
        });
    }

    private static YamlConfiguration only(YamlConfiguration config, String key) {
        YamlConfiguration result = new YamlConfiguration();
        result.set(key, config.get(key));
        return result;
    }

    public void addPoint(Player player, String name, long pause, Consumer<ObjectStore.Result> then) {
        DisplayObject object = store.get(name);
        if (object == null || object.type() != ObjectType.NPC) {
            messages.get().send(player, "npc.not-npc", "name", name);
            return;
        }
        Location at = player.getLocation();
        if (!at.getWorld().getName().equals(object.position().world())) {
            messages.get().send(player, "npc.other-world", "name", name);
            return;
        }
        String point = WalkPath.format(new WalkPath.Point(at.getX(), at.getY(), at.getZ(), Math.max(0L, pause)));
        AtomicInteger count = new AtomicInteger();
        edit(player, name, config -> {
            List<String> points = new ArrayList<>(config.getStringList("path.points"));
            points.add(point);
            count.set(points.size());
            config.set("path.points", points);
        }, result -> {
            if (result == ObjectStore.Result.OK) {
                messages.get().send(player, "npc.point-added", "name", name, "count", String.valueOf(count.get()));
            }
            if (then != null) then.accept(result);
        });
    }

    public void removePoint(CommandSender sender, String name, int index, Consumer<ObjectStore.Result> then) {
        AtomicInteger count = new AtomicInteger();
        edit(sender, name, config -> {
            List<String> points = new ArrayList<>(config.getStringList("path.points"));
            int at = index < 0 ? points.size() - 1 : index;
            if (at >= 0 && at < points.size()) points.remove(at);
            count.set(points.size());
            config.set("path.points", points.isEmpty() ? null : points);
        }, result -> {
            if (result == ObjectStore.Result.OK) {
                messages.get().send(sender, "npc.points-left", "name", name, "count", String.valueOf(count.get()));
            }
            if (then != null) then.accept(result);
        });
    }

    public void clearPoints(CommandSender sender, String name, Consumer<ObjectStore.Result> then) {
        edit(sender, name, config -> config.set("path.points", null), result -> {
            if (result == ObjectStore.Result.OK) messages.get().send(sender, "npc.points-cleared", "name", name);
            if (then != null) then.accept(result);
        });
    }

    public void warn(String key, String name) {
        log(plugin.getLogger(), TextFormat.plain(Messages.fill(messages.get().raw(key), "prefix", "")), name);
        Bukkit.getGlobalRegionScheduler().run(plugin, task -> announce(key, name));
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

    public void defaults(YamlConfiguration config, String key) {
        ConfigurationSection defaults = plugin.getConfig().getConfigurationSection("defaults." + key);
        if (defaults == null) return;
        for (Map.Entry<String, Object> entry : defaults.getValues(true).entrySet()) {
            if (!(entry.getValue() instanceof ConfigurationSection)) config.set(entry.getKey(), entry.getValue());
        }
    }

    public void apply(CommandSender sender, Supplier<ObjectStore.Result> action, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            return action.get();
        }, "", then);
    }

    public ValueCheck check() {
        return check.get();
    }

    public void run(Runnable task) {
        if (!io.isShutdown()) io.execute(task);
    }

    public void await(long millis) {
        if (io.isShutdown()) return;
        try {
            io.submit(() -> {
            }).get(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ignored) {
        }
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
            ObjectStore.Result result = store.put(source(sender), name, yaml);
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
        if (position == null) {
            insert(sender, target, config.saveToString(), then);
            return;
        }
        landing(object, position, landed -> {
            Placement.move(config, landed);
            insert(sender, target, config.saveToString(), then);
        });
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
            Map<String, String> freed = store.get(name) == null ? Map.of() : freed(Set.of(name));
            ObjectStore.Result result;
            if (freed.isEmpty()) {
                result = store.delete(source(sender), name);
            } else {
                Map<String, String> contents = new LinkedHashMap<>();
                contents.put(name, null);
                contents.putAll(freed);
                result = store.putAll(source(sender), contents);
            }
            if (result == ObjectStore.Result.OK) {
                messages.get().send(sender, "object.deleted", "name", name);
                detached(sender, freed.keySet());
            }
            return result;
        }, name, then);
    }

    public void undo(CommandSender sender, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            ObjectStore.Undone undone = store.undo(source(sender));
            if (undone == null) {
                messages.get().send(sender, "undo.empty");
                return ObjectStore.Result.OK;
            }
            if (undone.result() == ObjectStore.Result.CONFLICT && !store.broken(undone.name())) {
                messages.get().send(sender, "undo.conflict", "name", undone.name());
            }
            else if (undone.result() != ObjectStore.Result.OK) report(sender, undone.result(), undone.name());
            else if (undone.kind() == ObjectStore.Kind.IMPORT || undone.kind() == ObjectStore.Kind.GROUP) {
                reportImport(sender, undone);
            }
            else messages.get().send(sender, "undo." + undone.kind().name().toLowerCase(Locale.ROOT),
                        "name", undone.name(), "what", changes(undone.changed()), "by", whose(undone));
            return ObjectStore.Result.OK;
        }, "", then);
    }

    public void redo(CommandSender sender, Consumer<ObjectStore.Result> then) {
        submit(sender, () -> {
            scan();
            ObjectStore.Undone redone = store.redo(source(sender));
            if (redone == null) {
                messages.get().send(sender, "redo.empty");
            } else if (redone.result() == ObjectStore.Result.CONFLICT && !store.broken(redone.name())) {
                messages.get().send(sender, "redo.conflict", "name", redone.name());
            } else if (redone.result() != ObjectStore.Result.OK) {
                report(sender, redone.result(), redone.name());
            } else if (redone.kind() == ObjectStore.Kind.IMPORT || redone.kind() == ObjectStore.Kind.GROUP) {
                redone.kept().forEach(name -> messages.get().send(sender, "redo.kept", "name", name));
                messages.get().send(sender, "redo." + redone.kind().name().toLowerCase(Locale.ROOT),
                        "count", String.valueOf(redone.removed().size()), "by", whose(redone));
            } else {
                messages.get().send(sender, "redo." + redone.kind().name().toLowerCase(Locale.ROOT),
                        "name", redone.name(), "what", changes(redone.changed()), "by", whose(redone));
            }
            return ObjectStore.Result.OK;
        }, "", then);
    }

    private void reportImport(CommandSender sender, ObjectStore.Undone undone) {
        undone.kept().forEach(name -> messages.get().send(sender, "undo.kept", "name", name));
        int shown = Math.min(undone.removed().size(), plugin.getConfig().getInt("import.chat-lines", 15));
        String names = String.join(", ", undone.removed().subList(0, shown));
        messages.get().send(sender, "undo." + undone.kind().name().toLowerCase(Locale.ROOT),
                "count", String.valueOf(undone.removed().size()),
                "names", shown < undone.removed().size() ? names + ", …" : names, "by", whose(undone));
    }

    private String whose(ObjectStore.Undone undone) {
        return messages.get().raw("undo.by-own");
    }

    public static String source(CommandSender sender) {
        return sender instanceof Player player ? player.getUniqueId().toString() : UndoStack.CONSOLE;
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
