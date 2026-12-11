package dev.luis.asyncDisplay.command;

import dev.luis.asyncDisplay.Main;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.render.ClientCost;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class CostCommand {

    private record Line(ClientCost.Tally tally, double cost) {
    }

    private final Main plugin;

    CostCommand(Main plugin) {
        this.plugin = plugin;
    }

    void cost(CommandSender sender, String[] args) {
        Messages messages = plugin.messages();
        Player target = sender instanceof Player self ? self : null;
        double radius = plugin.getConfig().getDouble("debug.cost.radius", 48.0D);
        int next = 2;
        if (args.length > next && Dialogs.number(args[next]) == null) {
            target = Bukkit.getPlayerExact(args[next]);
            if (target == null) {
                messages.send(sender, "cost.offline", "player", args[next]);
                return;
            }
            next++;
        }
        if (args.length > next) {
            Double wanted = Dialogs.number(args[next]);
            if (wanted == null || !(wanted > 0.0D) || wanted.isInfinite()) {
                messages.send(sender, "object.bad-number", "value", args[next]);
                return;
            }
            radius = wanted;
        }
        if (target == null) {
            messages.send(sender, "cost.usage");
            return;
        }
        report(sender, target, radius);
    }

    private void report(CommandSender sender, Player target, double radius) {
        Messages messages = plugin.messages();
        ClientCost.Weights weights = weights(plugin.getConfig());
        Location at = target.getLocation();
        String world = target.getWorld().getName();
        List<Line> lines = new ArrayList<>();
        for (ClientCost.Tally tally : ClientCost.tally(target.getUniqueId())) {
            Position position = position(tally.name());
            if (position == null || !position.world().equals(world)) continue;
            double dx = position.x() - at.getX();
            double dy = position.y() - at.getY();
            double dz = position.z() - at.getZ();
            if (dx * dx + dy * dy + dz * dz > radius * radius) continue;
            lines.add(new Line(tally, weights.cost(tally)));
        }
        lines.sort(Comparator.comparingDouble(Line::cost).reversed().thenComparing(line -> line.tally().name()));
        Set<String> hidden = ClientCost.hidden(target.getUniqueId());
        String shownRadius = number(radius, 0);
        if (lines.isEmpty()) {
            messages.send(sender, "cost.none", "player", target.getName(), "radius", shownRadius);
        } else {
            messages.send(sender, "cost.header", "player", target.getName(), "radius", shownRadius);
        }
        int limit = Math.max(1, plugin.getConfig().getInt("debug.cost.lines", 10));
        double cost = 0.0D;
        double updates = 0.0D;
        int entities = 0;
        int glyphs = 0;
        for (int i = 0; i < lines.size(); i++) {
            ClientCost.Tally tally = lines.get(i).tally();
            cost += lines.get(i).cost();
            updates += tally.updates();
            entities += tally.total();
            glyphs += tally.glyphs();
            if (i >= limit) continue;
            messages.send(sender, "cost.line",
                    "rank", String.valueOf(i + 1),
                    "name", tally.name(),
                    "cost", number(lines.get(i).cost(), 1),
                    "text", String.valueOf(tally.count(ClientCost.Kind.TEXT)),
                    "item", String.valueOf(tally.count(ClientCost.Kind.ITEM)),
                    "block", String.valueOf(tally.count(ClientCost.Kind.BLOCK)),
                    "interaction", String.valueOf(tally.count(ClientCost.Kind.INTERACTION)),
                    "rig", String.valueOf(tally.count(ClientCost.Kind.RIG)),
                    "entity", String.valueOf(tally.count(ClientCost.Kind.ENTITY)),
                    "glyphs", String.valueOf(tally.glyphs()),
                    "updates", number(tally.updates(), 1),
                    "effects", tally.effects() == 0 ? ""
                            : Messages.fill(messages.raw("cost.effects"), "count", String.valueOf(tally.effects())),
                    "reaction", tally.reaction() ? messages.raw("cost.reaction") : "");
        }
        if (!lines.isEmpty()) {
            messages.send(sender, "cost.total",
                    "cost", number(cost, 1),
                    "count", String.valueOf(lines.size()),
                    "entities", String.valueOf(entities),
                    "glyphs", String.valueOf(glyphs),
                    "updates", number(updates, 1));
        }
        if (!hidden.isEmpty()) {
            messages.send(sender, "cost.hidden", "player", target.getName(), "list", listed(hidden));
        }
    }

    private Position position(String name) {
        Position live = plugin.engine().position(name);
        if (live != null) return live;
        DisplayObject object = plugin.service().store().get(name);
        return object == null ? null : object.position();
    }

    void visibility(CommandSender sender, String[] args, boolean hide) {
        Messages messages = plugin.messages();
        if (!(sender instanceof Player player)) {
            messages.send(sender, "players-only");
            return;
        }
        Set<String> hidden = new LinkedHashSet<>(ClientCost.hidden(player.getUniqueId()));
        String wanted = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : null;
        if (hide && wanted == null) {
            if (hidden.isEmpty()) messages.send(sender, "hide.nothing");
            else messages.send(sender, "hide.list", "list", listed(hidden));
            return;
        }
        if (hide) {
            if (!ClientCost.GROUPS.contains(wanted) && plugin.service().store().get(wanted) == null) {
                messages.send(sender, "object.unknown", "name", wanted);
                return;
            }
            hidden.add(wanted);
        } else if (wanted == null || wanted.equals(ClientCost.ALL)) {
            if (hidden.isEmpty()) {
                messages.send(sender, "hide.nothing");
                return;
            }
            hidden.clear();
        } else if (!hidden.remove(wanted)) {
            messages.send(sender, "hide.not-hidden", "name", wanted);
            return;
        }
        ClientCost.hide(player.getUniqueId(), hidden);
        plugin.refresh(player);
        if (hidden.isEmpty()) messages.send(sender, "hide.all-shown");
        else messages.send(sender, "hide.list", "list", listed(hidden));
    }

    private static String listed(Set<String> hidden) {
        return String.join(", ", hidden.stream().sorted().toList());
    }

    static ClientCost.Weights weights(FileConfiguration config) {
        Map<ClientCost.Kind, Double> entities = new EnumMap<>(ClientCost.Kind.class);
        for (ClientCost.Kind kind : ClientCost.Kind.values()) {
            entities.put(kind, config.getDouble("debug.cost.weights." + kind.name().toLowerCase(Locale.ROOT), 1.0D));
        }
        return new ClientCost.Weights(entities, config.getDouble("debug.cost.weights.glyph", 0.05D),
                config.getDouble("debug.cost.weights.update", 0.5D));
    }

    private static String number(double value, int digits) {
        return String.format(Locale.ROOT, "%." + digits + "f", value);
    }
}
