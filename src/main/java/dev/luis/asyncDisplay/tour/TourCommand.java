package dev.luis.asyncDisplay.tour;

import dev.luis.asyncDisplay.config.Messages;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

public final class TourCommand extends Command {

    private final JavaPlugin plugin;
    private final TourManager tours;
    private final Supplier<Messages> messages;

    public TourCommand(JavaPlugin plugin, TourManager tours, Supplier<Messages> messages) {
        super("tour", messages.get().raw("tour.command.description"), "/tour [skip]", List.of());
        this.plugin = plugin;
        this.tours = tours;
        this.messages = messages;
        setPermission(TourManager.PERMISSION);
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        Messages texts = messages.get();
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("start") || sub.equals("reset")) {
            admin(sender, sub, args, texts);
            return true;
        }
        if (!sender.hasPermission(TourManager.PERMISSION)) {
            texts.send(sender, "no-permission");
            return true;
        }
        if (!(sender instanceof Player player)) {
            texts.send(sender, "players-only");
            return true;
        }
        if (sub.equals("skip")) {
            if (!tours.skip(player)) texts.send(sender, "tour.not-running");
            return true;
        }
        report(sender, tours.start(player, 0, false), player.getName());
        return true;
    }

    private void admin(CommandSender sender, String sub, String[] args, Messages texts) {
        if (!sender.hasPermission(TourManager.ADMIN)) {
            texts.send(sender, "no-permission");
            return;
        }
        Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
        if (target == null) {
            if (args.length > 1) texts.send(sender, "tour.unknown-player", "player", args[1]);
            else texts.send(sender, "tour.usage", "sub", sub);
            return;
        }
        if (sub.equals("reset")) {
            tours.seen().forget(target.getUniqueId());
            texts.send(sender, "tour.reset", "player", target.getName());
            return;
        }
        target.getScheduler().run(plugin, task -> report(sender, tours.start(target, 0, true), target.getName()), null);
    }

    private void report(CommandSender sender, TourManager.Start result, String name) {
        Messages texts = messages.get();
        if (result == TourManager.Start.OK) {
            if (!sender.getName().equals(name)) texts.send(sender, "tour.started-for", "player", name);
            return;
        }
        if (result == TourManager.Start.BEDROCK) return;
        texts.send(sender, "tour.start-" + result.name().toLowerCase(Locale.ROOT));
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.add("skip");
            if (sender.hasPermission(TourManager.ADMIN)) options.addAll(List.of("start", "reset"));
        } else if (args.length == 2 && sender.hasPermission(TourManager.ADMIN)) {
            options.addAll(tours.names());
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
