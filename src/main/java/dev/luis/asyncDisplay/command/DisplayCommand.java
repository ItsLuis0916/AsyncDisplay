package dev.luis.asyncDisplay.command;

import dev.luis.asyncDisplay.render.PacketDisplay;
import dev.luis.asyncDisplay.Main;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.YamlMerge;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.dialog.ObjectList;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.importer.FancyImport;
import dev.luis.asyncDisplay.life.LifeEngine;
import dev.luis.asyncDisplay.life.Templates;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.EmoteSupport;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.GroupSchedule;
import dev.luis.asyncDisplay.object.GroupVisibility;
import dev.luis.asyncDisplay.object.Groups;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import dev.luis.asyncDisplay.object.ObjectType;
import org.bukkit.Bukkit;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.render.Perf;
import dev.luis.asyncDisplay.seat.SeatBlocks;
import dev.luis.asyncDisplay.seat.SeatManager;
import dev.luis.asyncDisplay.seat.Seats;
import dev.luis.asyncDisplay.stats.ObjectStats;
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
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class DisplayCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of("create", "edit", "list", "delete", "clone", "movehere",
            "tp", "center", "grab", "set", "play", "path", "emote", "template", "seat", "import", "capture", "editor", "undo", "reload", "debug", "copy", "group", "select", "search", "stats", "group-visible", "pack");
    private static final List<String> NAMED =
            List.of("edit", "delete", "clone", "movehere", "tp", "center", "grab", "set", "play", "path", "emote",
                    "group");
    private static final List<String> CONTENTS = List.of("text", "item", "block", "image", "npc", "menu");
    private static final List<String> COPY_PARTS = List.of("reactions", "style", "all");
    private static final List<String> PATH_ACTIONS = List.of("add", "remove", "clear", "record");
    private static final List<String> TEMPLATE_ACTIONS = List.of("list", "save", "apply", "delete");
    private static final List<String> SEAT_ACTIONS = List.of("add", "remove", "sit", "stand");
    private static final List<String> GROUP_VISIBLE_ACTIONS = List.of("on", "off", "schedule");
    private static final List<String> SCHEDULE_PARTS = List.of("dates", "days", "time", "clear");
    private static final List<String> PACK_ACTIONS = List.of("export", "import", "list");
    private static final List<String> PACK_MODES = List.of("here", "original");
    private static final String SELECTION = "selection";
    private static final List<String> LINE_KEYS =
            List.of("text", "bedrock.text", "name", "actions.left", "actions.right", "path.points",
                    "animation.frames");
    private static final Pattern LITERAL = Pattern.compile("-?\\d+(\\.\\d+)?|true|false|[\\[{].*");

    private final Main plugin;
    private final FancyImport fancy;

    public DisplayCommand(Main plugin) {
        this.plugin = plugin;
        this.fancy = new FancyImport(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        dispatch(sender, args);
        if (!(sender instanceof Player)) {
            plugin.service().await(plugin.getConfig().getLong("commands.console-wait-millis", 1500L));
        }
        return true;
    }

    private void dispatch(CommandSender sender, String[] args) {
        Messages messages = plugin.messages();
        ObjectService service = plugin.service();
        Dialogs dialogs = plugin.dialogs();
        EditorMode editor = plugin.editor();
        Player player = sender instanceof Player self ? self : null;

        if (args.length == 0) {
            if (player != null) dialogs.open(player, null);
            else help(sender);
            return;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean editHere = sub.equals("edit") && args.length == 1 && player != null;
        String name = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : editHere ? closest(player) : null;
        if (editHere && name == null) {
            messages.send(sender, "object.edit-none");
            return;
        }

        if (NAMED.contains(sub)) {
            if (name == null) {
                help(sender);
                return;
            }
            if (service.store().get(name) == null) {
                messages.send(sender, service.store().broken(name) ? ObjectService.conflictKey(true) : "object.unknown",
                        "name", name);
                return;
            }
        }

        boolean needsPlayer = List.of("create", "edit", "movehere", "tp", "grab", "editor", "import", "capture",
                "select").contains(sub);
        if (sub.equals("import") && "fancy".equals(name)) {
            fancy.run(sender, args.length > 2 && args[2].equalsIgnoreCase("--dry"));
            return;
        }
        if (needsPlayer && player == null) {
            messages.send(sender, "players-only");
            return;
        }

        switch (sub) {
            case "create" -> {
                if (name == null) {
                    dialogs.create(player);
                    return;
                }
                String content = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "text";
                if (!CONTENTS.contains(content)) {
                    help(sender);
                    return;
                }
                if (content.equals("npc")) {
                    String entity = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : null;
                    service.createNpc(sender, name, entity, dialogs.inFront(player), null);
                } else if (content.equals("menu")) {
                    service.createMenu(sender, name, dialogs.inFront(player), null);
                } else {
                    service.create(sender, name, content.toUpperCase(Locale.ROOT), dialogs.inFront(player), null);
                }
            }
            case "copy" -> copy(sender, args);
            case "group" -> group(sender, name, args);
            case "select" -> select(player, name);
            case "stats" -> stats(sender, name);
            case "group-visible" -> groupVisible(sender, player, args);
            case "pack" -> pack(sender, player, args);
            case "path" -> path(sender, name, args);
            case "template" -> template(sender, args);
            case "seat" -> seat(sender, player, args);
            case "emote" -> emote(sender, name, args);
            case "edit" -> dialogs.open(player, name);
            case "list" -> list(sender, args);
            case "search" -> {
                String[] query = new String[args.length + 1];
                query[0] = "list";
                query[1] = "all";
                System.arraycopy(args, 1, query, 2, args.length - 1);
                list(sender, query);
            }
            case "delete" -> service.delete(sender, name, null);
            case "clone" -> {
                String target = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : service.freeName(name);
                service.duplicate(sender, name, target, player == null ? null : dialogs.inFront(player), null);
            }
            case "movehere" -> service.landing(service.store().get(name), dialogs.inFront(player),
                    position -> service.edit(sender, name, config -> plugin.engine().place(config, position),
                            result -> saved(result, sender, name)));
            case "tp" -> dialogs.teleport(player, name);
            case "center" -> dialogs.center(sender, name, result -> {
                if (result == ObjectStore.Result.OK) messages.send(sender, "object.centered", "name", name);
            });
            case "grab" -> editor.grab(player, name);
            case "set" -> set(sender, name, args);
            case "play" -> {
                if (!plugin.engine().skip(name)) messages.send(sender, "object.not-animated", "name", name);
            }
            case "import" -> {
                if (args.length < 2) {
                    help(sender);
                    return;
                }
                plugin.modelImport().run(player, args[1], args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : null);
            }
            case "capture" -> {
                Double radius = args.length > 1 ? Dialogs.number(args[1]) : null;
                if (args.length > 1 && radius == null) {
                    messages.send(sender, "object.bad-number", "value", args[1]);
                    return;
                }
                plugin.capture().around(player, radius, args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : null);
            }
            case "editor" -> editor.toggle(player);
            case "undo" -> service.undo(sender, null);
            case "reload" -> {
                Map<String, YamlMerge.Broken> broken = plugin.reload();
                plugin.messages().send(sender, "reloaded");
                broken.forEach((file, error) -> plugin.messages().send(sender, Main.brokenKey("yml.", error),
                        Main.brokenValues(file, error)));
            }
            case "debug" -> {
                if ("perf".equals(name)) perf(sender, args.length > 2 ? args[2] : null, args.length > 3);
                else debug(sender);
            }
            default -> help(sender);
        }
    }

    private void help(CommandSender sender) {
        plugin.messages().send(sender, "help");
        plugin.messages().send(sender, "help-center");
        plugin.messages().send(sender, "help-npc");
        plugin.messages().send(sender, "help-template");
        plugin.messages().send(sender, "help-seat");
        plugin.messages().send(sender, "help-pack");
    }

    private void seat(CommandSender sender, Player player, String[] args) {
        Messages messages = plugin.messages();
        SeatManager seats = plugin.seats();
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (action) {
            case "add", "remove" -> {
                if (player == null) messages.send(sender, "players-only");
                else seatBlock(player, action.equals("add"), Arrays.copyOfRange(args, 2, args.length));
            }
            case "sit" -> {
                Player target = args.length > 3 ? Bukkit.getPlayerExact(args[2]) : null;
                String key = target == null ? null : Seats.normalize(args[3]);
                if (key == null) {
                    messages.send(sender, "help-seat");
                    return;
                }
                seats.force(sender, target, key);
            }
            case "stand" -> {
                Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : player;
                if (target == null) {
                    messages.send(sender, "help-seat");
                    return;
                }
                boolean sitting = seats.seatOf(target.getUniqueId()) != null;
                if (sitting) seats.end(target.getUniqueId());
                messages.send(sender, sitting ? "seat.stood" : "seat.not-sitting", "player", target.getName());
            }
            default -> messages.send(sender, "help-seat");
        }
    }

    private void seatBlock(Player player, boolean add, String[] rest) {
        int length = rest.length;
        boolean yawGiven = add && (length == 1 || length == 4);
        boolean coordinates = length == 3 || add && length == 4;
        if (length > 0 && !yawGiven && !coordinates) {
            plugin.messages().send(player, "help-seat");
            return;
        }
        double[] numbers = new double[length];
        for (int i = 0; i < length; i++) {
            Double number = Dialogs.number(rest[i]);
            if (number == null) {
                plugin.messages().send(player, "object.bad-number", "value", rest[i]);
                return;
            }
            numbers[i] = number;
        }
        org.bukkit.World world = player.getWorld();
        org.bukkit.block.Block aimed = coordinates ? null
                : player.getTargetBlockExact(plugin.getConfig().getInt("seats.target-range", 6));
        if (!coordinates && aimed == null) {
            plugin.messages().send(player, "seat.no-block");
            return;
        }
        int x = coordinates ? (int) Math.floor(numbers[0]) : aimed.getX();
        int y = coordinates ? (int) Math.floor(numbers[1]) : aimed.getY();
        int z = coordinates ? (int) Math.floor(numbers[2]) : aimed.getZ();
        float yaw = yawGiven ? (float) numbers[length - 1] : Float.NaN;
        Bukkit.getRegionScheduler().run(plugin, world, x >> 4, z >> 4, task -> seatStore(player, add,
                new SeatBlocks.Entry(world.getName(), x, y, z, yaw), world.getBlockAt(x, y, z)));
    }

    private void seatStore(Player player, boolean add, SeatBlocks.Entry entry, org.bukkit.block.Block block) {
        SeatManager seats = plugin.seats();
        String at = entry.x() + " " + entry.y() + " " + entry.z();
        if (add && seats.shape(block, 0.0F) == null) {
            plugin.messages().send(player, "seat.wrong-block", "at", at);
            return;
        }
        if (add) {
            seats.blocks().put(entry);
        } else if (seats.blocks().remove(entry.key()) == null) {
            plugin.messages().send(player, "seat.unknown-block", "at", at);
            return;
        }
        seats.saveBlocks(player);
        plugin.messages().send(player, add ? "seat.added" : "seat.removed", "at", at);
    }

    private void template(CommandSender sender, String[] args) {
        Messages messages = plugin.messages();
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (action.equals("list")) {
            List<Templates.Template> all = plugin.templates().all();
            messages.send(sender, "template.header", "count", String.valueOf(all.size()));
            for (Templates.Template template : all) {
                messages.send(sender, "template.entry", "name", template.name(), "label", template.label());
            }
            return;
        }
        if (action.equals("delete") && args.length > 2) {
            plugin.dialogs().deleteTemplate(sender, args[2].toLowerCase(Locale.ROOT), null);
            return;
        }
        if (args.length < 4 || !TEMPLATE_ACTIONS.contains(action)) {
            messages.send(sender, "help-template");
            return;
        }
        String name = args[2].toLowerCase(Locale.ROOT);
        String object = args[3].toLowerCase(Locale.ROOT);
        if (action.equals("save")) {
            plugin.dialogs().saveTemplate(sender, name, object, null);
            return;
        }
        Templates.Template template = plugin.templates().get(name);
        if (template == null) {
            messages.send(sender, "template.unknown", "name", name);
            return;
        }
        plugin.service().edit(sender, object, config -> Templates.apply(config, template), result -> {
            if (result == ObjectStore.Result.OK) {
                messages.send(sender, "template.applied", "name", name, "object", object);
            }
        });
    }

    private void list(CommandSender sender, String[] args) {
        Position viewer = sender instanceof Player player ? Position.of(player.getLocation()) : null;
        ObjectList.Query query = ObjectList.query(Arrays.copyOfRange(args, 1, args.length));
        ObjectList.View view = ObjectList.View.start(viewer == null ? ObjectList.Sort.NAME
                : ObjectList.Sort.parse(plugin.getConfig().getString("dialog.list.default-sort", "distance")))
                .search(query.search()).type(query.type()).page(query.page());
        if (view.sort() == ObjectList.Sort.CHANGED) view = view.nextSort().page(query.page());
        List<DisplayObject> arranged = ObjectList.arrange(ObjectList.scoped(plugin.service().store().all(), view,
                viewer, 0.0D), view, viewer, name -> 0L);
        ObjectList.Slice<DisplayObject> slice = ObjectList.slice(arranged, view.page(),
                plugin.getConfig().getInt("dialog.list.chat-per-page", 10));
        plugin.messages().send(sender, "list.header",
                "filter", ObjectList.filter(view, plugin.messages()::raw), "count", String.valueOf(arranged.size()),
                "page", String.valueOf(slice.page() + 1), "pages", String.valueOf(slice.pages()));
        for (DisplayObject object : slice.entries()) {
            Position at = object.position();
            double distance = ObjectList.distance(object, viewer);
            plugin.messages().send(sender, Double.isFinite(distance) ? "list.near" : "list.entry",
                    "name", object.name(),
                    "type", typeLabel(object),
                    "distance", String.valueOf(Math.round(distance)),
                    "world", at.world(),
                    "x", String.valueOf(Math.round(at.x())),
                    "y", String.valueOf(Math.round(at.y())),
                    "z", String.valueOf(Math.round(at.z())));
        }
    }

    private void select(Player player, String target) {
        Dialogs dialogs = plugin.dialogs();
        Messages messages = plugin.messages();
        if (target == null) {
            dialogs.selection(player);
        } else if (target.equals("clear")) {
            dialogs.selection().clear(player.getUniqueId());
            messages.send(player, "selection.cleared");
        } else if (target.startsWith(ObjectList.GROUP_TOKEN)) {
            String wanted = Groups.clean(target.substring(ObjectList.GROUP_TOKEN.length()));
            List<String> names = plugin.service().store().all().stream()
                    .filter(object -> Groups.of(object.config()).equals(wanted)).map(DisplayObject::name).toList();
            dialogs.selection().add(player.getUniqueId(), names);
            messages.send(player, "selection.added", "count", String.valueOf(names.size()));
        } else if (plugin.service().store().get(target) != null) {
            dialogs.select(player, target);
        } else {
            messages.send(player, "object.unknown", "name", target);
        }
    }

    private void stats(CommandSender sender, String name) {
        Messages messages = plugin.messages();
        ObjectStats stats = plugin.stats();
        if (!stats.enabled()) {
            messages.send(sender, "stats.disabled");
            return;
        }
        ObjectStore store = plugin.service().store();
        if (name == null) {
            List<String> roots = store.all().stream()
                    .filter(object -> ObjectStats.root(object, store::get).equals(object.name()))
                    .map(DisplayObject::name).toList();
            List<ObjectStats.Ranked> top = stats.top(roots, stats.settings().top());
            if (top.isEmpty()) {
                messages.send(sender, "stats.empty");
                return;
            }
            messages.send(sender, "stats.top-header");
            for (int i = 0; i < top.size(); i++) {
                ObjectStats.Ranked entry = top.get(i);
                ObjectStats.Numbers week = entry.summary().week();
                messages.send(sender, "stats.top-entry", "place", String.valueOf(i + 1), "name", entry.name(),
                        "looks", String.valueOf(week.looks()), "clicks", String.valueOf(week.clicks()),
                        "players", String.valueOf(week.players()),
                        "total", String.valueOf(entry.summary().total().looks()));
            }
            return;
        }
        DisplayObject object = store.get(name);
        if (object == null) {
            messages.send(sender, "object.unknown", "name", name);
            return;
        }
        String root = ObjectStats.root(object, store::get);
        List<String> members = new ArrayList<>(List.of(root));
        members.addAll(Groups.followers(store.all(), root));
        members.remove(name);
        ObjectStats.Summary summary = stats.summary(root);
        messages.send(sender, "stats.header", "name", name);
        if (!members.isEmpty()) messages.send(sender, "stats.together", "names", String.join(", ", members));
        period(sender, "today", summary.today());
        period(sender, "week", summary.week());
        period(sender, "total", summary.total());
        messages.send(sender, "stats.hint");
    }

    private void period(CommandSender sender, String period, ObjectStats.Numbers numbers) {
        plugin.messages().send(sender, "stats.period", "period", plugin.messages().raw("stats.periods." + period),
                "looks", String.valueOf(numbers.looks()), "clicks", String.valueOf(numbers.clicks()),
                "players", String.valueOf(numbers.players()));
    }

    private void groupVisible(CommandSender sender, Player player, String[] args) {
        Messages messages = plugin.messages();
        if (args.length < 2) {
            messages.send(sender, "help-group-visible");
            return;
        }
        String group = args[1].toLowerCase(Locale.ROOT);
        if (!Groups.valid(group)) {
            messages.send(sender, "group.bad-name");
            return;
        }
        GroupVisibility groups = plugin.groups();
        GroupVisibility.Rule rule = groups.rule(group);
        String action = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "";
        if (action.isEmpty()) {
            describeGroup(sender, group);
            return;
        }
        if (action.equals("on") || action.equals("off")) {
            changeGroup(sender, group, new GroupVisibility.Rule(action.equals("on"), rule.schedule()));
            return;
        }
        if (!action.equals("schedule")) {
            messages.send(sender, "help-group-visible");
            return;
        }
        if (args.length == 3) {
            if (player != null) plugin.dialogs().groupVisible(player, group);
            else describeGroup(sender, group);
            return;
        }
        String part = args[3].toLowerCase(Locale.ROOT);
        String value = args.length > 4 ? args[4] : "";
        boolean clear = value.isEmpty() || value.equalsIgnoreCase("all");
        GroupSchedule schedule = rule.schedule();
        switch (part) {
            case "clear" -> schedule = GroupSchedule.NONE;
            case "dates" -> {
                LocalDate[] range = clear ? null : GroupSchedule.parseDates(value, LocalDate.now().getYear());
                if (!clear && range == null) {
                    messages.send(sender, "group-visible.bad-dates", "value", value);
                    return;
                }
                boolean once = args.length > 5 && args[5].equalsIgnoreCase("once");
                schedule = schedule.dates(range, !once && !GroupSchedule.hasYear(value));
            }
            case "days" -> {
                List<String> names = clear ? List.of() : List.of(value.split("[,\\s]+"));
                Set<DayOfWeek> days = GroupSchedule.parseDays(names);
                if (!clear && (days.isEmpty() || names.stream().anyMatch(day -> GroupSchedule.parseDays(List.of(day)).isEmpty()))) {
                    messages.send(sender, "group-visible.bad-days", "value", value);
                    return;
                }
                schedule = schedule.days(days.size() == 7 ? Set.of() : days);
            }
            case "time" -> {
                LocalTime[] hours = clear ? null : GroupSchedule.parseTimes(value);
                if (!clear && hours == null) {
                    messages.send(sender, "group-visible.bad-time", "value", value);
                    return;
                }
                schedule = schedule.times(hours);
            }
            default -> {
                messages.send(sender, "help-group-visible");
                return;
            }
        }
        changeGroup(sender, group, new GroupVisibility.Rule(rule.visible(), schedule));
    }

    private void changeGroup(CommandSender sender, String group, GroupVisibility.Rule rule) {
        GroupVisibility groups = plugin.groups();
        groups.set(group, rule);
        Bukkit.getAsyncScheduler().runNow(plugin, task -> groups.save());
        describeGroup(sender, group);
    }

    private void describeGroup(CommandSender sender, String group) {
        Messages messages = plugin.messages();
        GroupVisibility groups = plugin.groups();
        GroupVisibility.Rule rule = groups.rule(group);
        GroupSchedule schedule = rule.schedule();
        long count = plugin.service().store().all().stream()
                .filter(object -> Groups.of(object.config()).equals(group)).count();
        String state = !rule.visible() ? "off" : schedule.empty() ? "shown"
                : groups.hidden(group) ? "timed-hidden" : "timed-shown";
        messages.send(sender, "group-visible.state", "group", group, "count", String.valueOf(count),
                "state", messages.raw("dialog.groupvisible.states." + state));
        if (schedule.from() != null) {
            messages.send(sender, "group-visible.dates", "dates", schedule.datesText(),
                    "repeat", messages.raw(schedule.yearly() ? "group-visible.yearly" : "group-visible.once"));
        }
        if (!schedule.days().isEmpty()) {
            List<String> days = new ArrayList<>();
            for (DayOfWeek day : DayOfWeek.values()) {
                if (schedule.days().contains(day)) {
                    days.add(messages.raw("dialog.weekdays." + day.name().toLowerCase(Locale.ROOT)));
                }
            }
            messages.send(sender, "group-visible.days", "days", String.join(", ", days));
        }
        if (schedule.start() != null) messages.send(sender, "group-visible.time", "time", schedule.timesText());
    }

    private void pack(CommandSender sender, Player player, String[] args) {
        Messages messages = plugin.messages();
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (action) {
            case "list" -> plugin.packs().list(sender);
            case "export" -> {
                if (args.length < 3) {
                    messages.send(sender, "help-pack");
                    return;
                }
                String target = args[2].toLowerCase(Locale.ROOT);
                if (target.startsWith(ObjectList.GROUP_TOKEN)) target = target.substring(ObjectList.GROUP_TOKEN.length());
                List<String> chosen = player == null ? List.of() : List.copyOf(plugin.dialogs().selection()
                        .of(player.getUniqueId(), name -> plugin.service().store().get(name) != null));
                List<String> names;
                String file;
                if (target.equals(SELECTION) && !chosen.isEmpty()) {
                    names = chosen;
                    file = SELECTION;
                } else {
                    names = plugin.packs().groupNames(target);
                    file = Groups.clean(target);
                    if (names.isEmpty()) {
                        messages.send(sender, target.equals(SELECTION) ? "pack.no-selection" : "pack.no-group",
                                "group", Groups.clean(target));
                        return;
                    }
                }
                plugin.packs().export(sender, names, args.length > 3 ? args[3] : file,
                        player == null ? 0.0F : player.getLocation().getYaw(), null);
            }
            case "import" -> {
                if (player == null) {
                    messages.send(sender, "players-only");
                    return;
                }
                if (args.length < 3) {
                    messages.send(sender, "help-pack");
                    return;
                }
                boolean original = args.length > 3 && args[3].equalsIgnoreCase("original");
                plugin.packs().importPack(player, args[2], original, null);
            }
            default -> messages.send(sender, "help-pack");
        }
    }

    private String typeLabel(DisplayObject object) {
        String kind = (object.type() == ObjectType.HOLOGRAM ? object.config().getString("content", "TEXT")
                : object.type().name()).toLowerCase(Locale.ROOT);
        return plugin.messages().yaml().getString("dialog.content." + kind,
                plugin.messages().yaml().getString("type." + kind, kind));
    }

    private void group(CommandSender sender, String name, String[] args) {
        Messages messages = plugin.messages();
        if (args.length < 3) {
            String current = Groups.of(plugin.service().store().get(name).config());
            if (current.isEmpty()) messages.send(sender, "group.current-none", "name", name);
            else messages.send(sender, "group.current", "name", name, "group", current);
            return;
        }
        String raw = args[2].toLowerCase(Locale.ROOT);
        String group = raw.equals(Groups.NONE) ? "" : raw;
        if (!group.isEmpty() && !Groups.valid(group)) {
            messages.send(sender, "group.bad-name");
            return;
        }
        List<String> followers = Groups.followers(plugin.service().store().all(), name);
        plugin.service().edit(sender, name, config -> Groups.set(config, group), result -> {
            if (result != ObjectStore.Result.OK) return;
            if (group.isEmpty()) messages.send(sender, "group.cleared", "name", name);
            else messages.send(sender, "group.set", "name", name, "group", group);
            if (!followers.isEmpty()) messages.send(sender, "group.followed", "names", String.join(", ", followers));
        });
    }

    private void set(CommandSender sender, String name, String[] args) {
        if (args.length < 3 || args[2].startsWith(".") || args[2].equals("type") || args[2].equals("id")) {
            help(sender);
            return;
        }
        String path = args[2];
        String raw = args.length > 3 ? String.join(" ", Arrays.copyOfRange(args, 3, args.length)) : null;
        Object value = raw == null ? null : value(raw);
        plugin.service().edit(sender, name, config -> {
            boolean lines = LINE_KEYS.contains(path) || YamlPaths.get(config, path) instanceof List<?>;
            Object stored = lines && value != null && !(value instanceof List<?>) ? List.of(String.valueOf(value)) : value;
            if (!YamlPaths.set(config, path, stored)) throw new YamlPaths.Rejected(path);
        }, result -> saved(result, sender, name));
    }

    private void copy(CommandSender sender, String[] args) {
        if (args.length < 3) {
            help(sender);
            return;
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        boolean parted = COPY_PARTS.contains(last);
        String part = parted ? last : COPY_PARTS.get(COPY_PARTS.size() - 1);
        List<String> targets = new ArrayList<>();
        for (int i = 2; i < args.length - (parted ? 1 : 0); i++) targets.add(args[i].toLowerCase(Locale.ROOT));
        if (targets.isEmpty()) {
            help(sender);
            return;
        }
        plugin.service().copy(sender, args[1].toLowerCase(Locale.ROOT), targets, part, null);
    }

    private void path(CommandSender sender, String name, String[] args) {
        String action = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "";
        Double number = args.length > 3 ? Dialogs.number(args[3]) : null;
        if (!PATH_ACTIONS.contains(action)) {
            help(sender);
            return;
        }
        if (args.length > 3 && number == null) {
            plugin.messages().send(sender, "object.bad-number", "value", args[3]);
            return;
        }
        if (plugin.service().store().get(name).type() != ObjectType.NPC) {
            plugin.messages().send(sender, "npc.not-npc", "name", name);
            return;
        }
        if (action.equals("clear")) {
            plugin.service().clearPoints(sender, name, null);
        } else if (action.equals("remove")) {
            plugin.service().removePoint(sender, name, number == null ? -1 : number.intValue() - 1, null);
        } else if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "players-only");
        } else if (action.equals("add")) {
            plugin.service().addPoint(player, name, number == null ? 0L : number.longValue(), null);
        } else {
            plugin.editor().record(player, name);
        }
    }

    private void emote(CommandSender sender, String name, String[] args) {
        List<Emote> chain = args.length > 2 ? Emote.chain(args[2]) : List.of();
        Emote emote = chain.isEmpty() ? null : chain.get(0);
        if (emote == null) {
            plugin.messages().send(sender, "npc.unknown-emote", "allowed",
                    String.join(", ", Arrays.stream(Emote.values()).map(Emote::key).toList()));
            return;
        }
        Player target = args.length > 3 ? Bukkit.getPlayerExact(args[3]) : null;
        if (args.length > 3 && target == null) {
            plugin.messages().send(sender, "npc.no-player", "name", args[3]);
            return;
        }
        DisplayObject object = plugin.service().store().get(name);
        if (object != null && object.type() == ObjectType.NPC) {
            String entity = EmoteSupport.entity(object.config());
            List<Emote> supported = EmoteSupport.supported(entity, plugin.getConfig());
            for (Emote step : chain) {
                if (supported.contains(step)) continue;
                plugin.messages().send(sender, "npc.emote-unsupported", "name", name, "emote", step.key(),
                        "entity", entity, "allowed", EmoteSupport.keys(supported));
                return;
            }
        }
        boolean done = plugin.engine().emote(name, target == null ? null : target.getUniqueId(), chain);
        plugin.messages().send(sender, done ? "npc.emote" : "npc.not-npc", "name", name, "emote", args[2]);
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

    private void perf(CommandSender sender, String raw, boolean record) {
        int fallback = plugin.getConfig().getInt("debug.perf-seconds", 30);
        int limit = plugin.getConfig().getInt("debug.perf-max-seconds", 600);
        Double parsed = raw == null ? Double.valueOf(fallback) : Dialogs.number(raw);
        if (parsed == null || parsed < 1.0D || parsed > limit) {
            plugin.messages().send(sender, "object.bad-number", "value", String.valueOf(raw));
            return;
        }
        if (Perf.on()) {
            plugin.messages().send(sender, "perf-busy");
            return;
        }
        int seconds = parsed.intValue();
        CommandSender target = sender instanceof Player ? sender : Bukkit.getConsoleSender();
        long first = Bukkit.getCurrentTick();
        long hits = PacketDisplay.textCache().hits();
        long misses = PacketDisplay.textCache().misses();
        Perf.start();
        jdk.jfr.Recording recording = record ? record() : null;
        plugin.messages().send(sender, "perf-started", "seconds", String.valueOf(seconds));
        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> {
            Perf.Report report = Perf.stop(Bukkit.getCurrentTick() - first);
            if (recording != null) recording.close();
            plugin.messages().send(target, "perf",
                    "seconds", fixed(report.seconds(), 1),
                    "ticks", String.valueOf(report.serverTicks()),
                    "our-ticks", String.valueOf(report.ourTicks()),
                    "main", fixed(report.mainMicrosPerTick(), 1),
                    "main-kb", fixed(report.mainBytesPerTick() / 1024.0D, 1),
                    "tasks", String.valueOf(report.mainTasks()),
                    "async", fixed(report.asyncMicrosPerTick(), 1),
                    "async-max", String.valueOf(report.asyncMaxMicros()),
                    "async-kb", fixed(report.asyncBytesPerTick() / 1024.0D, 1),
                    "real", String.valueOf(report.realPlayers()),
                    "fake", String.valueOf(report.fakePlayers()),
                    "max-packets", fixed(report.maxPacketsPerSecond(), 1),
                    "avg-packets", fixed(report.avgPacketsPerSecond(), 1),
                    "fake-packets", fixed(report.fakeMaxPacketsPerSecond(), 1),
                    "max-kb", fixed(report.maxBytesPerSecond() / 1024.0D, 1),
                    "avg-kb", fixed(report.avgBytesPerSecond() / 1024.0D, 1),
                    "placeholders", fixed(report.placeholdersPerSecond(), 1));
            plugin.messages().send(target, "perf-stages",
                    "npcs", fixed(report.stageMicrosPerTick()[0], 1),
                    "holograms", fixed(report.stageMicrosPerTick()[1], 1),
                    "models", fixed(report.stageMicrosPerTick()[2], 1),
                    "collisions", fixed(report.stageMicrosPerTick()[3], 1),
                    "life", fixed(report.stageMicrosPerTick()[4], 1),
                    "marks", fixed(report.stageMicrosPerTick()[5], 1),
                    "wire", fixed(report.stageMicrosPerTick()[6], 1));
            plugin.messages().send(target, "perf-effects", effectCounts(report));
            plugin.messages().send(target, "perf-text-cache",
                    "hits", String.valueOf(PacketDisplay.textCache().hits() - hits),
                    "misses", String.valueOf(PacketDisplay.textCache().misses() - misses),
                    "entries", String.valueOf(PacketDisplay.textCache().size()));
        }, seconds * 20L);
    }

    private jdk.jfr.Recording record() {
        try {
            jdk.jfr.Recording recording = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration(
                    plugin.getConfig().getString("debug.perf-recording-settings", "profile")));
            recording.setDestination(plugin.getDataFolder().toPath().resolve(
                    plugin.getConfig().getString("debug.perf-recording-file", "perf.jfr")));
            recording.start();
            return recording;
        } catch (java.io.IOException | java.text.ParseException | IllegalStateException | SecurityException exception) {
            return null;
        }
    }

    private static String[] effectCounts(Perf.Report report) {
        List<String> pairs = new ArrayList<>();
        double chars = 0.0D;
        for (dev.luis.asyncDisplay.animation.TextEffect.Type type : dev.luis.asyncDisplay.animation.TextEffect.Type.values()) {
            pairs.add(type.name().toLowerCase(Locale.ROOT));
            pairs.add(fixed(report.effectUpdatesPerSecond()[type.ordinal()], 1));
            chars += report.effectCharsPerSecond()[type.ordinal()];
        }
        pairs.add("chars");
        pairs.add(fixed(chars, 0));
        pairs.add("sent");
        pairs.add(fixed(report.effectSentPerSecond(), 1));
        pairs.add("culled");
        pairs.add(fixed(report.effectCulledPerSecond(), 1));
        return pairs.toArray(String[]::new);
    }

    private static String fixed(double value, int digits) {
        return String.format(Locale.ROOT, "%." + digits + "f", value);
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
        HologramEngine.NpcStats npcs = plugin.engine().npcStats();
        plugin.messages().send(sender, "debug-npcs",
                "npcs", String.valueOf(npcs.npcs()), "viewers", String.valueOf(npcs.viewers()));
        plugin.messages().send(sender, "debug-rig",
                "rigs", String.valueOf(npcs.rigs()),
                "viewers", String.valueOf(npcs.rigViewers()),
                "parts", String.valueOf(npcs.rigParts()),
                "packets", String.valueOf(npcs.rigPackets()),
                "micros", String.valueOf(npcs.rigMicros()));
        LifeEngine.Stats life = plugin.engine().lifeStats();
        plugin.messages().send(sender, "debug-life",
                "objects", String.valueOf(life.objects()),
                "watching", String.valueOf(life.watching()),
                "running", String.valueOf(life.running()),
                "checks", String.valueOf(life.checks()),
                "changes", String.valueOf(life.changes()),
                "micros", String.valueOf(life.micros()));
        HologramEngine.PacketStats packets = plugin.engine().packetStats();
        plugin.messages().send(sender, "debug-packets",
                "holograms", String.valueOf(packets.holograms()),
                "npcs", String.valueOf(packets.npcs()),
                "reactions", String.valueOf(packets.reactions()));
    }

    private void groupTokens(List<String> options) {
        options.add(ObjectList.GROUP_TOKEN + Groups.NONE);
        Groups.all(plugin.service().store().all()).forEach(group -> options.add(ObjectList.GROUP_TOKEN + group));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(SUBCOMMANDS);
        } else if (args.length == 2 && NAMED.contains(args[0].toLowerCase(Locale.ROOT))) {
            plugin.service().store().all().forEach(object -> options.add(object.name()));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("stats")) {
            plugin.service().store().all().forEach(object -> options.add(object.name()));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("group-visible")) {
            options.addAll(Groups.all(plugin.service().store().all()));
            options.addAll(plugin.groups().rules().keySet());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("group-visible")) {
            options.addAll(GROUP_VISIBLE_ACTIONS);
        } else if (args.length == 4 && args[0].equalsIgnoreCase("group-visible")
                && args[2].equalsIgnoreCase("schedule")) {
            options.addAll(SCHEDULE_PARTS);
        } else if (args.length == 5 && args[0].equalsIgnoreCase("group-visible")
                && args[2].equalsIgnoreCase("schedule")) {
            options.addAll(plugin.messages().yaml().getStringList("group-visible.examples." + args[3].toLowerCase(Locale.ROOT)));
        } else if (args.length == 6 && args[0].equalsIgnoreCase("group-visible") && args[3].equalsIgnoreCase("dates")) {
            options.add("once");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("list")) {
            options.addAll(List.of("all", "holograms", "npcs", "models"));
            groupTokens(options);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("list")) {
            groupTokens(options);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
            options.add("clear");
            groupTokens(options);
            plugin.service().store().all().forEach(object -> options.add(object.name()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("group")) {
            options.addAll(Groups.all(plugin.service().store().all()));
            options.add(Groups.NONE);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("pack")) {
            options.addAll(PACK_ACTIONS);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("pack") && args[1].equalsIgnoreCase("export")) {
            options.add(SELECTION);
            options.addAll(Groups.all(plugin.service().store().all()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("pack") && args[1].equalsIgnoreCase("import")) {
            options.addAll(plugin.packs().files());
        } else if (args.length == 4 && args[0].equalsIgnoreCase("pack") && args[1].equalsIgnoreCase("import")) {
            options.addAll(PACK_MODES);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("template")) {
            options.addAll(TEMPLATE_ACTIONS);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("template") && !args[1].equalsIgnoreCase("list")) {
            boolean delete = args[1].equalsIgnoreCase("delete");
            plugin.templates().all().stream().map(Templates.Template::name)
                    .filter(name -> !delete || plugin.templates().removable(name)).forEach(options::add);
        } else if (args.length == 4 && args[0].equalsIgnoreCase("template") && !args[1].equalsIgnoreCase("list")
                && !args[1].equalsIgnoreCase("delete")) {
            plugin.service().store().all().forEach(object -> options.add(object.name()));
        } else if (args.length >= 2 && args[0].equalsIgnoreCase("copy")) {
            plugin.service().store().all().forEach(object -> options.add(object.name()));
            if (args.length >= 4) options.addAll(COPY_PARTS);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("seat")) {
            options.addAll(SEAT_ACTIONS);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("seat")
                && (args[1].equalsIgnoreCase("sit") || args[1].equalsIgnoreCase("stand"))) {
            Bukkit.getOnlinePlayers().forEach(online -> options.add(online.getName()));
        } else if (args.length == 4 && args[0].equalsIgnoreCase("seat") && args[1].equalsIgnoreCase("sit")) {
            plugin.service().store().all().stream().filter(object -> !plugin.seats().spots(object).isEmpty())
                    .forEach(object -> options.add(object.name()));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("import")) {
            options.add("fancy");
        } else if (args.length == 3 && args[0].equalsIgnoreCase("import") && args[1].equalsIgnoreCase("fancy")) {
            options.add("--dry");
        } else if (args.length == 3 && args[0].equalsIgnoreCase("create")) {
            options.addAll(CONTENTS);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            DisplayObject object = plugin.service().store().get(args[1]);
            if (object != null) options.addAll(object.config().getKeys(true));
            options.addAll(plugin.messages().yaml().getStringList("set-keys"));
            options.addAll(plugin.messages().yaml().getStringList("npc-set-keys"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("path")) {
            options.addAll(PATH_ACTIONS);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("emote")) {
            for (Emote emote : Emote.values()) options.add(emote.key());
        } else if (args.length == 4 && args[0].equalsIgnoreCase("emote")) {
            Bukkit.getOnlinePlayers().forEach(online -> options.add(online.getName()));
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().distinct().filter(option -> option.startsWith(prefix)).sorted().toList();
    }

    private String closest(Player player) {
        String aimed = plugin.editor().grabber().aim(player);
        if (aimed != null) return aimed;
        double best = Math.pow(plugin.getConfig().getDouble("dialog.edit-radius", 8.0D), 2);
        String found = null;
        for (DisplayObject object : plugin.service().store().all()) {
            Position at = plugin.engine().position(object.name());
            if (at == null || !at.world().equals(player.getWorld().getName())) continue;
            double distance = player.getLocation().distanceSquared(at.toLocation(player.getWorld()));
            if (distance < best) {
                best = distance;
                found = object.name();
            }
        }
        return found;
    }
}
