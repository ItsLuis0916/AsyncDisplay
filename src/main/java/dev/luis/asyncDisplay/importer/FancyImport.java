package dev.luis.asyncDisplay.importer;

import dev.luis.asyncDisplay.Main;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FancyImport {

    private final Main plugin;
    private final ImportHistory history;

    public FancyImport(Main plugin) {
        this.plugin = plugin;
        this.history = new ImportHistory(plugin.getDataFolder().toPath());
    }

    public void run(CommandSender sender, boolean dry) {
        guarded(sender, () -> importAll(sender, dry));
    }

    public void undo(CommandSender sender) {
        guarded(sender, () -> {
            ImportHistory.Undone undone = history.undo();
            if (undone == null) {
                plugin.service().undo(sender, null);
                return;
            }
            plugin.service().store().scan();
            plugin.messages().send(sender, "import.undone", "count", String.valueOf(undone.removed().size()));
            undone.kept().forEach(name -> plugin.messages().send(sender, "import.kept", "name", name));
        });
    }

    private interface Step {
        void run() throws IOException;
    }

    private void guarded(CommandSender sender, Step step) {
        plugin.service().run(() -> {
            try {
                step.run();
            } catch (IOException | RuntimeException exception) {
                plugin.messages().send(sender, "import.failed", "reason", escape(String.valueOf(exception.getMessage())));
                plugin.getLogger().warning(String.valueOf(exception));
            }
        });
    }

    private void importAll(CommandSender sender, boolean dry) throws IOException {
        ObjectStore store = plugin.service().store();
        plugin.service().announce(store.scan());

        Path data = plugin.getDataFolder().toPath();
        FancyReader.Plan plan = FancyReader.read(options(data), check(),
                name -> store.get(name) != null || Files.exists(data.resolve("objects").resolve(name + ".yml")));
        if (plan.files() == 0 && plan.notes().isEmpty()) {
            plugin.messages().send(sender, "import.none");
            return;
        }

        if (!dry && !plan.objects().isEmpty()) {
            seed(data.resolve("skins"), plan.skins());
            Map<String, String> contents = new LinkedHashMap<>();
            plan.objects().forEach(object -> contents.put(object.name(), object.config().saveToString()));
            history.add(contents);
            store.scan();
        }
        report(sender, plan, dry);
    }

    private FancyReader.Options options(Path data) {
        FileConfiguration config = plugin.getConfig();
        Path plugins = data.toAbsolutePath().getParent();
        return new FancyReader.Options(
                plugins.resolve(config.getString("import.folders.npcs")),
                plugins.resolve(config.getString("import.folders.holograms")),
                plugins.resolve(config.getString("import.folders.animations")),
                config.getString("import.suffix"),
                config.getDouble("import.look-radius"),
                config.getDouble("import.linked-offset-y"),
                config.getString("import.background-alpha"),
                !config.getString("npc.skin.mineskin-key", "").isBlank(),
                config.getString("import.skin-url"));
    }

    private ValueCheck check() {
        try (Reader reader = new InputStreamReader(plugin.getResource("schema.yml"), StandardCharsets.UTF_8)) {
            ConfigurationSection limits = plugin.getConfig().getConfigurationSection("limits");
            return new ValueCheck(YamlConfiguration.loadConfiguration(reader), limits,
                    raw -> !HologramEngine.item(raw).isEmpty(), FancyImport::blockData, raw -> false,
                    raw -> HologramEngine.entity(raw) != null, raw -> true, true);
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

    static void seed(Path folder, Map<String, FancyReader.Skin> skins) throws IOException {
        for (Map.Entry<String, FancyReader.Skin> entry : skins.entrySet()) {
            Path file = folder.resolve(hash(entry.getKey()) + ".yml");
            if (Files.exists(file)) continue;
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("source", entry.getValue().source());
            yaml.set("value", entry.getValue().texture().value());
            yaml.set("signature", entry.getValue().texture().signature());
            yaml.set("fetched", System.currentTimeMillis());
            Files.createDirectories(folder);
            Files.writeString(file, yaml.saveToString(), StandardCharsets.UTF_8);
        }
    }

    private static String hash(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8)), 0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void report(CommandSender sender, FancyReader.Plan plan, boolean dry) {
        Messages messages = plugin.messages();
        String[] counts = {
                "npcs", String.valueOf(plan.count(ObjectType.NPC)),
                "holograms", String.valueOf(plan.count(ObjectType.HOLOGRAM)),
                "animations", String.valueOf(plan.animations()),
                "notes", String.valueOf(plan.notes().size())};
        String summary = dry ? "import.dry" : "import.done";
        messages.send(sender, summary, counts);
        boolean player = sender instanceof Player;
        if (player) log(summary, counts);

        int shown = player ? plugin.getConfig().getInt("import.chat-lines") : plan.notes().size();
        for (int index = 0; index < plan.notes().size(); index++) {
            FancyReader.Note note = plan.notes().get(index);
            String reason = Messages.fill(messages.raw("import.reason." + note.reason()),
                    "value", escape(note.value()));
            String[] line = {"source", escape(note.source()), "reason", reason};
            if (index < shown) messages.send(sender, "import.note", line);
            if (player) log("import.note", line);
        }
        if (plan.notes().size() > shown) {
            messages.send(sender, "import.more", "count", String.valueOf(plan.notes().size() - shown));
        }
        if (!dry && !plan.objects().isEmpty()) messages.send(sender, "import.remove-fancy");
    }

    private void log(String key, String... replacements) {
        Messages messages = plugin.messages();
        String line = messages.raw(key).replace("{prefix}", "");
        plugin.getLogger().info(TextFormat.plain(Messages.fill(line, replacements)));
    }

    private static String escape(String value) {
        return value.replace("<", "\\<");
    }
}
