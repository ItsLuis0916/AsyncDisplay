package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.PackFile;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class Packs {

    private static final String EMOTES = "rig/emotes.yml";
    private static final String MODEL_TAG = "pack";
    private static final long KILOBYTE = 1024L;

    private final JavaPlugin plugin;
    private final Supplier<Messages> messages;
    private final ObjectService service;
    private final ModelLibrary library;
    private final Runnable reload;

    public Packs(JavaPlugin plugin, Supplier<Messages> messages, ObjectService service, ModelLibrary library,
                 Runnable reload) {
        this.plugin = plugin;
        this.messages = messages;
        this.service = service;
        this.library = library;
        this.reload = reload;
    }

    public Path folder() {
        return plugin.getDataFolder().toPath().resolve(plugin.getConfig().getString("packs.folder", "packs"));
    }

    private PackFile.Limits limits() {
        FileConfiguration config = plugin.getConfig();
        return new PackFile.Limits(config.getLong("packs.max-bytes", 33_554_432L),
                config.getLong("packs.max-file-bytes", 8_388_608L), config.getInt("packs.max-files", 2000));
    }

    public List<String> groupNames(String group) {
        String clean = Groups.clean(group);
        if (clean.isEmpty()) return List.of();
        return service.store().all().stream().filter(object -> Groups.of(object.config()).equals(clean))
                .map(DisplayObject::name).sorted().toList();
    }

    public List<String> files() {
        List<String> names = new ArrayList<>();
        Path folder = folder();
        if (!Files.isDirectory(folder)) return names;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + PackFile.SUFFIX)) {
            for (Path file : files) {
                String name = PackFile.fileName(file.getFileName().toString());
                if (name != null) names.add(name);
            }
        } catch (IOException exception) {
            return names;
        }
        names.sort(null);
        return names;
    }

    public void export(CommandSender sender, Collection<String> names, String wanted, float facing,
                       Consumer<ObjectStore.Result> then) {
        String file = PackFile.fileName(wanted);
        if (file == null) {
            messages.get().send(sender, "pack.bad-name", "file", PackFile.shown(wanted));
            if (then != null) then.accept(ObjectStore.Result.REJECTED);
            return;
        }
        List<String> chosen = List.copyOf(names);
        service.apply(sender, () -> write(sender, chosen, file, facing), then);
    }

    private ObjectStore.Result write(CommandSender sender, List<String> names, String file, float facing) {
        ObjectStore store = service.store();
        SortedSet<String> chosen = new TreeSet<>();
        for (String name : names) {
            if (store.get(name) == null) continue;
            chosen.add(name);
            chosen.addAll(Groups.followers(store.all(), name));
        }
        if (chosen.isEmpty()) {
            messages.get().send(sender, "pack.empty", "file", file);
            return ObjectStore.Result.REJECTED;
        }
        Map<String, Position> absolute = new LinkedHashMap<>();
        for (String name : chosen) absolute.put(name, absolute(store, store.get(name), 0));
        if (absolute.values().stream().map(Position::world).distinct().count() > 1) {
            messages.get().send(sender, "pack.worlds", "file", file);
            return ObjectStore.Result.REJECTED;
        }
        float step = (float) plugin.getConfig().getDouble("packs.turn-step", 90.0D);
        PackFile.Origin origin = PackFile.origin(absolute.values(), PackFile.snap(facing, step));

        Map<String, String> objects = new LinkedHashMap<>();
        Map<String, String> skins = new LinkedHashMap<>();
        Map<String, String> models = new LinkedHashMap<>();
        List<YamlConfiguration> configs = new ArrayList<>();
        for (String name : chosen) {
            DisplayObject object = store.get(name);
            YamlConfiguration config = object.config();
            Attach attach = Attach.read(config);
            if (attach != null && !chosen.contains(attach.to())) config.set(Attach.KEY, null);
            config.set("id", null);
            PackFile.relative(config, absolute.get(name), origin);
            objects.put(name, config.saveToString());
            configs.add(config);
            if (object.type() == ObjectType.NPC) skin(config, skins);
            if (object.type() == ObjectType.MODEL) model(config.getString("model"), models);
        }
        Set<String> used = PackFile.usedEmotes(configs, ownEmotes().keySet());
        String emotes = emotes(used);

        YamlConfiguration info = new YamlConfiguration();
        info.set("name", file);
        info.set("format", PackFile.FORMAT);
        info.set("plugin-version", plugin.getPluginMeta().getVersion());
        info.set("created", Instant.now().toString());
        info.set("origin.world", origin.world());
        info.set("origin.x", origin.x());
        info.set("origin.y", origin.y());
        info.set("origin.z", origin.z());
        info.set("origin.yaw", (double) origin.yaw());
        info.set("objects", List.copyOf(objects.keySet()));
        info.set("emotes", List.copyOf(used));
        info.set("models", List.copyOf(models.keySet()));
        info.set("skins", skins.size());

        Path folder = folder();
        String free = PackFile.renames(List.of(file),
                name -> Files.exists(folder.resolve(name + PackFile.SUFFIX)), 48).get(file);
        try {
            byte[] bytes = PackFile.write(new PackFile.Pack(info, objects, skins, models, emotes));
            Files.createDirectories(folder);
            Path target = folder.resolve(free + PackFile.SUFFIX);
            Path temp = folder.resolve(free + PackFile.SUFFIX + ".tmp");
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temp, target);
            }
        } catch (IOException exception) {
            messages.get().send(sender, "pack.failed", "file", free);
            return ObjectStore.Result.REJECTED;
        }
        messages.get().send(sender, "pack.exported", "file", free, "count", String.valueOf(objects.size()),
                "skins", String.valueOf(skins.size()), "emotes", String.valueOf(used.size()),
                "models", String.valueOf(models.size()));
        return ObjectStore.Result.OK;
    }

    private static Position absolute(ObjectStore store, DisplayObject object, int depth) {
        Attach attach = Attach.read(object.config());
        if (attach == null || depth >= Attach.DEPTH) return object.position();
        DisplayObject carrier = store.get(attach.to());
        return carrier == null ? object.position() : attach.at(absolute(store, carrier, depth + 1), object.position());
    }

    private void skin(ConfigurationSection config, Map<String, String> skins) {
        SkinSource source = SkinSource.parse(config.getString("skin"));
        if (source == null || source.type() != SkinSource.Type.NAME && source.type() != SkinSource.Type.URL) return;
        String hash = SkinService.cacheName(source);
        Path file = plugin.getDataFolder().toPath().resolve("skins").resolve(hash + ".yml");
        if (!Files.isRegularFile(file)) return;
        YamlConfiguration cached = YamlConfiguration.loadConfiguration(file.toFile());
        if (cached.getString("value", "").isEmpty()) return;
        YamlConfiguration kept = new YamlConfiguration();
        kept.set("source", cached.getString("source"));
        kept.set("value", cached.getString("value"));
        kept.set("signature", cached.getString("signature"));
        skins.put(hash, kept.saveToString());
    }

    private void model(String name, Map<String, String> models) {
        if (name == null || !library.exists(name)) return;
        try {
            models.put(name, Files.readString(modelFile(name), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    private Path modelFile(String name) {
        return plugin.getDataFolder().toPath().resolve("models").resolve(name + ".json");
    }

    private Set<String> emoteKeys(ConfigurationSection root) {
        Set<String> keys = new HashSet<>();
        ConfigurationSection section = root.getConfigurationSection("emotes");
        if (section != null) section.getKeys(false).forEach(key -> keys.add(PackFile.emoteKey(key)));
        return keys;
    }

    private YamlConfiguration shippedEmotes() {
        try (InputStream stream = plugin.getResource(EMOTES)) {
            if (stream == null) return new YamlConfiguration();
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader);
            }
        } catch (IOException exception) {
            return new YamlConfiguration();
        }
    }

    private List<ConfigurationSection> emoteRoots() {
        return List.of(shippedEmotes(), serverEmotes());
    }

    private Map<String, ConfigurationSection> ownEmotes() {
        Set<String> shipped = emoteKeys(shippedEmotes());
        Map<String, ConfigurationSection> own = new LinkedHashMap<>();
        ConfigurationSection server = serverEmotes().getConfigurationSection("emotes");
        if (server == null) return own;
        for (String key : server.getKeys(false)) {
            String clean = PackFile.emoteKey(key);
            ConfigurationSection section = server.getConfigurationSection(key);
            if (section != null && !shipped.contains(clean)) own.put(clean, section);
        }
        return own;
    }

    private YamlConfiguration serverEmotes() {
        Path file = plugin.getDataFolder().toPath().resolve(EMOTES);
        return Files.isRegularFile(file) ? YamlConfiguration.loadConfiguration(file.toFile()) : new YamlConfiguration();
    }

    private String emotes(Set<String> used) {
        if (used.isEmpty()) return "";
        Map<String, ConfigurationSection> own = ownEmotes();
        YamlConfiguration yaml = new YamlConfiguration();
        for (String key : used) {
            ConfigurationSection section = own.get(key);
            if (section != null) yaml.set("emotes." + key, section);
        }
        return yaml.saveToString();
    }

    public void importPack(Player player, String raw, boolean original, Consumer<ObjectStore.Result> then) {
        String file = PackFile.fileName(raw);
        if (file == null) {
            messages.get().send(player, "pack.bad-name", "file", PackFile.shown(raw));
            if (then != null) then.accept(ObjectStore.Result.REJECTED);
            return;
        }
        Position target = PackFile.ahead(Position.of(player.getLocation()),
                plugin.getConfig().getDouble("packs.place-distance", 3.0D));
        float facing = player.getLocation().getYaw();
        service.apply(player, () -> place(player, file, target, original ? null : facing), then);
    }

    private PackFile.Pack load(CommandSender sender, String file) {
        Path path = folder().resolve(file + PackFile.SUFFIX);
        PackFile.Limits limits = limits();
        try {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                messages.get().send(sender, "pack.unknown", "file", file);
                return null;
            }
            if (Files.size(path) > limits.maxBytes()) throw new PackFile.Refused("pack.too-big", file);
            try (InputStream input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                return PackFile.read(input, limits, false);
            }
        } catch (PackFile.Refused refused) {
            messages.get().send(sender, refused.key(), "file", file, "detail", refused.detail());
        } catch (IOException exception) {
            messages.get().send(sender, "pack.damaged", "file", file, "detail",
                    PackFile.shown(String.valueOf(exception.getMessage())));
        }
        return null;
    }

    private ObjectStore.Result place(CommandSender sender, String file, Position target, Float facing) {
        PackFile.Pack pack = load(sender, file);
        if (pack == null) return ObjectStore.Result.REJECTED;
        ObjectStore store = service.store();
        float step = (float) plugin.getConfig().getDouble("packs.turn-step", 90.0D);
        float turn = facing == null ? 0.0F
                : PackFile.turn(facing, (float) pack.info().getDouble("origin.yaw"), step);
        Map<String, String> names = PackFile.renames(pack.objects().keySet(),
                name -> store.get(name) != null || store.broken(name), 48);
        Map<String, YamlConfiguration> configs = new LinkedHashMap<>();
        Set<String> groups = new TreeSet<>();
        for (Map.Entry<String, String> entry : pack.objects().entrySet()) {
            YamlConfiguration config = new YamlConfiguration();
            try {
                config.loadFromString(entry.getValue());
            } catch (InvalidConfigurationException exception) {
                messages.get().send(sender, "pack.damaged", "file", file, "detail", entry.getKey());
                return ObjectStore.Result.REJECTED;
            }
            configs.put(entry.getKey(), config);
            String group = Groups.of(config);
            if (!group.isEmpty()) groups.add(group);
        }
        SortedSet<String> existing = Groups.all(store.all());
        Map<String, String> regrouped = PackFile.renames(groups, existing::contains, Groups.MAX);

        List<String> created = new ArrayList<>();
        Map<String, String> remodeled;
        try {
            remodeled = models(pack.models(), created);
        } catch (PackFile.Refused refused) {
            messages.get().send(sender, refused.key(), "file", file, "detail", refused.detail());
            return ObjectStore.Result.REJECTED;
        }

        String emotesBefore = emoteText();
        List<String> added = mergeEmotes(pack.emotes());
        if (!added.isEmpty()) registerEmotes();

        Map<String, String> contents = new LinkedHashMap<>();
        Map<String, YamlConfiguration> placed = new LinkedHashMap<>();
        List<String> console = new ArrayList<>();
        for (Map.Entry<String, YamlConfiguration> entry : configs.entrySet()) {
            YamlConfiguration config = entry.getValue();
            String name = names.get(entry.getKey());
            PackFile.place(config, target, turn);
            config.set("id", UUID.randomUUID().toString());
            String to = config.getString("attach.to", "").trim().toLowerCase(java.util.Locale.ROOT);
            if (!to.isEmpty()) config.set("attach.to", names.getOrDefault(to, to));
            String group = Groups.of(config);
            if (!group.isEmpty()) Groups.set(config, regrouped.getOrDefault(group, group));
            String model = config.getString("model");
            if (model != null && remodeled.containsKey(model)) config.set("model", remodeled.get(model));
            if (PackFile.console(config)) console.add(name);
            contents.put(name, config.saveToString());
            placed.put(name, config);
        }
        for (YamlConfiguration config : placed.values()) {
            ValueCheck.Problem problem = ObjectService.fresh(service.check(), config, contents.keySet());
            if (problem != null) {
                created.forEach(this::forgetModel);
                restoreEmotes(emotesBefore, added);
                messages.get().send(sender, problem.message(),
                        "key", problem.key(), "value", problem.value(), "allowed", problem.allowed());
                return ObjectStore.Result.REJECTED;
            }
        }
        ObjectStore.Result result = store.putAll(ObjectService.source(sender), contents);
        if (result != ObjectStore.Result.OK) {
            created.forEach(this::forgetModel);
            restoreEmotes(emotesBefore, added);
            return result;
        }
        if (!added.isEmpty()) {
            messages.get().send(sender, "pack.emotes", "count", String.valueOf(added.size()),
                    "names", String.join(", ", added));
            Bukkit.getGlobalRegionScheduler().run(plugin, task -> reload.run());
        }

        seedSkins(pack.skins());
        messages.get().send(sender, "pack.imported", "file", file, "count", String.valueOf(contents.size()));
        names.forEach((from, to) -> {
            if (!from.equals(to)) messages.get().send(sender, "pack.renamed", "from", from, "to", to);
        });
        regrouped.forEach((from, to) -> {
            if (!from.equals(to)) messages.get().send(sender, "pack.regrouped", "from", from, "to", to);
        });
        remodeled.forEach((from, to) -> {
            if (!from.equals(to)) messages.get().send(sender, "pack.remodeled", "from", from, "to", to);
        });
        if (!console.isEmpty()) messages.get().send(sender, "pack.console", "names", String.join(", ", console));
        return ObjectStore.Result.OK;
    }

    private Map<String, String> models(Map<String, String> models, List<String> created) throws PackFile.Refused {
        Map<String, String> renamed = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : models.entrySet()) {
            String name = entry.getKey();
            String json = entry.getValue();
            try {
                if (library.parse(json, MODEL_TAG) == null) throw new IllegalArgumentException(name);
            } catch (RuntimeException exception) {
                created.forEach(this::forgetModel);
                throw new PackFile.Refused("pack.damaged", "models/" + name + ".json");
            }
            try {
                if (library.exists(name) && Files.readString(modelFile(name), StandardCharsets.UTF_8).equals(json)) {
                    renamed.put(name, name);
                    continue;
                }
                String saved = library.save(name, json);
                created.add(saved);
                renamed.put(name, saved);
            } catch (IOException exception) {
                created.forEach(this::forgetModel);
                throw new PackFile.Refused("pack.failed", "models/" + name + ".json");
            }
        }
        return renamed;
    }

    private void forgetModel(String name) {
        try {
            Files.deleteIfExists(modelFile(name));
        } catch (IOException ignored) {
        }
    }

    private void seedSkins(Map<String, String> skins) {
        Path folder = plugin.getDataFolder().toPath().resolve("skins");
        for (Map.Entry<String, String> entry : skins.entrySet()) {
            YamlConfiguration cached = YamlConfiguration.loadConfiguration(new java.io.StringReader(entry.getValue()));
            SkinSource source = SkinSource.parse(cached.getString("source"));
            String value = cached.getString("value", "");
            if (source == null || value.isEmpty() || !SkinService.cacheName(source).equals(entry.getKey())) continue;
            Path file = folder.resolve(entry.getKey() + ".yml");
            if (Files.exists(file)) continue;
            YamlConfiguration kept = new YamlConfiguration();
            kept.set("source", cached.getString("source"));
            kept.set("value", value);
            kept.set("signature", cached.getString("signature"));
            kept.set("fetched", System.currentTimeMillis());
            try {
                Files.createDirectories(folder);
                Files.writeString(file, kept.saveToString(), StandardCharsets.UTF_8);
            } catch (IOException ignored) {
            }
        }
    }

    private void registerEmotes() {
        EmoteLibrary emotes = EmoteLibrary.read(emoteRoots());
        Emote.register(emotes.fallbacks(), emotes.loops());
    }

    private String emoteText() {
        Path file = plugin.getDataFolder().toPath().resolve(EMOTES);
        try {
            return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
        } catch (IOException exception) {
            return null;
        }
    }

    private void restoreEmotes(String before, List<String> added) {
        if (added.isEmpty()) return;
        Path file = plugin.getDataFolder().toPath().resolve(EMOTES);
        try {
            PackFile.restore(file, before);
        } catch (IOException exception) {
            return;
        }
        registerEmotes();
    }

    private List<String> mergeEmotes(String raw) {
        List<String> added = new ArrayList<>();
        if (raw.isEmpty()) return added;
        ConfigurationSection incoming = YamlConfiguration.loadConfiguration(new java.io.StringReader(raw))
                .getConfigurationSection("emotes");
        if (incoming == null) return added;
        Path file = plugin.getDataFolder().toPath().resolve(EMOTES);
        YamlConfiguration server = serverEmotes();
        Set<String> known = emoteKeys(server);
        known.addAll(emoteKeys(shippedEmotes()));
        YamlConfiguration block = new YamlConfiguration();
        for (String key : incoming.getKeys(false)) {
            String clean = PackFile.emoteKey(key);
            ConfigurationSection section = incoming.getConfigurationSection(key);
            if (section == null || !PackFile.emoteName(clean) || !known.add(clean)) continue;
            block.set("emotes." + clean, section);
            server.set("emotes." + clean, section);
            added.add(clean);
        }
        if (added.isEmpty()) return added;
        try {
            Files.createDirectories(file.getParent());
            String text = Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
            String merged = PackFile.insertEmotes(text, block.saveToString());
            if (merged == null) server.save(file.toFile());
            else Files.writeString(file, merged, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            added.clear();
        }
        return added;
    }

    public void list(CommandSender sender) {
        service.run(() -> {
            List<String> files = files();
            if (files.isEmpty()) {
                messages.get().send(sender, "pack.none");
                return;
            }
            messages.get().send(sender, "pack.header", "count", String.valueOf(files.size()));
            PackFile.Limits limits = limits();
            for (String file : files) {
                Path path = folder().resolve(file + PackFile.SUFFIX);
                try (InputStream input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                    YamlConfiguration info = PackFile.read(input, limits, true).info();
                    messages.get().send(sender, "pack.entry", "file", file,
                            "count", String.valueOf(info.getStringList("objects").size()),
                            "size", String.valueOf(Math.max(1L, Files.size(path) / KILOBYTE)));
                } catch (IOException exception) {
                    messages.get().send(sender, "pack.entry-damaged", "file", file);
                }
            }
        });
    }
}
