package dev.luis.asyncDisplay.command;

import dev.luis.asyncDisplay.Main;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

public final class TypeCommand extends Command {

    private static final String CREATE = "create";

    private final Main plugin;
    private final ObjectType type;

    public TypeCommand(Main plugin, String label, ObjectType type, String description) {
        super(label, description, "/" + label + " [name]", List.of());
        this.plugin = plugin;
        this.type = type;
        setPermission(ObjectService.PERMISSION);
    }

    public static boolean sync(CommandMap map, String prefix, String label, boolean wanted, Supplier<Command> make) {
        Map<String, Command> known = map.getKnownCommands();
        String own = prefix + ":" + label;
        if (wanted == known.get(own) instanceof TypeCommand) return false;
        if (wanted) {
            map.register(prefix, make.get());
            return true;
        }
        for (String key : List.of(label, own)) {
            if (known.get(key) instanceof TypeCommand) known.remove(key);
        }
        return true;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission(ObjectService.PERMISSION)) {
            plugin.messages().send(sender, "no-permission");
            return true;
        }
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "players-only");
            return true;
        }
        if (args.length == 0) {
            plugin.dialogs().browse(player, type);
            return true;
        }
        if (type == ObjectType.NPC && args[0].equalsIgnoreCase(CREATE)) {
            if (args.length > 1) {
                plugin.service().createNpc(sender, args[1].toLowerCase(Locale.ROOT), null,
                        plugin.dialogs().inFront(player), null);
            } else {
                plugin.dialogs().create(player);
            }
            return true;
        }
        String name = args[0].toLowerCase(Locale.ROOT);
        DisplayObject object = plugin.service().store().get(name);
        if (object == null || object.type() != type) {
            plugin.messages().send(sender, "type-command.unknown", "name", name,
                    "type", plugin.messages().raw("type-command.type." + type.name().toLowerCase(Locale.ROOT)));
            return true;
        }
        plugin.dialogs().open(player, name);
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        if (args.length != 1 || !sender.hasPermission(ObjectService.PERMISSION)) return List.of();
        List<String> names = names(plugin.service().store().all(), type, args[0]);
        if (type == ObjectType.NPC && CREATE.startsWith(args[0].toLowerCase(Locale.ROOT))) {
            List<String> all = new ArrayList<>(names);
            all.add(0, CREATE);
            return all;
        }
        return names;
    }

    static List<String> names(Iterable<DisplayObject> objects, ObjectType type, String typed) {
        String prefix = typed.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (DisplayObject object : objects) {
            if (object.type() == type && object.name().startsWith(prefix)) result.add(object.name());
        }
        result.sort(null);
        return result;
    }
}
