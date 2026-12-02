package dev.luis.asyncDisplay.command;

import dev.luis.asyncDisplay.Main;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.Wand;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.YamlPaths;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class DisplayCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of("create", "edit", "list", "delete", "clone", "movehere",
            "tp", "grab", "set", "play", "import", "capture", "wand", "undo", "reload", "debug");
    private static final List<String> NAMED = List.of("edit", "delete", "clone", "movehere", "tp", "grab", "set", "play");
    private static final List<String> CONTENTS = List.of("text", "item", "block");
    private static final Pattern LITERAL = Pattern.compile("-?\\d+(\\.\\d+)?|true|false|[\\[{].*");

    private final Main plugin;

    public DisplayCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Messages messages = plugin.messages();
        ObjectService service = plugin.service();
        Dialogs dialogs = plugin.dialogs();
        Wand wand = plugin.wand();
        Player player = sender instanceof Player self ? self : null;

        if (args.length == 0) {
            if (player != null) dialogs.list(player, 0);
            else messages.send(sender, "help");
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        String name = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : null;

        if (NAMED.contains(sub)) {
            if (name == null) {
                messages.send(sender, "help");
                return true;
            }
            if (service.store().get(name) == null) {
                messages.send(sender, service.store().broken(name) ? ObjectService.conflictKey(true) : "object.unknown",
                        "name", name);
                return true;
            }
        }

        boolean needsPlayer = List.of("create", "edit", "movehere", "tp", "grab", "wand", "import", "capture").contains(sub);
        if (needsPlayer && player == null) {
            messages.send(sender, "players-only");
            return true;
        }

        switch (sub) {
            case "create" -> {
                if (name == null) {
                    dialogs.create(player);
                    return true;
                }
                String content = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "text";
                if (!CONTENTS.contains(content)) {
                    messages.send(sender, "help");
                    return true;
                }
                service.create(sender, name, content.toUpperCase(Locale.ROOT), dialogs.inFront(player), null);
            }
            case "edit" -> dialogs.open(player, name);
            case "list" -> list(sender);
            case "delete" -> service.delete(sender, name, null);
            case "clone" -> {
                String target = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : service.freeName(name);
                service.duplicate(sender, name, target, player == null ? null : dialogs.inFront(player), null);
            }
            case "movehere" -> {
                Position position = dialogs.inFront(player);
                service.edit(sender, name, position::write, result -> saved(result, sender, name));
            }
            case "tp" -> dialogs.teleport(player, name);
            case "grab" -> wand.grab(player, name);
            case "set" -> set(sender, name, args);
            case "play" -> {
                if (!plugin.engine().skip(name)) messages.send(sender, "object.not-animated", "name", name);
            }
            case "import" -> {
                if (args.length < 2) {
                    messages.send(sender, "help");
                    return true;
                }
                plugin.modelImport().run(player, args[1], args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : null);
            }
            case "capture" -> {
                Double radius = args.length > 1 ? Dialogs.number(args[1]) : null;
                if (args.length > 1 && radius == null) {
                    messages.send(sender, "object.bad-number", "value", args[1]);
                    return true;
                }
                plugin.capture().around(player, radius, args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : null);
            }
            case "wand" -> wand.give(player);
            case "undo" -> service.undo(sender, null);
            case "reload" -> {
                plugin.reload();
                plugin.messages().send(sender, "reloaded");
            }
            case "debug" -> debug(sender);
            default -> messages.send(sender, "help");
        }
        return true;
    }

    private void list(CommandSender sender) {
        List<DisplayObject> objects = plugin.service().store().all().stream()
                .sorted(java.util.Comparator.comparing(DisplayObject::name))
                .toList();
        plugin.messages().send(sender, "list.header", "count", String.valueOf(objects.size()));
        for (DisplayObject object : objects) {
            Position at = object.position();
            plugin.messages().send(sender, "list.entry",
                    "name", object.name(),
                    "world", at.world(),
                    "x", String.valueOf(Math.round(at.x())),
                    "y", String.valueOf(Math.round(at.y())),
                    "z", String.valueOf(Math.round(at.z())));
        }
    }

    private void set(CommandSender sender, String name, String[] args) {
        if (args.length < 3 || args[2].startsWith(".") || args[2].equals("type") || args[2].equals("id")) {
            plugin.messages().send(sender, "help");
            return;
        }
        String path = args[2];
        String raw = args.length > 3 ? String.join(" ", Arrays.copyOfRange(args, 3, args.length)) : null;
        Object value = raw == null ? null : value(raw);
        plugin.service().edit(sender, name, config -> {
            boolean lines = path.equals("text") || path.equals("bedrock.text") || YamlPaths.get(config, path) instanceof List<?>;
            Object stored = lines && value != null && !(value instanceof List<?>) ? List.of(String.valueOf(value)) : value;
            if (!YamlPaths.set(config, path, stored)) throw new IllegalArgumentException(path);
        }, result -> saved(result, sender, name));
    }

    private void saved(ObjectStore.Result result, CommandSender sender, String name) {
        if (result == ObjectStore.Result.OK) plugin.messages().send(sender, "object.saved", "name", name);
    }

    private static Object value(String raw) {
        if (!LITERAL.matcher(raw).matches()) return raw;
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString("v: " + raw);
        } catch (InvalidConfigurationException exception) {
            return raw;
        }
        Object value = yaml.get("v");
        return value == null ? raw : value;
    }

    private void debug(CommandSender sender) {
        HologramEngine.Stats stats = plugin.engine().stats();
        plugin.messages().send(sender, "debug",
                "objects", String.valueOf(stats.objects()),
                "rendered", String.valueOf(stats.rendered()),
                "viewers", String.valueOf(stats.viewers()),
                "entities", String.valueOf(stats.entities()),
                "micros", String.valueOf(stats.tickMicros()),
                "undo", String.valueOf(plugin.service().store().undoSize()));
        HologramEngine.ModelStats models = plugin.engine().modelStats();
        plugin.messages().send(sender, "debug-models",
                "models", String.valueOf(models.models()),
                "viewers", String.valueOf(models.viewers()),
                "parts", String.valueOf(models.parts()),
                "packets", String.valueOf(models.packets()),
                "micros", String.valueOf(models.tickMicros()));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(SUBCOMMANDS);
        } else if (args.length == 2 && NAMED.contains(args[0].toLowerCase(Locale.ROOT))) {
            plugin.service().store().all().forEach(object -> options.add(object.name()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("create")) {
            options.addAll(CONTENTS);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            DisplayObject object = plugin.service().store().get(args[1]);
            if (object != null) options.addAll(object.config().getKeys(true));
            options.addAll(plugin.messages().yaml().getStringList("set-keys"));
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().distinct().filter(option -> option.startsWith(prefix)).sorted().toList();
    }
}
