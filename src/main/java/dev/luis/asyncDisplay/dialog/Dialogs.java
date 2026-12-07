package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.stats.ObjectStats;
import dev.luis.asyncDisplay.object.GroupSchedule;
import dev.luis.asyncDisplay.object.GroupVisibility;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import org.bukkit.inventory.meta.SkullMeta;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.destroystokyo.paper.profile.PlayerProfile;
import dev.luis.asyncDisplay.image.ImageMaps;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.store.Versions;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.life.GlowColors;
import dev.luis.asyncDisplay.editor.SpawnNpc;
import dev.luis.asyncDisplay.animation.SlidePreset;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.editor.Grabber;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.Packs;
import dev.luis.asyncDisplay.editor.Selection;
import dev.luis.asyncDisplay.editor.Together;
import dev.luis.asyncDisplay.editor.Snap;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Templates;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.menu.MenuPlace;
import dev.luis.asyncDisplay.menu.MenuSpec;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.render.Bedrock;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.YamlPaths;
import dev.luis.asyncDisplay.util.Countdown;
import dev.luis.asyncDisplay.util.Countdowns;
import dev.luis.asyncDisplay.util.TextFormat;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import dev.luis.asyncDisplay.npc.EmoteSupport;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import dev.luis.asyncDisplay.object.Placement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

public final class Dialogs implements Listener {

    private record Field(String id, String path, String base, String type, Object initial) {
    }

    private record EmotePick(String path, EmotePicker.Mode mode, String picked) {
    }

    private record LineSpec(String path, String label, boolean mini, String split) {
    }

    private interface LineOp {
        int apply(List<String> lines, int selected);
    }

    private static final String KEEP = "-";
    private static final String NPC = "NPC";
    private static final String MENU = "MENU";
    private static final String MENU_PAGES = "menu.pages";
    private static final String OWN = "c";

    private final JavaPlugin plugin;
    private ObjectStats stats;
    private GroupVisibility groups;
    private final Supplier<Settings> settings;
    private final Supplier<Messages> messages;
    private final Supplier<Messages> forms;
    private final Supplier<HologramEngine> engine;
    private final ObjectService service;
    private final EditorMode editor;
    private final Templates templates;
    static final DialogBase.DialogAfterAction AFTER_CLICK = DialogBase.DialogAfterAction.NONE;

    private final Map<UUID, ObjectList.View> views = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Integer>> pages = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> toggledGroups = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Page, ObjectList.View>> listViews = new ConcurrentHashMap<>();
    private static final String SEARCHED = "searched";
    private static final int REMEMBERED_LISTS = 16;
    private final Set<UUID> selecting = ConcurrentHashMap.newKeySet();
    private final Set<UUID> finished = ConcurrentHashMap.newKeySet();
    private final Selection selection;
    private Packs packs;
    private final Map<UUID, Position> anchors = new ConcurrentHashMap<>();
    private final Map<UUID, Long> opened = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Object>> drafts = new ConcurrentHashMap<>();
    private final Map<UUID, LineSpec> lineSpecs = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, String>> spawnDrafts = new ConcurrentHashMap<>();
    private final Supplier<Messages> spawnTemplate;
    private final Supplier<Messages> symbolLibrary;
    private final Supplier<SkinService> skins;
    private final Map<UUID, ItemStack> skinHeads = new ConcurrentHashMap<>();
    private final Map<UUID, EmotePick> emotePicks = new ConcurrentHashMap<>();
    private static final String SKIN_PREVIEW = "skin";
    private static final String TEXTURES = "textures";
    private static final List<String> SPAWN_TEXTS = List.of("name", "title", "own", "line1", "line2",
            "command", "message", "skin");
    private static final String SYMBOL_ID = "s";
    private static final List<String> SPAWN_SWITCHES = List.of("showcommand", "showhint");
    private static final List<String> SPAWN_OPTIONS = List.of("color", "mode", "emote");
    private static final String COMMAND_MODE = "command";
    private static final String MESSAGE_MODE = "message";
    private static final String SPAWN_ENTITY = "player";
    private static final Object DRAFT = new Object();
    private static final List<String> COPY_PARTS = List.of("reactions", "style", "all");
    private static final String EMOTE_PREVIEW = "emote";
    private static final String ATTACH_FORM = "attach";
    private static final String MENU_ATTACH_FORM = "menuattach";
    private static final String REACTIONS_FORM = "reactions";
    private static final String REACTION_FORM = "reaction";
    private static final String REACTION_CONTENT_FORM = "reactioneffect";
    private static final String NO_TARGET = "-";
    private static final String SOUND_PREVIEW = "sound";
    private static final String CARRIAGE = "\r";
    private static final List<String> DRAFTED = List.of("option", "text", "lines", "bool");

    public Dialogs(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                   Supplier<Messages> forms, Supplier<HologramEngine> engine, ObjectService service, EditorMode editor,
                   Templates templates, Supplier<Messages> spawnTemplate, Supplier<Messages> symbolLibrary,
                   Supplier<SkinService> skins, Selection selection) {
        this.selection = selection;
        this.skins = skins;
        this.templates = templates;
        this.spawnTemplate = spawnTemplate;
        this.symbolLibrary = symbolLibrary;
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.forms = forms;
        this.engine = engine;
        this.service = service;
        this.editor = editor;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void stats(ObjectStats stats) {
        this.stats = stats;
    }

    public void groups(GroupVisibility groups) {
        this.groups = groups;
    }

    public void groupVisible(Player player, String group) {
        render(player, new Page(null, Page.GROUP_VISIBLE, group, false, 0, null));
    }

    public void open(Player player, String object) {
        anchors.remove(player.getUniqueId());
        render(player, object == null ? Page.home() : objectPage(object));
    }

    public void spawn(Player player, String name) {
        Map<String, String> draft = new HashMap<>();
        if (name != null && !name.isBlank()) draft.put("name", name.trim().toLowerCase(Locale.ROOT));
        spawnDrafts.put(player.getUniqueId(), draft);
        render(player, Page.of(null, Page.SPAWN));
    }

    public void browse(Player player, ObjectType type) {
        anchors.remove(player.getUniqueId());
        browse(player, Page.home(), type, false, "");
    }

    public void create(Player player) {
        anchors.remove(player.getUniqueId());
        render(player, Page.of(null, Page.CREATE));
    }

    public void create(Player player, Position at) {
        anchors.put(player.getUniqueId(), at);
        render(player, Page.of(null, Page.CREATE));
    }

    public void delete(Player player, String name) {
        render(player, Page.of(name, Page.DELETE));
    }

    public void settings(Player player) {
        render(player, Page.of(null, Page.EDITOR));
    }

    public Position lookPoint(Player player) {
        Position front = inFront(player);
        RayTraceResult hit = player.rayTraceBlocks(settings.get().createRange());
        if (hit == null) return front;
        Vector at = hit.getHitPosition();
        BlockFace face = hit.getHitBlockFace();
        if (face != null) {
            Vector out = face.getDirection().setY(0).multiply(settings.get().createSurfaceOffset());
            at.add(out);
        }
        return new Position(front.world(), at.getX(), at.getY(), at.getZ(), front.yaw(), front.pitch());
    }

    public void center(CommandSender sender, String name, Consumer<ObjectStore.Result> then) {
        DisplayObject object = service.store().get(name);
        Position at = object == null ? null : standing(object);
        if (at == null) {
            messages.get().send(sender, "object.unknown", "name", name);
            return;
        }
        Position target = Snap.center(at);
        service.edit(sender, name, config -> engine.get().place(config, target), then);
    }

    private Position standing(DisplayObject object) {
        if (object.type() != ObjectType.NPC) return engine.get().position(object.name());
        Position own = object.position();
        List<String> points = object.config().getStringList("path.points");
        WalkPath.Point first = points.isEmpty() ? null : WalkPath.parse(points.get(0));
        return first == null ? own
                : new Position(own.world(), first.x(), first.y(), first.z(), own.yaw(), own.pitch());
    }

    private Page objectPage(String name) {
        DisplayObject found = service.store().get(name);
        return Page.of(name, found == null ? "main" : rootForm(found));
    }

    private static String rootForm(DisplayObject object) {
        return switch (object.type()) {
            case HOLOGRAM -> "main";
            case MODEL -> "model";
            case NPC -> "npc";
            case MENU -> "menu";
        };
    }

    private static String kind(DisplayObject object) {
        String kind = object.type() == ObjectType.HOLOGRAM
                ? object.config().getString("content", "TEXT") : object.type().name();
        return kind.toLowerCase(Locale.ROOT);
    }

    private void render(Player player, Page page) {
        render(player, page, null);
    }

    private void render(Player player, Page page, Component status) {
        if (!page.form().equals(Page.LIST) && !page.form().equals(Page.SEARCH)) selecting.remove(player.getUniqueId());
        switch (page.form()) {
            case Page.HOME -> showHome(player, page, status);
            case Page.SEARCH -> showSearch(player, page, status);
            case Page.LIST -> showList(player, page, status);
            case Page.CREATE -> showCreate(player, page, status);
            case Page.DELETE -> confirmDelete(player, page, status);
            case Page.EDITOR -> showEditor(player, page, status);
            case Page.TEMPLATES -> showTemplates(player, page, status);
            case Page.SAVE_TEMPLATE -> showSaveTemplate(player, page, status);
            case Page.DELETE_TEMPLATE -> showDeleteTemplate(player, page, status);
            case Page.LINES -> showLines(player, page, status);
            case Page.VERSIONS -> showVersions(player, page, status);
            case Page.COPY -> showCopy(player, page, status);
            case Page.SPAWN -> showSpawn(player, page, status);
            case Page.EMOTES -> showEmotes(player, page, status);
            case Page.SELECTION -> showSelection(player, page, status);
            case Page.SELECTION_EDIT -> showSelectionEdit(player, page, status);
            case Page.SELECTION_DELETE -> confirmSelectionDelete(player, page, status);
            case Page.ATTACH_PICK -> showAttachPick(player, page, status);
            case Page.GROUP_VISIBLE -> showGroupVisible(player, page, status);
            case Page.PACKS -> showPacks(player, page, status);
            case Page.STATS -> showStats(player, page, status);
            default -> show(player, page, status);
        }
    }

    private void showHome(Player player, Page page, Component status) {
        ObjectList.View view = view(player).browse(null, false, "");
        List<DisplayObject> scoped = ObjectList.scoped(service.store().all(), view,
                Position.of(player.getLocation()), 0.0D);
        Map<ObjectType, Integer> counts = ObjectList.counts(scoped);
        int width = width("dialog.browse.home-width", 200);
        int tool = width("dialog.browse.tool-width", 150);

        List<ActionButton> buttons = new ArrayList<>();
        for (String id : ObjectList.HOME) {
            if (id.equals("packs") && packs == null || id.equals("stats") && stats == null) continue;
            buttons.add(switch (id) {
                case "holograms" -> typed(player, page, width, ObjectType.HOLOGRAM, counts);
                case "npcs" -> typed(player, page, width, ObjectType.NPC, counts);
                case "models" -> typed(player, page, width, ObjectType.MODEL, counts);
                case "nearby" -> button(player, label("nearby"), width,
                        tip("button.nearby", "radius", String.valueOf(Math.round(
                                plugin.getConfig().getDouble("dialog.list.nearby-radius", 48.0D)))),
                        response -> browse(player, page, null, true, ""));
                case "search" -> open(player, page, width, label("search"), searchTip(player), Page.SEARCH);
                case "create" -> open(player, page, width,
                        iconed("button.create", messages.get().text("dialog.home.create")), tip("button.new"),
                        Page.CREATE);
                case "mode" -> button(player, label("mode"), tool,
                        tip("button.mode", "state", onOff(editor.active(player.getUniqueId()))),
                        response -> editor.toggle(player));
                case "packs" -> open(player, page, tool, label("packs"), tip("button.packs"), Page.PACKS);
                case "stats" -> open(player, page, tool, label("stats"), tip("button.stats"), Page.STATS);
                default -> open(player, page, tool, label("editor"), tip("button.editor", "grid", grid(player)),
                        Page.EDITOR);
            });
        }

        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        body.add(DialogBody.plainMessage(messages.get().text(
                view.world() ? "dialog.home.count-world" : "dialog.home.count",
                "count", String.valueOf(scoped.size())), settings.get().dialogWidth()));
        send(player, page, messages.get().text("dialog.home.title"), body, List.of(), buttons,
                columns("dialog.browse.columns"));
    }

    private void showPacks(Player player, Page page, Component status) {
        int width = width("dialog.browse.button-width", 200);
        List<String> files = packs.files();
        List<ActionButton> buttons = new ArrayList<>();
        for (String file : files) {
            buttons.add(button(player, iconed("button.packs", messages.get().text("dialog.packs.entry", "file", file)),
                    width, tip("button.packimport", "file", file), view -> packs.importPack(player, file, false,
                            result -> player.getScheduler().run(plugin, task -> {
                                if (result == ObjectStore.Result.OK) player.closeDialog();
                                else render(player, page, messages.get().text("dialog.packs.failed", "file", file));
                            }, null))));
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        body.add(DialogBody.plainMessage(messages.get().text(files.isEmpty() ? "dialog.packs.empty" : "dialog.packs.intro",
                "count", String.valueOf(files.size()),
                "folder", plugin.getConfig().getString("packs.folder", "packs")), settings.get().dialogWidth()));
        send(player, page, iconed("button.packs", messages.get().text("dialog.packs.title")), body, List.of(), buttons,
                columns("dialog.browse.columns"));
    }

    private void showStats(Player player, Page page, Component status) {
        int width = settings.get().dialogWidth();
        List<ActionButton> buttons = new ArrayList<>();
        String intro = "dialog.ranking.disabled";
        if (stats.enabled()) {
            ObjectStore store = service.store();
            List<String> roots = store.all().stream()
                    .filter(object -> ObjectStats.root(object, store::get).equals(object.name()))
                    .map(DisplayObject::name).toList();
            List<ObjectStats.Ranked> top = stats.top(roots, stats.settings().top());
            intro = top.isEmpty() ? "dialog.ranking.empty" : "dialog.ranking.intro";
            for (int i = 0; i < top.size(); i++) {
                ObjectStats.Ranked entry = top.get(i);
                ObjectStats.Numbers week = entry.summary().week();
                ObjectStats.Numbers total = entry.summary().total();
                String name = entry.name();
                buttons.add(button(player, messages.get().text("dialog.ranking.entry", "place", String.valueOf(i + 1),
                                "name", name, "looks", String.valueOf(week.looks()),
                                "clicks", String.valueOf(week.clicks())), width,
                        tip("ranking", "name", name, "players", String.valueOf(week.players()),
                                "total-looks", String.valueOf(total.looks()),
                                "total-clicks", String.valueOf(total.clicks())),
                        view -> render(player, Page.push(page, objectPage(name)))));
            }
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        body.add(DialogBody.plainMessage(messages.get().text(intro), width));
        send(player, page, iconed("button.stats", messages.get().text("dialog.ranking.title")), body, List.of(),
                buttons, 1);
    }

    private ActionButton typed(Player player, Page page, int width, ObjectType type, Map<ObjectType, Integer> counts) {
        String id = "filter" + type.name().toLowerCase(Locale.ROOT) + "s";
        Component label = messages.get().text("dialog.list.option",
                "label", messages.get().raw("dialog.button." + id),
                "count", String.valueOf(counts.getOrDefault(type, 0)));
        return button(player, iconed("button." + id, label), width,
                tip("button." + id, "count", String.valueOf(counts.getOrDefault(type, 0))),
                response -> browse(player, page, type, false, ""));
    }

    private ActionButton open(Player player, Page page, int width, Component label, Component tooltip, String form) {
        return button(player, label, width, tooltip,
                response -> render(player, Page.push(page, Page.of(null, form))));
    }

    private Component searchTip(Player player) {
        return tip("button.search", "search", view(player).search());
    }

    private Component tip(String id, String... pairs) {
        Map<String, String> values = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) values.put(pairs[i], pairs[i + 1]);
        return tip(id, values);
    }

    private Component tip(String id, Map<String, String> values) {
        return Tooltips.build(forms.get().yaml().getStringList("tooltips." + id), values);
    }

    private String onOff(boolean on) {
        return messages.get().raw(on ? "dialog.state-on" : "dialog.state-off");
    }

    private String grid(Player player) {
        Snap snap = editor.grabber().snap(player);
        return snap.on() ? Grabber.number(snap.move()) + " / " + Grabber.number(snap.angle()) + "°" : onOff(false);
    }

    private static String coordinates(Position at) {
        return Math.round(at.x()) + " " + Math.round(at.y()) + " " + Math.round(at.z());
    }

    private static String typeName(DisplayObject object) {
        String kind = kind(object);
        return kind.equals("npc") ? NPC : Labels.readable(kind);
    }

    private static int count(YamlConfiguration config, String path) {
        Object value = YamlPaths.get(config, path);
        if (value instanceof List<?> list) return list.size();
        return value instanceof ConfigurationSection section ? section.getKeys(false).size() : 0;
    }

    private Map<String, String> facts(Player player, String name) {
        Map<String, String> facts = new HashMap<>();
        facts.put("grid", grid(player));
        facts.put("steps", String.valueOf(service.store().undoSize(ObjectService.source(player))));
        DisplayObject object = service.store().get(name);
        if (object == null) return facts;
        YamlConfiguration config = object.config();
        facts.put("name", name);
        facts.put("type", typeName(object));
        facts.put("position", coordinates(object.position()));
        facts.put("copy", service.freeName(name));
        facts.put("waypoints", String.valueOf(count(config, "path.points")));
        facts.put("reactions", String.valueOf(count(config, Reaction.KEY)));
        facts.put("equipment", String.valueOf(count(config, "equipment")));
        String content = config.getString(kind(object), "");
        facts.put("current", Labels.readable(content.split("[\\[{]", 2)[0]));
        return facts;
    }

    private String summary(YamlConfiguration config, String path, ConfigurationSection target) {
        if (target == null) return null;
        if (target.isConfigurationSection("list")) {
            return Messages.fill(forms.get().raw("tooltips.entries"), "count",
                    String.valueOf(count(config, YamlPaths.join(path, target.getString("list.path", "")))));
        }
        List<?> groups = target.getList("summary");
        if (groups != null) {
            Map<String, String> all = new HashMap<>();
            for (Map<?, ?> spec : target.getMapList("fields")) {
                all.put(String.valueOf(spec.get("key")), part(config, path, spec));
            }
            String lines = Tooltips.grouped(groups, all::get);
            return lines.isEmpty() ? null : lines;
        }
        List<String> parts = new ArrayList<>();
        int limit = forms.get().yaml().getInt("tooltips.summary-values", 2);
        for (Map<?, ?> spec : target.getMapList("fields")) {
            if (parts.size() >= limit) break;
            String part = part(config, path, spec);
            if (part != null) parts.add(part);
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private String part(YamlConfiguration config, String path, Map<?, ?> spec) {
        String key = String.valueOf(spec.get("key"));
        Object value = YamlPaths.get(config, YamlPaths.join(path, key));
        if (value == null) value = spec.get("default");
        return value == null || value.toString().isEmpty() ? null : shown(spec, key, value);
    }

    private String shown(Map<?, ?> spec, String key, Object value) {
        String label = String.valueOf(spec.get("label"));
        ConfigurationSection unit = forms.get().yaml().getConfigurationSection("units." + spec.get("unit"));
        Double number = number(String.valueOf(value));
        if (unit != null && number != null) {
            return String.format(Locale.ROOT, unit.getString("format", "%s: %s"), label,
                    Slider.shown(number * unit.getDouble("factor", 1.0D)));
        }
        String text;
        if (value instanceof Boolean flag) {
            text = onOff(flag);
        } else if (value instanceof List<?> list) {
            text = String.valueOf(list.size());
        } else if ("option".equals(spec.get("type"))) {
            text = labels().option(key, option(value));
        } else {
            text = ObjectList.shorten(Labels.shortId(stringify(value)), forms.get().yaml().getInt("state-length"));
        }
        return label + ": " + text;
    }

    private void browse(Player player, Page page, ObjectType type, boolean nearby, String search) {
        ObjectList.View next = view(player).browse(type, nearby, search)
                .resume(pages.getOrDefault(player.getUniqueId(), Map.of()));
        boolean searched = page.form().equals(Page.SEARCH);
        Page from = searched && page.parent() != null ? page.parent() : page;
        Page target = Page.push(from, new Page(null, Page.LIST, searched ? SEARCHED : "", false, 0, null));
        views.put(player.getUniqueId(), next);
        remember(player, target, next);
        render(player, target);
    }

    private void remember(Player player, Page page, ObjectList.View view) {
        listViews.computeIfAbsent(player.getUniqueId(), id -> Collections.synchronizedMap(
                new LinkedHashMap<>(16, 0.75F, true) {
                    @Override
                    protected boolean removeEldestEntry(Map.Entry<Page, ObjectList.View> eldest) {
                        return size() > REMEMBERED_LISTS;
                    }
                })).put(page, view);
    }

    private void showSearch(Player player, Page page, Component status) {
        List<DialogInput> inputs = List.of(DialogInput.text("search", messages.get().text("dialog.browse.input"))
                .initial(view(player).search()).maxLength(64).width(settings.get().dialogWidth()).build());
        List<ActionButton> buttons = List.of(button(player, label("search"), searchTip(player),
                response -> browse(player, page, null, false, text(response, "search").trim())));
        send(player, page, iconed("button.search", messages.get().text("dialog.button.search")),
                intro(status, "search"), inputs, buttons);
    }

    private void showList(Player player, Page page, Component status) {
        ObjectList.View saved = listViews.getOrDefault(player.getUniqueId(), Map.of()).get(page);
        if (saved != null && !saved.key().equals(view(player).key())) views.put(player.getUniqueId(), saved);
        ObjectList.View view = view(player);
        Position viewer = Position.of(player.getLocation());
        List<DisplayObject> all = List.copyOf(service.store().all());
        if (view.sort() != ObjectList.Sort.CHANGED) {
            showList(player, page, status, view, viewer, all, Map.of());
            return;
        }
        Path folder = plugin.getDataFolder().toPath().resolve("objects");
        Bukkit.getAsyncScheduler().runNow(plugin, task -> {
            Map<String, Long> changed = new HashMap<>();
            for (DisplayObject object : all) {
                changed.put(object.name(), folder.resolve(object.name() + ".yml").toFile().lastModified());
            }
            player.getScheduler().run(plugin, back -> showList(player, page, status, view, viewer, all, changed), null);
        });
    }

    private void showList(Player player, Page page, Component status, ObjectList.View view, Position viewer,
                          List<DisplayObject> all, Map<String, Long> changed) {
        FileConfiguration config = plugin.getConfig();
        double radius = config.getDouble("dialog.list.nearby-radius", 48.0D);
        List<DisplayObject> scoped = ObjectList.scoped(all, view, viewer, radius);
        List<DisplayObject> arranged = ObjectList.arrange(scoped, view, viewer,
                name -> changed.getOrDefault(name, 0L));
        Set<String> favorites = Favorites.of(player);
        Set<String> toggled = toggledGroups.computeIfAbsent(player.getUniqueId(), id -> ConcurrentHashMap.newKeySet());
        List<ObjectList.Row> rows = ObjectList.rows(arranged, favorites, toggled, !view.search().isEmpty());
        ObjectList.Slice<ObjectList.Row> slice = ObjectList.slice(rows, view.page(),
                config.getInt("dialog.browse.per-page", 12));
        remember(player, page, view.page(slice.page()));
        views.put(player.getUniqueId(), view.page(slice.page()));
        pages.computeIfAbsent(player.getUniqueId(), id -> new ConcurrentHashMap<>()).put(view.key(), slice.page());
        int width = width("dialog.browse.button-width", 200);
        int nameLength = config.getInt("dialog.browse.name-length", 22);

        List<ActionButton> buttons = new ArrayList<>();
        for (String id : ObjectList.controls(slice.page(), slice.pages(), arranged.isEmpty())) {
            if (id.equals("search")) {
                Component search = view.search().isEmpty() ? label(id)
                        : iconed("button.search", messages.get().text("dialog.list.new-search"));
                buttons.add(open(player, page, width, search, searchTip(player), Page.SEARCH));
                continue;
            }
            Component label = id.equals("sort")
                    ? iconed("button.sort", messages.get().text("dialog.list.sort",
                    "sort", messages.get().raw("dialog.list.sorts." + view.sort().name().toLowerCase(Locale.ROOT))))
                    : label(id);
            Component tooltip = id.equals("sort")
                    ? tip("button.sort", "sort",
                    messages.get().raw("dialog.list.sorts." + view.sort().name().toLowerCase(Locale.ROOT)))
                    : tip("button." + id, "page", String.valueOf(slice.page() + 1),
                    "pages", String.valueOf(slice.pages()));
            buttons.add(button(player, label, width, tooltip, response -> {
                ObjectList.View current = view(player);
                views.put(player.getUniqueId(), switch (id) {
                    case "previous" -> current.page(Math.floorMod(current.page() - 1, slice.pages()));
                    case "next" -> current.page(Math.floorMod(current.page() + 1, slice.pages()));
                    default -> current.nextSort();
                });
                render(player, page);
            }));
        }
        boolean choosing = selecting.contains(player.getUniqueId());
        if (view.type() == ObjectType.NPC && !choosing) {
            buttons.add(button(player, label("newnpc"), width, tip("button.newnpc"), response -> {
                spawnDrafts.put(player.getUniqueId(), new HashMap<>());
                render(player, Page.push(page, Page.of(null, Page.SPAWN)));
            }));
        }
        if (!arranged.isEmpty()) buttons.add(selectControl(player, page, width));
        int columns = columns("dialog.browse.columns");
        if (choosing && !arranged.isEmpty() && rows.stream().noneMatch(ObjectList.Row::header)) {
            buttons.add(selectAll(player, page, arranged, width));
        }
        Map<String, Integer> totals = totals(player);
        for (ObjectList.Row row : slice.entries()) {
            if (row.header()) {
                while (buttons.size() % columns != 0) buttons.add(spacer(player, page, width));
                buttons.add(groupHeader(player, page, row, width, totals.getOrDefault(row.group(), row.count())));
                if (choosing) buttons.add(selectGroup(player, page, row, width));
                boolean named = !row.group().isEmpty() && !row.group().equals(ObjectList.FAVORITES);
                if (!choosing && named && groups != null) {
                    buttons.add(button(player, label("groupvisible"), width, tip("button.groupvisible"),
                            response -> render(player, Page.push(page,
                                    new Page(null, Page.GROUP_VISIBLE, row.group(), false, 0, null)))));
                }
                boolean export = !choosing && row.open() && packs != null && named;
                if (export) {
                    List<String> members = service.store().all().stream()
                            .filter(object -> Groups.of(object.config()).equals(row.group()))
                            .map(DisplayObject::name).toList();
                    buttons.add(exportPack(player, page, width, "exportgroup", members, row.group(),
                            "group", row.group(), "count", String.valueOf(members.size())));
                }
                while (buttons.size() % columns != 0) buttons.add(spacer(player, page, width));
                continue;
            }
            DisplayObject object = row.object();
            String name = object.name();
            String shown = ObjectList.shorten(name, nameLength);
            if (favorites.contains(name)) {
                shown = Messages.fill(messages.get().raw("dialog.browse.favorite"), "name", shown);
            }
            double distance = ObjectList.distance(object, viewer);
            Component label = Double.isFinite(distance)
                    ? messages.get().text("dialog.browse.entry", "name", shown,
                    "distance", String.valueOf(Math.round(distance)))
                    : messages.get().text("dialog.browse.entry-elsewhere", "name", shown,
                    "world", StateLine.escape(labels().world(object.position().world(), mainWorld(),
                            config.getInt("dialog.browse.world-length", 10))));
            Position at = object.position();
            Map<String, String> values = new HashMap<>();
            values.put("type", typeName(object));
            values.put("world", at.world());
            values.put("position", coordinates(at));
            String group = Groups.of(object.config());
            values.put("group", group.isEmpty() ? messages.get().raw("dialog.group.none") : group);
            if (Double.isFinite(distance)) values.put("distance", String.valueOf(Math.round(distance)));
            if (choosing) {
                boolean chosen = selection.contains(player.getUniqueId(), name);
                Component box = messages.get().text(chosen ? "dialog.selection.checked" : "dialog.selection.unchecked")
                        .append(label);
                buttons.add(button(player, box, width, tip(chosen ? "selection.unselect" : "selection.select", values),
                        response -> {
                            selection.toggle(player.getUniqueId(), name);
                            render(player, page);
                        }));
                continue;
            }
            buttons.add(button(player, iconed("type." + kind(object), label), width, tip("object", values),
                    response -> render(player, Page.push(page, objectPage(name)))));
        }

        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        String empty = arranged.isEmpty() ? ObjectList.empty(view, radius, messages.get()::raw) : null;
        body.add(DialogBody.plainMessage(TextFormat.parse(empty != null ? empty
                        : ObjectList.header(view, slice, messages.get()::raw)),
                settings.get().dialogWidth()));
        send(player, page, messages.get().text("dialog.home.title"), body, List.of(), buttons,
                columns("dialog.browse.columns"));
    }

    private Component groupSaved(Page page, List<Field> fields, Component saved) {
        DisplayObject object = service.store().get(page.object());
        if (object == null || fields.stream().noneMatch(field -> field.initial() instanceof GroupChoice)) return saved;
        String group = Groups.of(object.config());
        return messages.get().text("dialog.status.saved-group", "group",
                StateLine.escape(group.isEmpty() ? messages.get().raw("dialog.group.none") : group));
    }

    private Map<String, Integer> totals(Player player) {
        Map<String, Integer> totals = new HashMap<>();
        for (DisplayObject object : service.store().all()) totals.merge(Groups.of(object.config()), 1, Integer::sum);
        Set<String> favorites = Favorites.of(player);
        totals.put(ObjectList.FAVORITES, (int) favorites.stream().filter(name -> service.store().get(name) != null)
                .count());
        return totals;
    }

    private ActionButton spacer(Player player, Page page, int width) {
        return button(player, Component.empty(), width, null, response -> render(player, page));
    }

    private ActionButton selectAll(Player player, Page page, List<DisplayObject> arranged, int width) {
        List<String> names = arranged.stream().map(DisplayObject::name).toList();
        boolean all = names.stream().allMatch(name -> selection.contains(player.getUniqueId(), name));
        long chosen = names.stream().filter(name -> selection.contains(player.getUniqueId(), name)).count();
        Component label = messages.get().text(all ? "dialog.selection.results-all" : "dialog.selection.results-some",
                "count", String.valueOf(names.size()), "chosen", String.valueOf(chosen));
        return button(player, label, width, tip(all ? "selection.unselectresults" : "selection.selectresults",
                "count", String.valueOf(names.size())), response -> {
            if (all) selection.remove(player.getUniqueId(), names);
            else selection.add(player.getUniqueId(), names);
            render(player, page);
        });
    }

    private ActionButton groupHeader(Player player, Page page, ObjectList.Row row, int width, int total) {
        String group = row.group();
        String id = group.equals(ObjectList.FAVORITES) ? "favorites" : group.isEmpty() ? "none" : "named";
        String count = String.valueOf(row.count());
        String text = (row.open() ? "dialog.group.open" : "dialog.group.closed") + (total > row.count() ? "-part" : "");
        Component label = messages.get().text(text, "group", groupLabel(group), "count", count,
                "total", String.valueOf(total));
        Component tooltip = tip("group." + (row.open() ? "open" : "closed"), "group", groupLabel(group),
                "count", count);
        return button(player, iconed("group." + id, label), width, tooltip, response -> {
            Set<String> toggled = toggledGroups.computeIfAbsent(player.getUniqueId(),
                    key -> ConcurrentHashMap.newKeySet());
            if (!toggled.add(group)) toggled.remove(group);
            render(player, page);
        });
    }

    private String groupLabel(String group) {
        if (group.equals(ObjectList.FAVORITES)) return messages.get().raw("dialog.group.favorites");
        if (group.isEmpty()) return messages.get().raw("dialog.group.none");
        String name = StateLine.escape(group);
        if (groups == null || groups.rule(group).plain()) return name;
        return Messages.fill(messages.get().raw(groups.hidden(group) ? "dialog.group.hidden" : "dialog.group.timed"),
                "group", name);
    }

    private void showGroupVisible(Player player, Page page, Component status) {
        String group = page.path();
        GroupVisibility.Rule rule = groups.rule(group);
        GroupSchedule schedule = rule.schedule();
        int width = settings.get().dialogWidth();
        long count = service.store().all().stream().filter(object -> Groups.of(object.config()).equals(group)).count();
        List<DialogInput> inputs = new ArrayList<>();
        inputs.add(DialogInput.bool("visible", messages.get().text("dialog.groupvisible.visible"))
                .initial(rule.visible()).build());
        inputs.add(DialogInput.text("dates", messages.get().text("dialog.groupvisible.dates")).width(width)
                .initial(schedule.datesText()).build());
        inputs.add(DialogInput.bool("yearly", messages.get().text("dialog.groupvisible.yearly"))
                .initial(schedule.from() == null || schedule.yearly()).build());
        for (DayOfWeek day : DayOfWeek.values()) {
            inputs.add(DialogInput.bool(dayKey(day), messages.get().text("dialog.groupvisible.day",
                            "day", messages.get().raw("dialog.weekdays." + dayKey(day))))
                    .initial(schedule.days().isEmpty() || schedule.days().contains(day)).build());
        }
        inputs.add(DialogInput.text("time", messages.get().text("dialog.groupvisible.time")).width(width)
                .initial(schedule.timesText()).build());

        List<ActionButton> buttons = List.of(button(player, label("save"),
                tip("button.groupvisible-save", "group", group), view -> {
            String dates = text(view, "dates").trim();
            String time = text(view, "time").trim();
            LocalDate[] range = dates.isEmpty() ? null : GroupSchedule.parseDates(dates, LocalDate.now().getYear());
            LocalTime[] hours = time.isEmpty() ? null : GroupSchedule.parseTimes(time);
            if (!dates.isEmpty() && range == null) {
                render(player, page, messages.get().text("dialog.groupvisible.bad-dates",
                        "value", StateLine.escape(dates)));
                return;
            }
            if (!time.isEmpty() && hours == null) {
                render(player, page, messages.get().text("dialog.groupvisible.bad-time",
                        "value", StateLine.escape(time)));
                return;
            }
            Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
            for (DayOfWeek day : DayOfWeek.values()) {
                if (Boolean.TRUE.equals(view.getBoolean(dayKey(day)))) days.add(day);
            }
            if (days.size() == DayOfWeek.values().length) days.clear();
            Boolean visible = view.getBoolean("visible");
            Boolean yearly = view.getBoolean("yearly");
            boolean every = !Boolean.FALSE.equals(yearly) && !GroupSchedule.hasYear(dates);
            GroupSchedule next = GroupSchedule.NONE.dates(range, every).days(days).times(hours);
            groups.set(group, new GroupVisibility.Rule(!Boolean.FALSE.equals(visible), next));
            Bukkit.getAsyncScheduler().runNow(plugin, task -> groups.save());
            render(player, page, messages.get().text("dialog.groupvisible.saved",
                    "state", StateLine.escape(visibilityState(group))));
        }));

        LocalDateTime now = LocalDateTime.now();
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        body.add(DialogBody.plainMessage(joined(List.of(
                messages.get().text("dialog.groupvisible.now", "state", StateLine.escape(visibilityState(group)),
                        "count", String.valueOf(count)),
                messages.get().text("dialog.groupvisible.clock",
                        "day", messages.get().raw("dialog.weekdays." + dayKey(now.getDayOfWeek())),
                        "date", now.format(DateTimeFormatter.ofPattern("dd.MM.", Locale.ROOT)),
                        "time", now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))),
                messages.get().text("dialog.groupvisible.hint"))), width));
        send(player, page, iconed("form.group", messages.get().text("dialog.groupvisible.title", "group", group)),
                body, inputs, buttons);
    }

    private String visibilityState(String group) {
        GroupVisibility.Rule rule = groups.rule(group);
        String key = !rule.visible() ? "off" : rule.schedule().empty() ? "shown"
                : groups.hidden(group) ? "timed-hidden" : "timed-shown";
        return messages.get().raw("dialog.groupvisible.states." + key);
    }

    private static String dayKey(DayOfWeek day) {
        return day.name().toLowerCase(Locale.ROOT);
    }

    private ObjectList.View view(Player player) {
        return views.computeIfAbsent(player.getUniqueId(), id -> ObjectList.View.start(
                        ObjectList.Sort.parse(plugin.getConfig().getString("dialog.list.default-sort", "distance")))
                .world(plugin.getConfig().getBoolean("dialog.browse.world-only", false)));
    }

    private int columns(String path) {
        return Math.max(1, plugin.getConfig().getInt(path, 2));
    }

    private int width(String path, int fallback) {
        return Math.max(1, Math.min(1024, plugin.getConfig().getInt(path, fallback)));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        views.remove(event.getPlayer().getUniqueId());
        pages.remove(event.getPlayer().getUniqueId());
        toggledGroups.remove(event.getPlayer().getUniqueId());
        listViews.remove(event.getPlayer().getUniqueId());
        selecting.remove(event.getPlayer().getUniqueId());
        finished.remove(event.getPlayer().getUniqueId());
        selection.clear(event.getPlayer().getUniqueId());
        anchors.remove(event.getPlayer().getUniqueId());
        opened.remove(event.getPlayer().getUniqueId());
        drafts.remove(event.getPlayer().getUniqueId());
        lineSpecs.remove(event.getPlayer().getUniqueId());
        spawnDrafts.remove(event.getPlayer().getUniqueId());
        emotePicks.remove(event.getPlayer().getUniqueId());
        skinHeads.remove(event.getPlayer().getUniqueId());
    }

    private void showCreate(Player player, Page page, Component status) {
        List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
        for (String content : List.of("TEXT", "ITEM", "BLOCK", "IMAGE", NPC, MENU)) {
            String id = content.toLowerCase(Locale.ROOT);
            options.add(SingleOptionDialogInput.OptionEntry.create(content,
                    iconed("type." + id, messages.get().text("dialog.content." + id)), options.isEmpty()));
        }
        List<DialogInput> inputs = List.of(
                DialogInput.text("name", label("name")).width(settings.get().dialogWidth()).build(),
                DialogInput.singleOption("content", label("type"), options)
                        .width(settings.get().dialogWidth()).build());

        List<ActionButton> buttons = new ArrayList<>();
        Position anchor = anchors.get(player.getUniqueId());
        buttons.add(button(player, label("create"),
                tip("button.create", "position", coordinates(anchor != null ? anchor : inFront(player))), view -> {
            String name = text(view, "name").trim().toLowerCase(Locale.ROOT);
            String content = text(view, "content");
            Replies replies = new Replies(player);
            Consumer<ObjectStore.Result> then = result -> player.getScheduler().run(plugin, task -> {
                if (result == ObjectStore.Result.OK) {
                    render(player, Page.push(page.parent(), objectPage(name)), good(heard(replies)));
                } else {
                    render(player, page, bad(heard(replies)));
                }
            }, null);
            Position at = anchor != null ? anchor : inFront(player);
            if (content.equals(NPC)) service.createNpc(replies.sender(), name, null, at, then);
            else if (content.equals(MENU)) service.createMenu(replies.sender(), name, at, then);
            else service.create(replies.sender(), name, content, at, then);
        }));
        buttons.add(button(player, label("spawn"), tip("button.spawn"), view -> {
            Map<String, String> draft = new HashMap<>();
            String typed = text(view, "name").trim().toLowerCase(Locale.ROOT);
            if (!typed.isEmpty()) draft.put("name", typed);
            spawnDrafts.put(player.getUniqueId(), draft);
            render(player, Page.push(page, Page.of(null, Page.SPAWN)));
        }));
        if (page.parent() == null) buttons.add(objectsButton(player, page));
        send(player, page, messages.get().text("dialog.create-title"), intro(status, "create"), inputs, buttons);
    }

    private void showEditor(Player player, Page page, Component status) {
        Snap snap = editor.grabber().snap(player);
        List<DialogInput> inputs = List.of(
                DialogInput.bool("snap", messages.get().text("dialog.editor.snap")).initial(snap.on()).build(),
                steps("move", settings.get().snapMoveSteps(), snap.move()),
                steps("angle", settings.get().snapAngleSteps(), snap.angle()),
                DialogInput.bool("world", messages.get().text("dialog.editor.world"))
                        .initial(view(player).world()).build());
        List<ActionButton> buttons = List.of(button(player, label("save"),
                tip("button.settings", "grid", grid(player)), view -> {
            Boolean on = view.getBoolean("snap");
            Double move = number(text(view, "move"));
            Double angle = number(text(view, "angle"));
            Boolean world = view.getBoolean("world");
            if (world != null) views.put(player.getUniqueId(), view(player).world(world));
            editor.grabber().snap(player, new Snap(on == null ? snap.on() : on,
                    move == null ? snap.move() : move, angle == null ? snap.angle() : angle));
            render(player, page, messages.get().text("dialog.status.saved"));
        }));
        send(player, page, iconed("button.editor", messages.get().text("dialog.editor.title")),
                intro(status, "editor"), inputs, buttons);
    }

    private void showTemplates(Player player, Page page, Component status) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Templates.Template template : templates.all()) {
            buttons.add(button(player, iconed("button.template", Component.text(template.label())),
                    tip("template", "count", String.valueOf(template.reactions().size())),
                    view -> change(player, page, config -> Templates.apply(config, template),
                            (result, outcome) -> render(player, page.parent(), outcome))));
        }
        if (templates.all().stream().anyMatch(template -> templates.removable(template.name()))) {
            buttons.add(button(player, iconed("button.delete", messages.get().text("dialog.deletetemplate")),
                    tip("button.deletetemplate", "count", String.valueOf(templates.all().stream()
                            .filter(template -> templates.removable(template.name())).count())),
                    view -> render(player, Page.push(page, Page.of(page.object(), Page.DELETE_TEMPLATE)))));
        }
        if (buttons.isEmpty()) {
            buttons.add(button(player, label("refresh"), tip("button.refresh"), view -> render(player, page)));
        }
        send(player, page, iconed("form.templates",
                        messages.get().text("dialog.templates-title", "name", page.object())),
                intro(status, "templates"), List.of(), buttons);
    }

    private void showDeleteTemplate(Player player, Page page, Component status) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Templates.Template template : templates.all()) {
            if (!templates.removable(template.name())) continue;
            buttons.add(button(player, iconed("button.delete", Component.text(template.label())),
                    tip("removetemplate", "count", String.valueOf(template.reactions().size())), view -> {
                Replies replies = new Replies(player);
                deleteTemplate(replies.sender(), template.name(), deleted -> player.getScheduler().run(plugin,
                        task -> render(player, page, deleted ? good(heard(replies)) : bad(heard(replies))), null));
            }));
        }
        if (buttons.isEmpty()) {
            buttons.add(button(player, label("refresh"), tip("button.refresh"), view -> render(player, page)));
        }
        send(player, page, iconed("form.templates", messages.get().text("dialog.deletetemplate-title")),
                intro(status, "deletetemplate"), List.of(), buttons);
    }

    public void deleteTemplate(CommandSender sender, String template, Consumer<Boolean> then) {
        service.run(() -> {
            Templates.Removal removal = templates.delete(template);
            messages.get().send(sender, switch (removal) {
                case DELETED -> "template.deleted";
                case SHIPPED -> "template.shipped";
                case UNKNOWN -> "template.unknown";
                case FAILED -> "template.delete-failed";
            }, "name", template);
            if (then != null) then.accept(removal == Templates.Removal.DELETED);
        });
    }

    private void showSaveTemplate(Player player, Page page, Component status) {
        List<DialogInput> inputs = List.of(
                DialogInput.text("name", label("name")).width(settings.get().dialogWidth()).build());
        List<ActionButton> buttons = List.of(button(player, label("save"),
                tip("button.savetemplate", facts(player, page.object())), view -> {
            Replies replies = new Replies(player);
            saveTemplate(replies.sender(), text(view, "name").trim().toLowerCase(Locale.ROOT), page.object(),
                    saved -> player.getScheduler().run(plugin, task -> {
                        if (saved) render(player, page.parent(), good(heard(replies)));
                        else render(player, page, bad(heard(replies)));
                    }, null));
        }));
        send(player, page, iconed("form.savetemplate",
                        messages.get().text("dialog.savetemplate-title", "name", page.object())),
                intro(status, "savetemplate", "name", page.object()), inputs, buttons);
    }

    public void saveTemplate(CommandSender sender, String template, String object, Consumer<Boolean> then) {
        service.run(() -> {
            DisplayObject found = service.store().get(object);
            List<Map<?, ?>> reactions = found == null ? List.of() : found.config().getMapList(Reaction.KEY);
            String key = null;
            boolean saved = false;
            if (found == null) {
                messages.get().send(sender, "object.unknown", "name", object);
            } else if (!Templates.validName(template)) {
                key = "template.bad-name";
            } else if (reactions.isEmpty()) {
                messages.get().send(sender, "template.empty", "name", object);
            } else {
                try {
                    saved = templates.save(template, reactions);
                    key = saved ? "template.saved" : "template.failed";
                } catch (IOException exception) {
                    key = "template.failed";
                }
            }
            if (key != null) messages.get().send(sender, key, "name", template);
            if (then != null) then.accept(saved);
        });
    }

    private DialogInput steps(String id, List<Double> values, double current) {
        double selected = values.contains(current) ? current : values.get(0);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        for (double value : values) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(Grabber.number(value),
                    messages.get().text("dialog.editor." + id + "-value", "value", Grabber.number(value)),
                    value == selected));
        }
        return DialogInput.singleOption(id, messages.get().text("dialog.editor." + id), entries)
                .width(settings.get().dialogWidth()).build();
    }

    private ActionButton editorButton(Player player, Page page) {
        return button(player, label("editor"), tip("button.editor", "grid", grid(player)),
                view -> render(player, Page.push(page, Page.of(null, Page.EDITOR))));
    }

    private ActionButton objectsButton(Player player, Page page) {
        return button(player, label("objects"), tip("button.objects"),
                view -> render(player, Page.push(page, Page.home())));
    }

    public Position inFront(Player player) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();
        double wanted = settings.get().spawnDistance();
        RayTraceResult hit = player.getWorld().rayTraceBlocks(eye, direction, wanted, FluidCollisionMode.NEVER, true);
        double reach = Placement.clear(wanted, hit == null ? null : eye.toVector().distance(hit.getHitPosition()),
                settings.get().createWallGap());
        Vector target = eye.toVector().add(direction.multiply(reach));
        float yaw = (float) Math.floorMod(Math.round(player.getYaw()) + 180, 360);
        return new Position(player.getWorld().getName(), target.getX(), target.getY(), target.getZ(), yaw, 0.0F);
    }

    private void show(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            messages.get().send(player, "object.unknown", "name", page.object());
            Page rest = page.without(page.object());
            if (rest != null) render(player, rest);
            return;
        }
        ConfigurationSection form = forms.get().yaml().getConfigurationSection("screens." + page.form());
        if (form == null) return;
        if (ATTACH_FORM.equals(form.getString("custom"))) {
            showAttach(player, page, object, status);
            return;
        }
        if (MENU_ATTACH_FORM.equals(form.getString("custom"))) {
            showMenuAttach(player, page, object, form, status);
            return;
        }
        YamlConfiguration config = object.config();
        if (!page.path().isEmpty() && page.item() && YamlPaths.get(config, page.path()) == null) {
            render(player, page.parent());
            return;
        }

        List<Field> fields = new ArrayList<>();
        List<DialogInput> inputs = new ArrayList<>();
        String trigger = reaction(config, page, "trigger");
        String effect = reaction(config, page, "effect");
        String target = reaction(config, page, "target");
        String kind = buttonKind(config, page);
        String clickAction = buttonAction(config, page);
        Map<String, Object> draft = drafts.remove(player.getUniqueId());
        List<Field> previews = new ArrayList<>();
        EmotePicker.Mode pickMode = EmotePicker.Mode.REACTION;
        List<Field> sounds = new ArrayList<>();
        List<Field> skinFields = new ArrayList<>();
        List<LineSpec> sheets = new ArrayList<>();
        for (Map<?, ?> spec : form.getMapList("fields")) {
            if (!FieldFilter.fits(spec, trigger, effect, target, kind, clickAction)) continue;
            if (!FieldFilter.shows(spec, kind(object).toUpperCase(Locale.ROOT))) continue;
            if (spec.containsKey("emotes") && emotes(object).isEmpty()) continue;
            int before = fields.size();
            input(object, config, page, standard(spec, trigger), "f" + fields.size(), fields, inputs, draft);
            if (EMOTE_PREVIEW.equals(spec.get("preview")) && fields.size() > before) {
                previews.add(fields.get(before));
                pickMode = EmotePicker.mode(spec);
            }
            if (SOUND_PREVIEW.equals(spec.get("preview")) && fields.size() > before) sounds.add(fields.get(before));
            if (SKIN_PREVIEW.equals(spec.get("preview")) && fields.size() > before) skinFields.add(fields.get(before));
            if ("lines".equals(spec.get("type")) && fields.size() > before) {
                sheets.add(new LineSpec(fields.get(before).path(), String.valueOf(spec.get("label")),
                        Boolean.TRUE.equals(spec.get("mini")), spec.get("split") instanceof String token ? token : ""));
            }
        }

        List<ActionButton> buttons = new ArrayList<>();
        if (!fields.isEmpty()) {
            buttons.add(button(player, label("save"), tip("button.save", "count", String.valueOf(fields.size())),
                    view -> edit(player, page, fields, view, null, saved -> {
                        if (saved != null) finished.add(player.getUniqueId());
                        show(player, page, saved != null ? groupSaved(page, fields, saved)
                                : messages.get().text("dialog.status.unchanged"));
                    })));
        }
        if (!previews.isEmpty()) buttons.add(emotesButton(player, page, fields, previews.get(0), pickMode));
        if (!sounds.isEmpty()) buttons.add(soundButton(player, page, fields, sounds.get(0)));
        if (!skinFields.isEmpty()) buttons.add(skinButton(player, page, fields, skinFields.get(0)));
        for (LineSpec sheet : sheets) buttons.add(linesButton(player, page, fields, sheet, sheets.size() == 1));
        links(player, object, page, form, config, fields, buttons);
        boolean root = page.path().isEmpty() && page.form().equals(rootForm(object));
        if (root && (object.type() == ObjectType.NPC || object.type() == ObjectType.MODEL)) {
            hologramButtons(player, page, object, fields, buttons);
        }
        entries(player, page, form, config, fields, buttons);
        for (String key : List.of("actions", "object-actions")) {
            for (String action : form.getStringList(key)) buttons.add(action(player, page, action, fields));
        }
        if (page.item()) itemButtons(player, page, fields, buttons);

        if (buttons.isEmpty()) {
            buttons.add(button(player, label("refresh"), tip("button.refresh"), view -> show(player, page, null)));
        }
        if (root && page.parent() == null) buttons.add(objectsButton(player, page));

        Component title = TextFormat.parse(Messages.fill(form.getString("title", page.form()), "name", object.name()));
        List<DialogBody> body = body(object, page, form, status);
        ItemStack head = skinHeads.remove(player.getUniqueId());
        if (head != null) body.add(0, DialogBody.item(head).showDecorations(false).build());
        send(player, page, iconed(root ? "type." + kind(object) : "form." + page.form(), title),
                body, inputs, buttons);
    }

    private String countdownPreview(YamlConfiguration config, Page page) {
        if (!(YamlPaths.get(config, page.path()) instanceof ConfigurationSection section)) return null;
        Countdown countdown = Countdown.read(section.getValues(false));
        if (!countdown.valid()) return messages.get().raw("countdown.preview-invalid");
        return countdown.needsViewer() ? messages.get().raw("countdown.waiting")
                : TextFormat.plain(Countdowns.preview(section.getValues(false)));
    }

    static void showCountdown(YamlConfiguration config, String token) {
        List<?> pages = config.getList(Pages.KEY);
        if (pages != null && !pages.isEmpty()) {
            if (String.valueOf(pages).contains(token)) return;
            List<Object> changed = new ArrayList<>(pages);
            Object first = changed.get(0);
            if (first instanceof Map<?, ?> map) {
                Map<Object, Object> page = new LinkedHashMap<>(map);
                page.put("text", withToken(page.get("text"), token));
                changed.set(0, page);
            } else {
                changed.set(0, withToken(first, token));
            }
            config.set(Pages.KEY, changed);
            return;
        }
        List<String> lines = withToken(config.isList("text") ? config.getList("text") : config.getString("text"), token);
        if (!lines.equals(config.getStringList("text"))) config.set("text", lines);
    }

    private static List<String> withToken(Object raw, String token) {
        List<String> lines = new ArrayList<>();
        if (raw instanceof List<?> list) list.forEach(line -> lines.add(String.valueOf(line)));
        else if (raw != null && !String.valueOf(raw).isEmpty()) lines.add(String.valueOf(raw));
        if (lines.stream().noneMatch(line -> line.contains(token))) lines.add(token);
        return lines;
    }

    private Map<?, ?> standard(Map<?, ?> spec, String trigger) {
        if (!(spec.get("label") instanceof String label) || !label.contains("{standard}")) return spec;
        LifeSettings life = LifeSettings.read(plugin.getConfig());
        double range = switch (trigger) {
            case "LOOK", "LOOK_AWAY" -> life.lookRange();
            case "NEAR", "LEAVE" -> life.nearRadius();
            case "IDLE" -> life.idleRadius();
            default -> life.clickRange();
        };
        Map<Object, Object> filled = new LinkedHashMap<>(spec);
        filled.put("label", Messages.fill(label, "standard", Slider.shown(range)));
        return filled;
    }

    private static String reaction(YamlConfiguration config, Page page, String key) {
        Object value = YamlPaths.get(config, YamlPaths.join(page.path(), key));
        return value == null ? "" : String.valueOf(value).toUpperCase(Locale.ROOT).replace('-', '_');
    }

    private static String buttonKind(YamlConfiguration config, Page page) {
        String kind = reaction(config, page, "kind");
        return kind.isEmpty() ? MenuSpec.Kind.TEXT.name() : kind;
    }

    private static String buttonAction(YamlConfiguration config, Page page) {
        return MenuSpec.Action.parse(reaction(config, page, "action")).name();
    }

    private List<Emote> emotes(DisplayObject object) {
        return object.type() == ObjectType.NPC
                ? EmoteSupport.supported(EmoteSupport.entity(object.config()), plugin.getConfig())
                : List.of();
    }

    private boolean rigged(DisplayObject object) {
        return human(object) && object.config().getBoolean("rig.enabled", false)
                && !plugin.getConfig().getString("npc.rig.mineskin-key", "").isBlank();
    }

    private static boolean human(DisplayObject object) {
        return object.type() == ObjectType.NPC && EmoteSupport.entity(object.config()).equals("player");
    }

    private Labels labels() {
        return new Labels(messages.get().yaml());
    }

    private static String mainWorld() {
        return Bukkit.getWorlds().get(0).getName();
    }

    private List<DialogBody> intro(Component status, String form, String... replacements) {
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        List<Component> lines = forms.get().yaml().getStringList("intros." + form).stream()
                .map(line -> TextFormat.parse(Messages.fill(line, replacements)))
                .toList();
        if (!lines.isEmpty()) body.add(DialogBody.plainMessage(joined(lines), settings.get().dialogWidth()));
        return body;
    }

    private static Component joined(List<Component> lines) {
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private List<DialogBody> body(DisplayObject object, Page page, ConfigurationSection form, Component status) {
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));

        YamlConfiguration config = object.config();
        Position at = object.position();
        StateLine state = new StateLine(messages.get().raw("dialog.state-on"), messages.get().raw("dialog.state-off"),
                messages.get().raw("dialog.state-none"), forms.get().yaml().getInt("state-length"));
        List<Component> lines = new ArrayList<>();
        int length = forms.get().yaml().getInt("state-length");
        for (String line : form.getStringList("state")) {
            lines.add(TextFormat.parse(state.fill(line, key -> switch (key) {
                case "kind" -> kind(object);
                case "world" -> at.world();
                case "x" -> at.x();
                case "y" -> at.y();
                case "z" -> at.z();
                case "countdown-preview" -> countdownPreview(config, page);
                case "countdown-token" -> Countdowns.token(object.name(), YamlPaths.last(page.path()));
                default -> YamlPaths.get(config, YamlPaths.join(page.path(), key));
            }, (key, value) -> labels().state(key, value, mainWorld(), length))));
        }
        if (stats != null && stats.enabled() && page.form().equals(rootForm(object))) {
            ObjectStats.Summary summary = stats.summary(ObjectStats.root(object, service.store()::get));
            lines.add(messages.get().text("dialog.stats", "looks", String.valueOf(summary.week().looks()),
                    "clicks", String.valueOf(summary.week().clicks()),
                    "players", String.valueOf(summary.week().players()),
                    "total", String.valueOf(summary.total().looks())));
        }

        lines.addAll(scopeLines(object, page, form));

        ItemStack shown = preview(object);
        boolean bare = object.type() == ObjectType.NPC;
        if (forms.get().yaml().getStringList("equipment-screens").contains(page.form())) {
            List<ItemStack> worn = worn(config);
            if (!worn.isEmpty()) {
                shown = bundle(worn);
                bare = false;
                lines.add(Component.join(JoinConfiguration.commas(true), worn.stream()
                        .map(item -> Component.translatable(item.translationKey())).toList()));
            }
        }
        if (bare) {
            if (!lines.isEmpty()) {
                body.add(DialogBody.plainMessage(joined(lines), forms.get().yaml().getInt("state-width")));
            }
            return body;
        }
        var item = DialogBody.item(shown).showDecorations(false);
        if (!lines.isEmpty()) {
            item = item.description(DialogBody.plainMessage(joined(lines), forms.get().yaml().getInt("state-width")));
        }
        body.add(item.build());
        return body;
    }

    private static List<ItemStack> worn(YamlConfiguration config) {
        List<ItemStack> worn = new ArrayList<>();
        ConfigurationSection equipment = config.getConfigurationSection("equipment");
        if (equipment == null) return worn;
        for (String slot : equipment.getKeys(false)) {
            ItemStack item = HologramEngine.item(equipment.getString(slot, ""));
            if (!item.isEmpty()) worn.add(item);
        }
        return worn;
    }

    private static ItemStack bundle(List<ItemStack> content) {
        ItemStack bundle = new ItemStack(Material.BUNDLE);
        bundle.editMeta(BundleMeta.class, meta -> meta.setItems(content));
        return bundle;
    }

    private ItemStack preview(DisplayObject object) {
        YamlConfiguration config = object.config();
        String kind = kind(object);
        ItemStack stack = switch (kind) {
            case "item" -> HologramEngine.item(config.getString("item", ""));
            case "block" -> stack(placed(config.getString("block", "")));
            case "npc" -> {
                String entity = config.getString("entity", "minecraft:player").toLowerCase(Locale.ROOT);
                yield stack(Material.matchMaterial(entity.endsWith("player")
                        ? forms.get().raw("preview.npc") : entity + "_spawn_egg"));
            }
            default -> stack(Material.matchMaterial(forms.get().raw("preview." + kind)));
        };
        if (!stack.isEmpty()) return stack;
        Material fallback = Material.matchMaterial(forms.get().raw("preview.fallback"));
        return new ItemStack(fallback == null || !fallback.isItem() ? Material.BARRIER : fallback);
    }

    private static Material placed(String block) {
        try {
            return Bukkit.createBlockData(block).getPlacementMaterial();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static ItemStack stack(Material material) {
        return material == null || material.isAir() || !material.isItem() ? ItemStack.empty() : new ItemStack(material);
    }

    private record Choice(String selected, double factor) {
    }

    private void input(DisplayObject object, YamlConfiguration config, Page page, Map<?, ?> spec, String id,
                       List<Field> fields, List<DialogInput> inputs, Map<String, Object> draft) {
        String type = String.valueOf(spec.get("type"));
        String path = YamlPaths.join(page.path(), String.valueOf(spec.get("key")));
        boolean drafted = draft != null && draft.containsKey(path) && DRAFTED.contains(type)
                && !(spec.get("range") instanceof List<?>);
        int before = fields.size();
        input(object, config, page, spec, id, fields, inputs, type, path,
                drafted ? draft.get(path) : type.equals("preset") ? KEEP : YamlPaths.get(config, path));
        if (drafted && fields.size() > before) {
            Field field = fields.get(before);
            fields.set(before, new Field(field.id(), field.path(), field.base(), field.type(), DRAFT));
        }
    }

    private void input(DisplayObject object, YamlConfiguration config, Page page, Map<?, ?> spec, String id,
                       List<Field> fields, List<DialogInput> inputs, String type, String path, Object given) {
        Object current = given;
        if (current == null) current = spec.get("default");
        String hint = forms.get().yaml()
                .getString("tooltips.fields." + String.valueOf(spec.get("key")).replace('.', '-'));
        Component label = TextFormat.parse(spec.get("label") + (hint == null ? ""
                : Messages.fill(forms.get().raw("tooltips.field-hint"), "hint", hint)));
        int width = settings.get().dialogWidth();

        if (spec.get("range") instanceof List<?> range && range.size() == 3) {
            slider(spec, range, id, path, page.path(), type, label, YamlPaths.get(config, path), fields, inputs);
            return;
        }
        switch (type) {
            case "bool" -> {
                boolean value = Boolean.parseBoolean(String.valueOf(current));
                inputs.add(DialogInput.bool(id, label).initial(value).build());
                fields.add(new Field(id, path, page.path(), type, value));
            }
            case "color" -> color(id, path, page.path(), label, stringify(current), fields, inputs,
                    spec.get("presets") instanceof String set ? "-" + set : "");
            case "option", "preset" -> {
                List<String> values = new ArrayList<>();
                boolean emoting = spec.containsKey("emotes");
                boolean clips = spec.containsKey("clips");
                boolean pictures = spec.containsKey("images");
                boolean menuPages = spec.containsKey("menupages");
                boolean rigged = rigged(object);
                String key = String.valueOf(spec.get("key"));
                Emote stored = (emoting || clips) && current != null ? Emote.parse(option(current)) : null;
                if (emoting) {
                    values.addAll(Emote.choices(spec.get("default"),
                            EmoteSupport.playable(emotes(object), rigged)));
                    if (stored != null && values.stream().noneMatch(value -> stored.equals(Emote.parse(value)))) {
                        values.add("NONE".equals(String.valueOf(spec.get("default"))) ? stored.name() : stored.key());
                    }
                } else if (clips) {
                    for (Emote emote : Emote.values()) values.add(emote.key());
                    if (stored == null && current != null) values.add(option(current));
                } else if (pictures) {
                    values.add("");
                    values.addAll(ImageMaps.files(plugin.getDataFolder().toPath()
                            .resolve(settings.get().file().getString("images.folder", "images"))));
                    String chosen = current == null ? "" : option(current);
                    if (!values.contains(chosen)) values.add(chosen);
                } else if (menuPages) {
                    ConfigurationSection pages = config.getConfigurationSection(MENU_PAGES);
                    if (pages != null) values.addAll(pages.getKeys(false));
                    String picked = current == null ? "" : option(current);
                    if (!picked.isEmpty() && !values.contains(picked)) values.add(picked);
                    if (values.isEmpty()) values.add(picked);
                } else if (type.equals("preset")) {
                    values.add(KEEP);
                    for (SlidePreset preset : SlidePreset.values()) values.add(preset.name());
                } else if (spec.get("options") instanceof List<?> list) {
                    for (Object option : list) values.add(option(option));
                }
                String selected = values.get(0);
                boolean matched = false;
                for (String value : values) {
                    if (value.equalsIgnoreCase(option(current)) || stored != null && stored.equals(Emote.parse(value))) {
                        selected = value;
                        matched = true;
                    }
                }
                List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
                for (String value : values) {
                    Emote emote = emoting || clips ? Emote.parse(value) : null;
                    String name = pictures ? value.isEmpty() ? messages.get().raw("dialog.image-none") : value
                            : emote == null ? labels().option(key, value) : labels().emote(emote);
                    if (emoting && emote != null && emote.rigOnly() && !rigged) {
                        name = Messages.fill(messages.get().raw("dialog.rig-only-choice"), "emote", name);
                    }
                    entries.add(SingleOptionDialogInput.OptionEntry.create(value, Component.text(name),
                            value.equals(selected)));
                }
                inputs.add(DialogInput.singleOption(id, label, entries).width(width).build());
                Object initial = !emoting || matched ? selected : current;
                fields.add(new Field(id, path, page.path(), type, initial));
            }
            case "choice" -> choice(spec, id, path, page.path(), label, current, fields, inputs);
            case "group" -> group(id, path, page.path(), label, Groups.clean(stringify(current)), fields, inputs);
            default -> {
                String format = String.valueOf(spec.get("format"));
                String value = switch (format) {
                    case "name" -> Labels.readable(stringify(current));
                    case "id" -> Labels.shortId(stringify(current));
                    default -> type.equals("lines") && current instanceof String raw
                            && spec.get("split") instanceof String token && !token.isEmpty()
                            ? String.join("\n", raw.split(Pattern.quote(token), -1)) : stringify(current);
                };
                int max = Math.max(settings.get().dialogTextLength(), value.length());
                TextDialogInput.Builder builder = DialogInput.text(id, label)
                        .width(width).maxLength(max).initial(value);
                if (type.equals("lines")) {
                    int height = spec.get("height") instanceof Number set ? set.intValue()
                            : settings.get().dialogTextHeight();
                    builder.multiline(TextDialogInput.MultilineOptions.create(null, height));
                }
                inputs.add(builder.build());
                String kind = spec.containsKey("format") ? format : type;
                fields.add(new Field(id, path, page.path(), kind, value));
            }
        }
    }

    private void slider(Map<?, ?> spec, List<?> range, String id, String path, String base, String type,
                        Component label, Object current, List<Field> fields, List<DialogInput> inputs) {
        ConfigurationSection unit = forms.get().yaml().getConfigurationSection("units." + spec.get("unit"));
        double factor = unit == null ? 1.0D : unit.getDouble("factor", 1.0D);
        Double stored = current == null ? null : number(String.valueOf(current));
        Double fallback = number(String.valueOf(spec.get("default")));
        Double empty = spec.get("empty") instanceof Number none ? none.doubleValue() : null;
        Slider slider = Slider.of(number(String.valueOf(range.get(0))), number(String.valueOf(range.get(1))),
                number(String.valueOf(range.get(2))), factor, empty, stored, fallback == null ? 0.0D : fallback);
        var builder = DialogInput.numberRange(id, label, slider.start(), slider.end())
                .step(slider.step()).initial(slider.initial()).width(settings.get().dialogWidth());
        if (unit != null) builder.labelFormat(unit.getString("format"));
        inputs.add(builder.build());
        fields.add(new Field(id, path, base, type, slider));
    }

    private void choice(Map<?, ?> spec, String id, String path, String base, Component label, Object current,
                        List<Field> fields, List<DialogInput> inputs) {
        double factor = forms.get().yaml().getDouble("units." + spec.get("unit") + ".factor", 1.0D);
        Double stored = current == null ? null : number(String.valueOf(current));
        String selected = Slider.shown(stored == null ? 0.0D : stored * factor);
        TreeSet<Double> values = new TreeSet<>();
        values.add(Double.parseDouble(selected));
        if (spec.get("choices") instanceof List<?> list) {
            for (Object entry : list) values.add(((Number) entry).doubleValue());
        }
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        for (double value : values) {
            String key = Slider.shown(value);
            String text = value == 0.0D ? forms.get().yaml().getString("choices.standard", key)
                    : Messages.fill(forms.get().yaml().getString("choices." + spec.get("unit"), "{value}"),
                    "value", key);
            entries.add(SingleOptionDialogInput.OptionEntry.create(key, TextFormat.parse(text),
                    key.equals(selected)));
        }
        inputs.add(DialogInput.singleOption(id, label, entries).width(settings.get().dialogWidth()).build());
        fields.add(new Field(id, path, base, "choice", new Choice(selected, factor)));
    }

    private void color(String id, String path, String base, Component label, String current,
                       List<Field> fields, List<DialogInput> inputs, String set) {
        List<Map<?, ?>> presets = forms.get().yaml().getMapList("colors.presets" + set);
        List<String> values = presets.stream().map(preset -> String.valueOf(preset.get("value"))).toList();
        boolean mixed = current.equals(GroupChoice.MIXED);
        ColorChoice choice = mixed ? new ColorChoice(GroupChoice.MIXED, "") : ColorChoice.of(current, values);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        if (mixed) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(GroupChoice.MIXED,
                    TextFormat.parse(forms.get().raw("selection.different")), true));
        }
        for (Map<?, ?> preset : presets) {
            String value = String.valueOf(preset.get("value"));
            entries.add(SingleOptionDialogInput.OptionEntry.create(value,
                    TextFormat.parse(swatch(value) + preset.get("label")), value.equals(choice.choice())));
        }
        int width = settings.get().dialogWidth();
        String shown = mixed ? "" : swatch(current);
        inputs.add(DialogInput.singleOption(id, shown.isEmpty() ? label : label.append(TextFormat.parse(" " + shown)),
                        entries)
                .width(width).build());
        String own = forms.get().yaml().isString("colors.own" + set) ? "colors.own" + set : "colors.own";
        inputs.add(DialogInput.text(id + OWN, forms.get().text(own))
                .width(width).maxLength(settings.get().dialogTextLength()).initial(choice.own()).build());
        fields.add(new Field(id, path, base, "color", choice));
    }

    private void group(String id, String path, String base, Component label, String current,
                       List<Field> fields, List<DialogInput> inputs) {
        boolean mixed = current.equals(GroupChoice.MIXED);
        GroupChoice choice = mixed ? new GroupChoice(GroupChoice.MIXED) : GroupChoice.of(current);
        Map<String, Integer> counts = new TreeMap<>();
        for (DisplayObject object : service.store().all()) {
            String group = Groups.of(object.config());
            if (!group.isEmpty()) counts.merge(group, 1, Integer::sum);
        }
        if (!current.isEmpty() && !mixed) counts.putIfAbsent(current, 0);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        if (mixed) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(GroupChoice.MIXED,
                    TextFormat.parse(forms.get().raw("selection.different")), true));
        }
        entries.add(SingleOptionDialogInput.OptionEntry.create(GroupChoice.NONE,
                TextFormat.parse(forms.get().raw("groups.none")), choice.choice().equals(GroupChoice.NONE)));
        counts.forEach((group, count) -> entries.add(SingleOptionDialogInput.OptionEntry.create(group,
                TextFormat.parse(Messages.fill(forms.get().raw("groups.entry"), "group", group,
                        "count", String.valueOf(count))), group.equals(choice.choice()))));
        int width = settings.get().dialogWidth();
        inputs.add(DialogInput.singleOption(id, label, entries).width(width).build());
        inputs.add(DialogInput.text(id + OWN, forms.get().text("groups.new"))
                .width(width).maxLength(Groups.MAX).initial("").build());
        fields.add(new Field(id, path, base, "group", choice));
    }

    private String swatch(String value) {
        String color = ColorSwatch.of(value);
        return color == null ? "" : Messages.fill(forms.get().raw("colors.swatch"), "color", color);
    }

    public static String option(Object value) {
        if (value instanceof Boolean flag) return flag ? "ON" : "OFF";
        return String.valueOf(value);
    }

    private static String stringify(Object value) {
        if (value == null) return "";
        if (value instanceof List<?> list) {
            return String.join("\n", list.stream().map(String::valueOf).toList());
        }
        if (value instanceof Double number && number == Math.rint(number) && Math.abs(number) < 1.0E12D) {
            return String.valueOf(number.longValue());
        }
        return String.valueOf(value);
    }

    private void links(Player player, DisplayObject object, Page page, ConfigurationSection form,
                       YamlConfiguration config, List<Field> fields, List<ActionButton> buttons) {
        String content = config.getString("content", "TEXT").toUpperCase(Locale.ROOT);
        List<Map<?, ?>> all = new ArrayList<>(form.getMapList("links"));
        all.addAll(form.getMapList("extra-links"));
        all.addAll(form.getMapList("life-links"));
        String trigger = reaction(config, page, "trigger");
        String effect = reaction(config, page, "effect");
        String goal = reaction(config, page, "target");
        String kind = buttonKind(config, page);
        String action = buttonAction(config, page);
        boolean following = AttachChoice.follows(object) != null;
        String leader = leader(object);
        for (Map<?, ?> link : all) {
            if (link.get("when") instanceof List<?> when && !when.contains(content)) continue;
            if (following && Boolean.TRUE.equals(link.get("free"))) continue;
            if (!following && Boolean.TRUE.equals(link.get("attached"))) continue;
            if (leader != null && REACTIONS_FORM.equals(link.get("form")) && config.getMapList(Reaction.KEY).isEmpty()) {
                buttons.add(partnerButton(player, page, fields, leader, REACTIONS_FORM));
                continue;
            }
            ConfigurationSection linked = forms.get().yaml().getConfigurationSection("screens." + link.get("form"));
            if (linked != null && !FieldFilter.useful(linked, trigger, effect, goal, kind, action)) continue;
            String path = YamlPaths.join(page.path(), link.get("path") == null ? "" : String.valueOf(link.get("path")));
            String target = String.valueOf(link.get("form"));
            Page next = Page.push(page, new Page(page.object(), target, path, false, 0, null));
            Map<String, String> values = new HashMap<>();
            values.put("about", forms.get().yaml().getString("tooltips.about." + target));
            values.put("values", summary(config, path, linked));
            buttons.add(save(player, page,
                    iconed("form." + target, TextFormat.parse(String.valueOf(link.get("label")))),
                    tip("link", values), fields, saved -> show(player, next, saved)));
        }
    }

    private void entries(Player player, Page page, ConfigurationSection form, YamlConfiguration config,
                         List<Field> fields, List<ActionButton> buttons) {
        ConfigurationSection list = form.getConfigurationSection("list");
        if (list == null) return;
        String path = YamlPaths.join(page.path(), list.getString("path", ""));
        String itemForm = list.getString("item", "");
        boolean map = list.getBoolean("map", false);
        Object value = YamlPaths.get(config, path);

        Map<String, Object> items = new LinkedHashMap<>();
        if (value instanceof ConfigurationSection section) {
            for (String key : section.getKeys(false)) items.put(key, key);
        } else if (value instanceof List<?> elements) {
            for (int i = 0; i < elements.size(); i++) items.put(String.valueOf(i), summary(elements.get(i)));
        }

        boolean reactions = "reaction".equals(list.getString("label"));
        for (Map.Entry<String, Object> item : items.entrySet()) {
            String icon = "form." + itemForm;
            Component text;
            Map<String, String> values = new HashMap<>();
            values.put("key", map ? item.getKey() : String.valueOf(Integer.parseInt(item.getKey()) + 1));
            values.put("text", ObjectList.shorten(TextFormat.plain(String.valueOf(item.getValue())),
                    forms.get().yaml().getInt("state-length")));
            if (map) {
                text = messages.get().text("dialog.entry-named", "key", item.getKey());
            } else if (reactions) {
                String entry = YamlPaths.join(path, item.getKey());
                String trigger = String.valueOf(YamlPaths.get(config, entry + ".trigger"));
                icon = "trigger." + trigger;
                values.put("text", labels().option("trigger", trigger) + " ▷ "
                        + labels().option("effect", String.valueOf(YamlPaths.get(config, entry + ".effect"))));
                text = messages.get().text("dialog.reaction",
                        "key", String.valueOf(Integer.parseInt(item.getKey()) + 1),
                        "trigger", StateLine.escape(labels().option("trigger", trigger)),
                        "effect", StateLine.escape(labels().option("effect",
                        String.valueOf(YamlPaths.get(config, entry + ".effect")))));
            } else {
                text = messages.get().text("dialog.entry",
                        "key", String.valueOf(Integer.parseInt(item.getKey()) + 1),
                        "text", TextFormat.plain(String.valueOf(item.getValue())));
            }
            Page next = Page.push(page,
                    new Page(page.object(), itemForm, YamlPaths.join(path, item.getKey()), true, 0, null));
            buttons.add(save(player, page, iconed(icon, text), tip("entry", values), fields,
                    saved -> show(player, next, saved)));
        }

        buttons.add(button(player, label("add"), tip("button.add", "count", String.valueOf(items.size())),
                view -> edit(player, page, fields, view, target -> {
            Object fresh = list.get("new");
            Object template = fresh instanceof ConfigurationSection section ? section.getValues(true) : fresh;
            if (map) {
                String prefix = "." + list.getString("prefix", "page");
                int number = 1;
                while (target.get(path + prefix + number) != null) number++;
                target.createSection(path + prefix + number, template instanceof Map<?, ?> values ? values : Map.of());
            } else {
                int size = YamlPaths.get(target, path) instanceof List<?> elements ? elements.size() : 0;
                if (size == 0) target.set(path, new ArrayList<>());
                if (size == 0) size = LineSheet.seed(target, path, list.getString("seed", ""));
                YamlPaths.set(target, path + "." + size, template instanceof Map<?, ?> values
                        ? new LinkedHashMap<>(values) : template);
            }
        }, saved -> show(player, page, saved))));
    }

    private static String summary(Object element) {
        Object text = element instanceof Map<?, ?> map ? shownText(map) : element;
        if (text instanceof List<?> lines) return lines.isEmpty() ? "" : String.valueOf(lines.get(0));
        return text == null ? "" : String.valueOf(text);
    }

    private static Object shownText(Map<?, ?> map) {
        for (String key : List.of("text", "label", "item", "block")) {
            Object value = map.get(key);
            if (value != null && !String.valueOf(value).isBlank()) return value;
        }
        return null;
    }

    private void itemButtons(Player player, Page page, List<Field> fields, List<ActionButton> buttons) {
        int dot = page.path().lastIndexOf('.');
        String parent = page.path().substring(0, dot);
        String key = page.path().substring(dot + 1);
        if (key.matches("\\d+")) {
            int index = Integer.parseInt(key);
            buttons.add(move(player, page, fields, "up", parent, index, -1));
            buttons.add(move(player, page, fields, "down", parent, index, 1));
        }
        buttons.add(button(player, label("remove"),
                tip("button.remove", "key", key.matches("\\d+") ? String.valueOf(Integer.parseInt(key) + 1) : key),
                view -> change(player, page,
                config -> YamlPaths.set(config, page.path(), null),
                (result, status) -> render(player, page.parent(), status))));
    }

    private ActionButton move(Player player, Page page, List<Field> fields, String name, String parent,
                              int index, int by) {
        return button(player, label(name), tip("button." + name, "key", String.valueOf(index + 1)),
                view -> edit(player, page, fields, view, config -> {
            if (!(YamlPaths.get(config, parent) instanceof List<?> elements)) return;
            int target = index + by;
            if (target < 0 || target >= elements.size()) return;
            List<Object> copy = new ArrayList<>(elements);
            Collections.swap(copy, index, target);
            YamlPaths.set(config, parent, copy);
        }, saved -> render(player, page.parent(), saved)));
    }

    private ActionButton action(Player player, Page page, String action, List<Field> fields) {
        String name = page.object();
        Component label = label(action);
        Component tooltip = tip("button." + action, facts(player, name));
        return switch (action) {
            case "grab" -> save(player, page, label, tooltip, fields, saved -> editor.grab(player, name));
            case "emotenear" -> save(player, page, label, tooltip, fields, saved -> emoteNear(player, page));
            case "groupvisible" -> save(player, page, label, tooltip, fields, saved -> {
                DisplayObject found = service.store().get(name);
                String group = found == null ? "" : Groups.of(found.config());
                if (group.isEmpty()) render(player, page, messages.get().text("dialog.groupvisible.no-group"));
                else render(player, Page.push(page, new Page(null, Page.GROUP_VISIBLE, group, false, 0, null)));
            });
            case "movehere" -> button(player, label, tooltip, view -> {
                DisplayObject found = service.store().get(name);
                if (found == null) {
                    show(player, page, null);
                    return;
                }
                service.landing(found, inFront(player), target -> change(player, page,
                        config -> engine.get().place(config, target),
                        (result, status) -> show(player, page, status)));
            });
            case "copyequipment" -> button(player, label, tooltip, view -> copyEquipment(player, page));
            case "addpoint" -> save(player, page, label, tooltip, fields, saved -> service.addPoint(player, name, 0L,
                    result -> show(player, page,
                            result == ObjectStore.Result.OK ? messages.get().text("dialog.status.saved") : null)));
            case "removepoint" -> button(player, label, tooltip, view -> run(player,
                    (sender, then) -> service.removePoint(sender, name, -1, then),
                    (result, status) -> show(player, page, status)));
            case "clearpoints" -> button(player, label, tooltip, view -> run(player,
                    (sender, then) -> service.clearPoints(sender, name, then),
                    (result, status) -> show(player, page, status)));
            case "recordpoints" -> save(player, page, label, tooltip, fields, saved -> editor.record(player, name));
            case "teleport" -> button(player, label, tooltip, view -> teleport(player, name));
            case "duplicate" -> save(player, page, label, tooltip, fields, saved -> {
                String copy = service.freeName(name);
                run(player, (sender, then) -> service.duplicate(sender, name, copy, inFront(player), then),
                        (result, status) -> render(player, result == ObjectStore.Result.OK
                                ? Page.push(page.parent(), objectPage(copy)) : page, status));
            });
            case "delete" -> button(player, label, tooltip,
                    view -> render(player, Page.push(page, Page.of(name, Page.DELETE))));
            case "center" -> button(player, label, tooltip, view -> run(player,
                    (sender, then) -> center(sender, name, then),
                    (result, status) -> show(player, page, status)));
            case "editor" -> editorButton(player, page);
            case "templates" -> button(player, label, tooltip, view -> render(player,
                    Page.push(page, Page.of(name, Page.TEMPLATES))));
            case "savetemplate" -> button(player, label, tooltip, view -> render(player,
                    Page.push(page, Page.of(name, Page.SAVE_TEMPLATE))));
            case "undo" -> button(player, label, tooltip, view -> undo(player, page));
            case "play", "trigger" -> save(player, page, label, tooltip, fields, saved -> {
                engine.get().skip(name);
                show(player, page, saved);
            });
            case "playeffect" -> save(player, page, label, tooltip, fields, saved -> {
                player.closeDialog();
                engine.get().replayEffect(name);
                player.getScheduler().runDelayed(plugin, task -> show(player, page, saved), null,
                        Math.max(1L, plugin.getConfig().getLong("dialog.effect-preview-ticks", 80L)));
            });
            case "fromhand" -> button(player, label, tooltip, view -> fromHand(player, page));
            case "versions" -> button(player, label, tooltip, view -> render(player,
                    Page.push(page, Page.of(name, Page.VERSIONS))));
            case "copystyle" -> button(player, label, tooltip, view -> render(player,
                    Page.push(page, Page.of(name, Page.COPY))));
            case "favorite" -> favoriteButton(player, page, name);
            case "showcountdown" -> save(player, page, label, tooltip, fields, saved -> change(player, page,
                    config -> showCountdown(config, Countdowns.token(name, YamlPaths.last(page.path()))),
                    (result, status) -> show(player, page, status)));
            default -> button(player, label, tooltip, view -> show(player, page, null));
        };
    }

    public Selection selection() {
        return selection;
    }

    public void packs(Packs packs) {
        this.packs = packs;
    }

    private ActionButton exportPack(Player player, Page page, int width, String id, List<String> names, String file,
                                    String... values) {
        return button(player, label(id), width, tip("button." + id, values),
                view -> run(player, (sender, done) -> packs.export(sender, names, file,
                        player.getLocation().getYaw(), done), (result, status) -> render(player, page, status)));
    }

    public void select(Player player, String name) {
        boolean on = selection.toggle(player.getUniqueId(), name);
        int count = selected(player).size();
        player.sendActionBar(messages.get().text(on ? "dialog.selection.added" : "dialog.selection.removed",
                "name", name, "count", String.valueOf(count)));
        messages.get().send(player, on ? "selection.picked" : "selection.unpicked",
                "name", name, "count", String.valueOf(count));
    }

    public void selection(Player player) {
        anchors.remove(player.getUniqueId());
        render(player, Page.of(null, Page.SELECTION));
    }

    public int selectedCount(Player player) {
        return selected(player).size();
    }

    private List<DisplayObject> selected(Player player) {
        return selection.of(player.getUniqueId(), name -> service.store().get(name) != null).stream()
                .map(service.store()::get).filter(java.util.Objects::nonNull).toList();
    }

    private ActionButton selectControl(Player player, Page page, int width) {
        int count = selected(player).size();
        if (!selecting.contains(player.getUniqueId()) && count == 0) {
            return button(player, label("select"), width, tip("button.select", "count", String.valueOf(count)),
                    response -> {
                        selecting.add(player.getUniqueId());
                        render(player, page);
                    });
        }
        return button(player, iconed("button.selection", messages.get().text("dialog.button.selection",
                        "count", String.valueOf(count))), width,
                tip("button.selection", "count", String.valueOf(count)), response -> {
                    selecting.remove(player.getUniqueId());
                    render(player, Page.push(page, Page.of(null, Page.SELECTION)));
                });
    }

    private ActionButton selectGroup(Player player, Page page, ObjectList.Row row, int width) {
        List<String> names = row.members().stream().map(DisplayObject::name).toList();
        boolean all = names.stream().allMatch(name -> selection.contains(player.getUniqueId(), name));
        long chosen = names.stream().filter(name -> selection.contains(player.getUniqueId(), name)).count();
        Component label = messages.get().text(all ? "dialog.selection.group-all" : "dialog.selection.group-some",
                "group", groupLabel(row.group()), "count", String.valueOf(names.size()),
                "chosen", String.valueOf(chosen));
        return button(player, label, width, tip(all ? "selection.unselectgroup" : "selection.selectgroup",
                "group", groupLabel(row.group()), "count", String.valueOf(names.size())), response -> {
            if (all) selection.remove(player.getUniqueId(), names);
            else selection.add(player.getUniqueId(), names);
            render(player, page);
        });
    }

    private void showSelection(Player player, Page page, Component status) {
        List<DisplayObject> objects = selected(player);
        int width = width("dialog.browse.button-width", 200);
        List<ActionButton> buttons = new ArrayList<>();
        String count = String.valueOf(objects.size());
        if (!objects.isEmpty()) {
            buttons.add(button(player, label("together"), width, tip("button.together", "count", count),
                    view -> render(player, Page.push(page, Page.of(null, Page.SELECTION_EDIT)))));
        }
        buttons.add(button(player, label("selectmore"), width, tip("button.selectmore", "count", count), view -> {
            selecting.add(player.getUniqueId());
            browse(player, page, null, false, "");
        }));
        if (!objects.isEmpty() && packs != null) {
            Set<String> groups = objects.stream().map(object -> Groups.of(object.config()))
                    .collect(java.util.stream.Collectors.toSet());
            String file = groups.size() == 1 && !groups.iterator().next().isEmpty()
                    ? groups.iterator().next() : "selection";
            buttons.add(exportPack(player, page, width, "exportpack", objects.stream().map(DisplayObject::name)
                    .toList(), file, "count", count, "file", file));
        }
        if (!objects.isEmpty()) {
            buttons.add(button(player, label("deleteall"), width, tip("button.deleteall", "count", count),
                    view -> render(player, Page.push(page, Page.of(null, Page.SELECTION_DELETE)))));
            buttons.add(button(player, label("clearselection"), width, tip("button.clearselection", "count", count),
                    view -> {
                        selection.clear(player.getUniqueId());
                        render(player, page, messages.get().text("dialog.selection.cleared"));
                    }));
        }
        List<DialogBody> body = intro(status, objects.isEmpty() ? "selection-empty" : "selection",
                "count", count, "names", names(objects));
        send(player, page, iconed("button.selection", messages.get().text("dialog.selection.title", "count", count)),
                body, List.of(), buttons, columns("dialog.browse.columns"));
    }

    private String names(List<DisplayObject> objects) {
        int limit = Math.max(1, plugin.getConfig().getInt("dialog.selection.names", 12));
        List<String> names = objects.stream().map(DisplayObject::name).toList();
        String shown = String.join(", ", names.subList(0, Math.min(limit, names.size())));
        return names.size() > limit ? Messages.fill(messages.get().raw("dialog.selection.more"), "names", shown,
                "count", String.valueOf(names.size() - limit)) : shown;
    }

    private void showSelectionEdit(Player player, Page page, Component status) {
        List<DisplayObject> objects = selected(player);
        ConfigurationSection form = forms.get().yaml().getConfigurationSection("selection");
        if (objects.isEmpty() || form == null) {
            render(player, page.parent() == null ? Page.of(null, Page.SELECTION) : page.parent(), status);
            return;
        }
        List<Field> fields = new ArrayList<>();
        List<DialogInput> inputs = new ArrayList<>();
        Map<String, Map<?, ?>> specs = new HashMap<>();
        for (Map<?, ?> spec : form.getMapList("fields")) {
            if (!Together.fits(spec, objects)) continue;
            String key = String.valueOf(spec.get("key"));
            String type = String.valueOf(spec.get("type"));
            String id = "f" + fields.size();
            List<YamlConfiguration> configs = objects.stream().filter(object -> Together.applies(spec, object))
                    .map(DisplayObject::config).toList();
            Together.Common common = Together.common(configs, key, spec.get("default"));
            String some = configs.size() < objects.size() ? Messages.fill(forms.get().raw("selection.some"),
                    "count", String.valueOf(configs.size())) : "";
            Component label = TextFormat.parse(spec.get("label") + some
                    + (common.mixed() ? forms.get().raw("selection.mixed") : ""));
            int before = fields.size();
            switch (type) {
                case "group" -> group(id, Groups.KEY, "", label,
                        common.mixed() ? GroupChoice.MIXED : Groups.clean(stringify(common.value())), fields, inputs);
                case "color" -> color(id, id, "", label,
                        common.mixed() ? GroupChoice.MIXED : stringify(common.value()), fields,
                        inputs, spec.get("presets") instanceof String set ? "-" + set : "");
                case "bool" -> choices(id, label, common, List.of("true", "false"),
                        value -> onOff(Boolean.parseBoolean(value)), fields, inputs);
                case "option" -> choices(id, label, common, spec.get("options") instanceof List<?> list
                                ? list.stream().map(Dialogs::option).toList() : List.of(),
                        value -> labels().option(key, value), fields, inputs);
                default -> {
                    if (spec.get("range") instanceof List<?> range && range.size() == 3) {
                        slider(spec, range, id, id, "", type, label, common.value(), fields, inputs);
                    }
                }
            }
            if (fields.size() > before) specs.put(id, spec);
        }
        ConfigurationSection move = form.getConfigurationSection("move");
        double reach = move == null ? 10.0D : move.getDouble("range", 10.0D);
        float step = move == null ? 0.5F : (float) move.getDouble("step", 0.5D);
        for (String axis : List.of("x", "y", "z")) {
            inputs.add(DialogInput.numberRange("m" + axis, forms.get().text("selection.move-" + axis),
                            (float) -reach, (float) reach).step(step).initial(0.0F)
                    .labelFormat(forms.get().raw("selection.move-format")).width(settings.get().dialogWidth())
                    .build());
        }
        Set<String> names = objects.stream().map(DisplayObject::name).collect(java.util.stream.Collectors.toSet());
        ActionButton save = button(player, label("save"), tip("button.savetogether", "count",
                String.valueOf(objects.size())), view -> {
            YamlConfiguration scratch = new YamlConfiguration();
            Map<String, Object> values = new LinkedHashMap<>();
            Map<String, String> keys = new HashMap<>();
            for (Field field : fields) {
                Consumer<YamlConfiguration> change = changed(field, view);
                if (change == null) continue;
                change.accept(scratch);
                Map<?, ?> spec = specs.get(field.id());
                Object value = scratch.get(field.path());
                if ("bool".equals(spec.get("type")) && value instanceof String text) value = Boolean.parseBoolean(text);
                values.put(String.valueOf(spec.get("key")), value);
                keys.put(String.valueOf(spec.get("key")), field.id());
            }
            double[] shift = Together.relative(player.getYaw(), offset(view, "mx"), offset(view, "my"),
                    offset(view, "mz"));
            double x = shift[0];
            double y = shift[1];
            double z = shift[2];
            if (values.isEmpty() && x == 0.0D && y == 0.0D && z == 0.0D) {
                showSelectionEdit(player, page, messages.get().text("dialog.status.unchanged"));
                return;
            }
            boolean moving = x != 0.0D || y != 0.0D || z != 0.0D;
            List<DisplayObject> attached = moving ? objects.stream()
                    .filter(object -> Together.attached(object.config())).toList() : List.of();
            List<String> riding = attached.stream().filter(object -> names.contains(
                    object.config().getString("attach.to", ""))).map(DisplayObject::name).toList();
            List<String> stuck = attached.stream().map(DisplayObject::name)
                    .filter(name -> !riding.contains(name)).toList();
            run(player, (sender, then) -> {
                if (!stuck.isEmpty()) {
                    messages.get().send(sender, "selection.attached-stay", "names", String.join(", ", stuck));
                }
                service.editAll(sender, names, (object, config) -> {
                    values.forEach((key, value) -> {
                        if (Together.applies(specs.get(keys.get(key)), object)) Together.apply(config, key, value);
                    });
                    Together.shift(config, x, y, z);
                }, riding, then);
            }, (result, outcome) -> showSelectionEdit(player, page, outcome));
        });
        List<DialogBody> body = intro(status, "selectionedit", "count", String.valueOf(objects.size()),
                "names", names(objects));
        send(player, page, iconed("button.together", messages.get().text("dialog.selection.edit-title",
                "count", String.valueOf(objects.size()))), body, inputs, List.of(save));
    }

    private static double offset(DialogResponseView view, String id) {
        Float value = view.getFloat(id);
        return value == null ? 0.0D : Math.round(value * 1000.0D) / 1000.0D;
    }

    private void choices(String id, Component label, Together.Common common, List<String> values,
                         UnaryOperator<String> namer, List<Field> fields, List<DialogInput> inputs) {
        if (values.isEmpty()) return;
        String stored = String.valueOf(common.value());
        String current = common.mixed() ? GroupChoice.MIXED : values.stream()
                .filter(value -> value.equalsIgnoreCase(stored) || value.equalsIgnoreCase(option(common.value())))
                .findFirst().orElse(values.get(0));
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        if (common.mixed()) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(GroupChoice.MIXED,
                    TextFormat.parse(forms.get().raw("selection.different")), true));
        }
        for (String value : values) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(value,
                    Component.text(namer.apply(value)), value.equals(current)));
        }
        inputs.add(DialogInput.singleOption(id, label, entries).width(settings.get().dialogWidth()).build());
        fields.add(new Field(id, id, "", "option", current));
    }

    private void confirmSelectionDelete(Player player, Page page, Component status) {
        List<DisplayObject> objects = selected(player);
        if (objects.isEmpty()) {
            render(player, page.parent() == null ? Page.of(null, Page.SELECTION) : page.parent(), status);
            return;
        }
        List<String> names = objects.stream().map(DisplayObject::name).toList();
        List<DialogBody> body = intro(status, "selectiondelete", "count", String.valueOf(names.size()),
                "names", names(objects));
        send(player, page, messages.get().text("dialog.selection.delete-title", "count", String.valueOf(names.size())),
                body, List.of(), List.of(button(player, label("deleteall"),
                        tip("button.confirmdeleteall", "count", String.valueOf(names.size())), view -> run(player,
                                (sender, then) -> service.deleteAll(sender, names, then), (result, outcome) -> {
                                    if (result == ObjectStore.Result.OK) selection.remove(player.getUniqueId(), names);
                                    render(player, page.parent() == null ? Page.of(null, Page.SELECTION)
                                            : page.parent(), outcome);
                                }))));
    }

    private String leader(DisplayObject object) {
        if (object.type() != ObjectType.HOLOGRAM || !Attach.linked(object.config())) return null;
        String to = AttachChoice.follows(object);
        return to == null || service.store().get(to) == null ? null : to;
    }

    private String partner(DisplayObject object) {
        String leader = leader(object);
        if (leader != null || object.type() == ObjectType.HOLOGRAM) return leader;
        for (String name : AttachChoice.followers(service.store().all(), object.name())) {
            DisplayObject follower = service.store().get(name);
            if (follower != null && Attach.linked(follower.config())) return name;
        }
        return null;
    }

    private String kindWord(DisplayObject object) {
        return messages.get().raw("dialog.attach.kind-" + object.type().name().toLowerCase(Locale.ROOT));
    }

    private List<Component> scopeLines(DisplayObject object, Page page, ConfigurationSection form) {
        String partner = partner(object);
        if (partner == null) return List.of();
        String kind = kindWord(object);
        boolean root = page.path().isEmpty() && page.form().equals(rootForm(object));
        if (!root) {
            String scope = form.getString("scope", "");
            if (scope.isEmpty()) return List.of();
            String key = scope.equals("shared") ? "dialog.attach.shared" : "dialog.attach.own";
            return List.of(messages.get().text(key, "partner", partner, "kind", kind));
        }
        List<String> shared = new ArrayList<>();
        List<String> own = new ArrayList<>();
        String content = object.config().getString("content", "TEXT").toUpperCase(Locale.ROOT);
        List<Map<?, ?>> all = new ArrayList<>(form.getMapList("links"));
        all.addAll(form.getMapList("extra-links"));
        all.addAll(form.getMapList("life-links"));
        boolean following = leader(object) != null;
        for (Map<?, ?> link : all) {
            if (link.get("when") instanceof List<?> when && !when.contains(content)) continue;
            if (following && Boolean.TRUE.equals(link.get("free"))) continue;
            String scope = forms.get().yaml().getString("screens." + link.get("form") + ".scope", "");
            String label = TextFormat.plain(String.valueOf(link.get("label")));
            if (scope.equals("shared")) shared.add(label);
            else if (scope.equals("own")) own.add(label);
        }
        List<Component> lines = new ArrayList<>();
        if (following) {
            lines.add(messages.get().text("dialog.attach.following", "target", partner));
        }
        if (!shared.isEmpty()) {
            lines.add(messages.get().text("dialog.attach.with", "partner", partner, "list", String.join(", ", shared)));
        }
        if (!own.isEmpty()) {
            lines.add(messages.get().text("dialog.attach.only", "kind", kind, "list", String.join(", ", own)));
        }
        return lines;
    }

    private ActionButton partnerButton(Player player, Page page, List<Field> fields, String partner, String form) {
        Component text = messages.get().text(form == null ? "dialog.button.partner" : "dialog.button.reactionsat",
                "partner", StateLine.escape(partner));
        return save(player, page, iconed(form == null ? "button.partner" : "button.reactionsat", text),
                tip("button.partner", "partner", partner), fields,
                saved -> {
                    DisplayObject other = service.store().get(partner);
                    if (other == null) {
                        show(player, page, saved);
                        return;
                    }
                    String target = form == null ? rootForm(other) : form;
                    render(player, Page.push(page, new Page(partner, target, "", false, 0, null)), saved);
                });
    }

    private void hologramButtons(Player player, Page page, DisplayObject object, List<Field> fields,
                                 List<ActionButton> buttons) {
        List<String> followers = AttachChoice.followers(service.store().all(), object.name());
        String name = object.name();
        if (!followers.isEmpty()) {
            for (String follower : followers) buttons.add(partnerButton(player, page, fields, follower, null));
            if (followers.size() == 1) {
                String hologram = followers.getFirst();
                Component text = messages.get().text("dialog.button.attachdrop", "hologram", StateLine.escape(hologram));
                buttons.add(save(player, page, iconed("button.attachdrop", text),
                        tip("button.attachdrop", "hologram", hologram, "name", name), fields,
                        saved -> detach(player, page, hologram)));
            }
            return;
        }
        buttons.add(save(player, page, label("attachnew"), tip("button.attachnew", "name", name), fields,
                saved -> newHologramAbove(player, page, object)));
        buttons.add(save(player, page, label("attachpick"), tip("button.attachpick", "name", name), fields,
                saved -> render(player, Page.push(page, new Page(name, Page.ATTACH_PICK, "", false, 0, null)), saved)));
    }

    private double head(String target) {
        Target live = engine.get().target(target);
        Position at = engine.get().position(target);
        double name = engine.get().nameTop(target);
        if (live != null && at != null) return Math.max(live.box().getMaxY() - at.y(), name);
        DisplayObject object = service.store().get(target);
        double scale = object == null ? 1.0D : object.config().getDouble("style.scale", 1.0D);
        return Math.max(plugin.getConfig().getDouble("dialog.attach.head-fallback", 1.8D) * scale, name);
    }

    private double gap() {
        return plugin.getConfig().getDouble("dialog.attach.gap", 0.25D);
    }

    private static double rounded(double value) {
        return Math.round(value * 1000.0D) / 1000.0D;
    }

    private void newHologramAbove(Player player, Page page, DisplayObject owner) {
        String hologram = AttachChoice.hologramName(owner.name(), taken -> service.store().get(taken) != null);
        Position at = engine.get().position(owner.name());
        Position base = at == null ? owner.position() : at;
        double up = head(owner.name()) + gap();
        Replies replies = new Replies(player);
        service.createAttached(replies.sender(), hologram, owner.name(), rounded(up), base, result ->
                player.getScheduler().run(plugin, task -> {
                    if (result == ObjectStore.Result.OK) {
                        render(player, Page.push(page, objectPage(hologram)),
                                messages.get().text("dialog.attach.created", "hologram", hologram,
                                        "name", owner.name()));
                    } else {
                        show(player, page, bad(heard(replies)));
                    }
                }, null));
    }

    private void attachTo(Player player, Page page, String hologram, String target, Page back) {
        double up = head(target) + gap();
        run(player, (sender, done) -> service.edit(sender, hologram, config -> {
            config.set("attach.to", target);
            config.set("attach.offset.x", 0.0D);
            config.set("attach.offset.y", rounded(up));
            config.set("attach.offset.z", 0.0D);
        }, done), (result, status) -> render(player, result == ObjectStore.Result.OK ? back : page,
                result == ObjectStore.Result.OK ? messages.get().text("dialog.attach.saved",
                        "name", hologram, "target", target) : status));
    }

    private void detach(Player player, Page page, String hologram) {
        Position now = engine.get().position(hologram);
        run(player, (sender, done) -> service.edit(sender, hologram, config -> {
            if (now != null) now.write(config);
            config.set(Attach.KEY, null);
        }, done), (result, status) -> render(player, page, result == ObjectStore.Result.OK
                ? messages.get().text("dialog.attach.freed", "name", hologram) : status));
    }

    private void showAttachPick(Player player, Page page, Component status) {
        DisplayObject owner = service.store().get(page.object());
        if (owner == null) {
            render(player, page.parent() == null ? Page.home() : page.parent(), status);
            return;
        }
        Position from = Position.of(player.getLocation());
        List<ActionButton> buttons = new ArrayList<>();
        for (DisplayObject hologram : AttachChoice.free(service.store().all(), from,
                plugin.getConfig().getInt("dialog.attach.targets", 12))) {
            String distance = Slider.shown(Math.round(AttachChoice.distance(from, hologram.position())));
            String about = hologram.config().getStringList("text").stream().findFirst().map(TextFormat::plain).orElse(hologram.name());
            buttons.add(button(player, iconed("type.text", Component.text(hologram.name())),
                    tip("attachtarget", "about", StateLine.escape(about), "distance", distance),
                    view -> attachTo(player, page, hologram.name(), owner.name(), page.parent())));
        }
        List<DialogBody> body = intro(status, "attachpick", "name", owner.name());
        List<Component> lines = new ArrayList<>();
        lines.add(messages.get().text("dialog.attach.pick-help", "name", owner.name()));
        if (buttons.isEmpty()) lines.add(messages.get().text("dialog.attach.pick-none"));
        body.add(DialogBody.plainMessage(joined(lines), settings.get().dialogWidth()));
        if (buttons.isEmpty()) {
            buttons.add(button(player, label("refresh"), tip("button.refresh"), view -> render(player, page)));
        }
        send(player, page, iconed("button.attachpick", messages.get().text("dialog.attach.pick-title",
                "name", owner.name())), body, List.of(), buttons);
    }

    private void showAttach(Player player, Page page, DisplayObject object, Component status) {
        int width = settings.get().dialogWidth();
        String current = AttachChoice.follows(object);
        Position from = engine.get().position(object.name());
        if (from == null) from = object.position();
        List<DisplayObject> targets = new ArrayList<>(AttachChoice.targets(service.store().all(), object.name(), from,
                plugin.getConfig().getInt("dialog.attach.targets", 12)));
        DisplayObject followed = current == null ? null : service.store().get(current);
        if (followed != null && !targets.contains(followed)) targets.add(0, followed);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        entries.add(SingleOptionDialogInput.OptionEntry.create(NO_TARGET,
                messages.get().text("dialog.attach.none"), followed == null));
        for (DisplayObject target : targets) {
            String distance = Slider.shown(Math.round(AttachChoice.distance(from, target.position())));
            entries.add(SingleOptionDialogInput.OptionEntry.create(target.name(), messages.get().text(
                    "dialog.attach.entry", "name", target.name(), "type", kindWord(target), "distance", distance),
                    target == followed));
        }
        double head = current == null ? 0.0D : head(current);
        Attach attach = Attach.read(object.config());
        double above = attach == null || followed == null ? gap() : attach.y() - head;
        float shown = (float) Math.round(above * 100.0D);
        float min = Math.min((float) plugin.getConfig().getDouble("dialog.attach.above-min", -100.0D), shown);
        float max = Math.max((float) plugin.getConfig().getDouble("dialog.attach.above-max", 300.0D), shown);
        List<DialogInput> inputs = List.of(
                DialogInput.singleOption("to", messages.get().text("dialog.attach.target"), entries).width(width).build(),
                DialogInput.numberRange("above", messages.get().text("dialog.attach.above"), min, max)
                        .step((float) plugin.getConfig().getDouble("dialog.attach.above-step", 5.0D))
                        .initial(shown).width(width).labelFormat(messages.get().raw("dialog.attach.above-format"))
                        .build());

        List<ActionButton> buttons = new ArrayList<>();
        String before = current == null ? NO_TARGET : current;
        buttons.add(button(player, label("attachsave"), tip("button.attachsave", "target",
                followed == null ? messages.get().raw("dialog.attach.none") : followed.name()), view -> {
            String to = text(view, "to");
            Float height = view.getFloat("above");
            boolean moved = height != null && Math.abs(height - shown) > 0.001F;
            if (to.isEmpty() || to.equals(before) && !moved) {
                show(player, page, messages.get().text("dialog.attach.unchanged"));
                return;
            }
            if (to.equals(NO_TARGET)) {
                detach(player, page, object.name());
                return;
            }
            double up = (height == null ? shown : height) / 100.0D;
            double base = head(to);
            boolean switched = !to.equals(before);
            run(player, (sender, done) -> service.edit(sender, object.name(), config -> {
                config.set("attach.to", to);
                config.set("attach.offset.y", rounded(base + up));
                if (switched) {
                    config.set("attach.offset.x", 0.0D);
                    config.set("attach.offset.z", 0.0D);
                }
            }, done), (result, done) -> show(player, page, result == ObjectStore.Result.OK
                    ? messages.get().text("dialog.attach.saved", "name", object.name(),
                    "target", to) : done));
        }));
        if (followed != null) buttons.add(partnerButton(player, page, List.of(), followed.name(), null));
        ConfigurationSection form = forms.get().yaml().getConfigurationSection("screens." + page.form());
        if (form != null) links(player, object, page, form, object.config(), List.of(), buttons);

        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        List<Component> lines = new ArrayList<>();
        lines.add(followed == null ? messages.get().text("dialog.attach.free")
                : messages.get().text("dialog.attach.following", "target", followed.name()));
        lines.add(messages.get().text("dialog.attach.above-hint"));
        body.add(DialogBody.plainMessage(joined(lines), width));
        Component title = TextFormat.parse(Messages.fill(form == null ? page.form() : form.getString("title", ""),
                "name", object.name()));
        send(player, page, iconed("form." + page.form(), title), body, inputs, buttons);
    }

    private void showMenuAttach(Player player, Page page, DisplayObject object, ConfigurationSection form,
                                Component status) {
        int width = settings.get().dialogWidth();
        String current = AttachChoice.follows(object);
        Position from = engine.get().position(object.name());
        if (from == null) from = object.position();
        List<DisplayObject> targets = new ArrayList<>(AttachChoice.targets(service.store().all(), object.name(), from,
                plugin.getConfig().getInt("dialog.attach.targets", 12)));
        DisplayObject followed = current == null ? null : service.store().get(current);
        if (followed != null && !targets.contains(followed)) targets.add(0, followed);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        entries.add(SingleOptionDialogInput.OptionEntry.create(NO_TARGET,
                messages.get().text("dialog.menu-attach.none"), followed == null));
        for (DisplayObject target : targets) {
            String distance = Slider.shown(Math.round(AttachChoice.distance(from, target.position())));
            entries.add(SingleOptionDialogInput.OptionEntry.create(target.name(), messages.get().text(
                    "dialog.attach.entry", "name", target.name(), "type", kindWord(target), "distance", distance),
                    target == followed));
        }
        YamlConfiguration config = object.config();
        Attach attach = Attach.read(config);
        ConfigurationSection limits = plugin.getConfig().getConfigurationSection("dialog.menu-attach");
        double ahead = attach == null || followed == null ? limits.getDouble("ahead", 1.3D)
                : Math.hypot(attach.x(), attach.z());
        double height = attach == null || followed == null ? limits.getDouble("height", 1.2D) : attach.y();
        double within = config.getDouble("menu.show-within",
                plugin.getConfig().getDouble("menus.show-within", 0.0D));
        List<DialogInput> inputs = List.of(
                DialogInput.singleOption("to", messages.get().text("dialog.menu-attach.target"), entries)
                        .width(width).build(),
                range("ahead", "dialog.menu-attach.ahead", limits, "ahead-range", ahead * 100.0D, width),
                range("height", "dialog.menu-attach.height", limits, "height-range", height * 100.0D, width),
                range("within", "dialog.menu-attach.within", limits, "within-range", within, width));

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("attachsave"), tip("button.menuattach"), view -> {
            String to = text(view, "to");
            if (to.isEmpty() || to.equals(NO_TARGET)) {
                if (followed != null) detach(player, page, object.name());
                else show(player, page, messages.get().text("dialog.attach.unchanged"));
                return;
            }
            DisplayObject target = service.store().get(to);
            Position at = target == null ? null : engine.get().position(to);
            if (at == null) {
                show(player, page, messages.get().text("dialog.attach.unchanged"));
                return;
            }
            double distance = value(view, "ahead", ahead * 100.0D) / 100.0D;
            double up = value(view, "height", height * 100.0D) / 100.0D;
            double near = value(view, "within", within);
            MenuPlace place = MenuPlace.facing(at.x(), at.z(), player.getLocation().getX(),
                    player.getLocation().getZ(), distance);
            run(player, (sender, done) -> service.edit(sender, object.name(), edit -> {
                edit.set("attach.to", to);
                edit.set("attach.offset.x", rounded(place.x()));
                edit.set("attach.offset.y", rounded(up));
                edit.set("attach.offset.z", rounded(place.z()));
                edit.set("position.yaw", (double) place.yaw());
                edit.set("menu.show-within", rounded(near));
                if (target.config().isSet("group")) edit.set("group", target.config().getString("group"));
            }, done), (result, done) -> show(player, page, result == ObjectStore.Result.OK
                    ? messages.get().text("dialog.menu-attach.saved", "name", object.name(), "target", to) : done));
        }));
        if (followed != null) buttons.add(partnerButton(player, page, List.of(), followed.name(), null));
        links(player, object, page, form, config, List.of(), buttons);

        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        List<Component> lines = new ArrayList<>();
        lines.add(followed == null ? messages.get().text("dialog.menu-attach.free")
                : messages.get().text("dialog.menu-attach.following", "target", followed.name()));
        lines.add(messages.get().text("dialog.menu-attach.hint"));
        body.add(DialogBody.plainMessage(joined(lines), width));
        Component title = TextFormat.parse(Messages.fill(form.getString("title", ""), "name", object.name()));
        send(player, page, iconed("form." + page.form(), title), body, inputs, buttons);
    }

    private DialogInput range(String id, String label, ConfigurationSection limits, String key, double current,
                              int width) {
        List<Double> range = limits.getDoubleList(key);
        float min = range.size() == 3 ? range.get(0).floatValue() : 0.0F;
        float max = range.size() == 3 ? range.get(1).floatValue() : 100.0F;
        float step = range.size() == 3 ? range.get(2).floatValue() : 1.0F;
        float initial = (float) Math.max(min, Math.min(max, Math.round(current / step) * step));
        return DialogInput.numberRange(id, messages.get().text(label), min, max).step(step).initial(initial)
                .width(width).labelFormat(messages.get().raw(label + "-format")).build();
    }

    private static double value(DialogResponseView view, String id, double fallback) {
        Float value = view.getFloat(id);
        return value == null ? fallback : value;
    }

    private ActionButton favoriteButton(Player player, Page page, String name) {
        String state = Favorites.of(player).contains(name) ? "unfavorite" : "favorite";
        return button(player, label(state), tip("button." + state, "name", name), view -> {
            boolean added = Favorites.toggle(player, name);
            show(player, page, messages.get().text(added ? "dialog.status.favorite" : "dialog.status.unfavorite",
                    "name", name));
        });
    }

    private ActionButton emotesButton(Player player, Page page, List<Field> fields, Field emoteField,
                                      EmotePicker.Mode mode) {
        return button(player, label("emotes"), tip("button.emotes"), view -> {
            drafts.put(player.getUniqueId(), draft(view, fields));
            openEmotes(player, page, emoteField.path(), mode, text(view, emoteField.id()));
        });
    }

    private void openEmotes(Player player, Page page, String path, EmotePicker.Mode mode, String current) {
        emotePicks.put(player.getUniqueId(), new EmotePick(path, mode, current));
        DisplayObject object = page.object() == null ? null : service.store().get(page.object());
        int group = EmotePicker.index(emoteGroups(object, mode), Emote.parse(current));
        render(player, Page.push(page, new Page(page.object(), Page.EMOTES, path, false, group, null)));
    }

    private List<EmotePicker.Group> emoteGroups(DisplayObject object, EmotePicker.Mode mode) {
        List<Emote> supported;
        boolean capable;
        switch (mode) {
            case CLIP -> {
                supported = List.of(Emote.values());
                capable = true;
            }
            default -> {
                supported = object == null ? List.of() : emotes(object);
                capable = object != null && human(object);
            }
        }
        return EmotePicker.groups(forms.get().yaml().getMapList("emote-groups"),
                EmotePicker.shown(mode, supported, capable));
    }

    private void showEmotes(Player player, Page page, Component status) {
        EmotePick pick = emotePicks.get(player.getUniqueId());
        DisplayObject object = page.object() == null ? null : service.store().get(page.object());
        List<EmotePicker.Group> groups = pick == null || object == null ? List.of()
                : emoteGroups(object, pick.mode());
        if (groups.isEmpty()) {
            render(player, page.parent() == null ? Page.home() : page.parent(), status);
            return;
        }
        int index = Math.floorMod(page.index(), groups.size());
        EmotePicker.Group open = groups.get(index);
        boolean rigged = rigged(object);
        int width = width("dialog.emotes.button-width", 100);

        List<ActionButton> buttons = new ArrayList<>();
        Emote picked = Emote.parse(pick.picked());
        String pickedName = picked == null ? messages.get().raw("dialog.option.common.none") : labels().emote(picked);
        buttons.add(button(player, iconed("button.useemote", messages.get().text("dialog.button.useemote",
                "emote", StateLine.escape(pickedName))), width, tip("button.useemote", "emote", pickedName),
                view -> useEmote(player, page)));
        for (int i = 0; i < groups.size(); i++) {
            EmotePicker.Group group = groups.get(i);
            String label = i == index
                    ? Messages.fill(messages.get().raw("dialog.emotes.open-tab"), "group", group.label())
                    : group.label();
            int target = i;
            buttons.add(button(player, iconed("emotegroup." + group.key(), Component.text(label)), width,
                    tip("emotegroup", "about", group.about(), "count", String.valueOf(group.emotes().size())),
                    view -> render(player, page.at(target))));
        }
        boolean marks = false;
        for (Emote emote : open.emotes()) {
            boolean fallback = emote.rigOnly() && !rigged;
            marks |= fallback;
            buttons.add(emotePickButton(player, page, emote, fallback, width));
        }
        if (marks && human(object) && !object.config().getBoolean("rig.enabled", false)
                && !plugin.getConfig().getString("npc.rig.mineskin-key", "").isBlank()) {
            buttons.add(button(player, label("rigon"), width, tip("button.rigon", "name", page.object()),
                    view -> turnRigOn(player, page)));
        }

        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        List<Component> lines = new ArrayList<>();
        lines.add(messages.get().text("dialog.emotes.group", "group", open.label(), "about", open.about()));
        lines.add(messages.get().text("dialog.emotes.help"));
        if (marks) {
            lines.add(messages.get().text("dialog.emotes.rig-hint", "mark", messages.get().raw("dialog.emotes.mark")));
        }
        body.add(DialogBody.plainMessage(joined(lines), settings.get().dialogWidth()));
        Component title = messages.get().text("dialog.emotes.title", "name", page.object());
        send(player, page, iconed("button.emotes", title), body, List.of(), buttons,
                columns("dialog.emotes.columns"));
    }

    private ActionButton emotePickButton(Player player, Page page, Emote emote, boolean fallback, int width) {
        String key = emote.key();
        String icon = forms.get().yaml().isString("symbols.emote." + key) ? "emote." + key : "emote.other";
        String name = labels().emote(emote);
        String shownName = fallback ? Messages.fill(messages.get().raw("dialog.emotes.marked"), "emote", name) : name;
        String about = messages.get().yaml().getString("dialog.emote-about." + key,
                messages.get().raw("dialog.emote-about.own"));
        String rig = fallback
                ? Messages.fill(messages.get().raw("dialog.emotes.plays-as"), "fallback", fallback(emote))
                : messages.get().raw(emote.loop() ? "dialog.emotes.loops"
                : emote.rigOnly() ? "dialog.emotes.plays-rig" : "dialog.emotes.plays-same");
        String click = messages.get().raw("dialog.emotes.click-preview");
        return button(player, iconed(icon, Component.text(shownName)), width,
                tip("emotepick", "about", about, "rig", rig, "click", click), view -> {
                    EmotePick pick = emotePicks.get(player.getUniqueId());
                    if (pick == null) {
                        render(player, page);
                        return;
                    }
                    emotePicks.put(player.getUniqueId(), new EmotePick(pick.path(), pick.mode(), key));
                    String shown = StateLine.escape(name);
                    Component status;
                    if (!engine.get().emote(page.object(), player.getUniqueId(), List.of(emote))) {
                        status = messages.get().text("dialog.preview.none");
                    } else if (fallback) {
                        status = messages.get().text("dialog.preview.fallback", "emote", shown,
                                "fallback", StateLine.escape(fallback(emote)));
                    } else {
                        status = messages.get().text("dialog.preview.playing", "emote", shown);
                    }
                    render(player, page, status);
                });
    }

    private void emoteNear(Player player, Page page) {
        String name = page.object();
        DisplayObject object = service.store().get(name);
        if (object == null) {
            show(player, page, null);
            return;
        }
        int index = object.config().getMapList(Reaction.KEY).size();
        String first = plugin.getConfig().getString("dialog.emote-near", "wave");
        change(player, page, config -> {
            List<Map<?, ?>> reactions = new ArrayList<>(config.getMapList(Reaction.KEY));
            Map<String, Object> near = new LinkedHashMap<>();
            near.put("trigger", "NEAR");
            near.put("effect", "EMOTE");
            near.put("value", first);
            reactions.add(near);
            config.set(Reaction.KEY, reactions);
        }, (result, status) -> {
            if (result != ObjectStore.Result.OK) {
                show(player, page, status);
                return;
            }
            String path = YamlPaths.join(Reaction.KEY, String.valueOf(index));
            Page list = Page.push(page, new Page(name, REACTIONS_FORM, "", false, 0, null));
            Page item = Page.push(list, new Page(name, REACTION_FORM, path, true, 0, null));
            Page content = Page.push(item, new Page(name, REACTION_CONTENT_FORM, path, false, 0, null));
            openEmotes(player, content, YamlPaths.join(path, "value"), EmotePicker.Mode.REACTION, first);
        });
    }

    private void turnRigOn(Player player, Page page) {
        change(player, page, config -> config.set("rig.enabled", true), (result, status) -> render(player, page,
                result == ObjectStore.Result.OK ? messages.get().text("dialog.emotes.rig-on") : status));
    }

    private void useEmote(Player player, Page page) {
        EmotePick pick = emotePicks.remove(player.getUniqueId());
        Page back = page.parent() == null ? Page.home() : page.parent();
        Emote emote = pick == null ? null : Emote.parse(pick.picked());
        if (emote == null) {
            render(player, back);
            return;
        }
        String shown = StateLine.escape(labels().emote(emote));
        DisplayObject object = service.store().get(page.object());
        Object stored = object == null ? null : YamlPaths.get(object.config(), pick.path());
        if (stored != null && emote.equals(Emote.parse(String.valueOf(stored)))) {
            render(player, back, messages.get().text("dialog.preview.kept", "emote", shown));
            return;
        }
        if (stored != null) {
            change(player, back, config -> YamlPaths.set(config, pick.path(), emote.key()), (result, status) -> {
                Map<String, Object> draft = drafts.get(player.getUniqueId());
                if (draft != null) draft.remove(pick.path());
                render(player, back, result == ObjectStore.Result.OK
                        ? messages.get().text("dialog.preview.saved", "emote", shown) : status);
            });
            return;
        }
        drafts.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(pick.path(), emote.key());
        render(player, back, messages.get().text("dialog.preview.used", "emote", shown));
    }

    private ActionButton linesButton(Player player, Page page, List<Field> fields, LineSpec sheet, boolean single) {
        Component label = iconed("button.lines", messages.get().text(single ? "dialog.lines-one" : "dialog.button.lines",
                "label", StateLine.escape(LineSheet.title(TextFormat.plain(sheet.label())))));
        return save(player, page, label, tip("button.lines"), fields, saved -> {
            lineSpecs.put(player.getUniqueId(), sheet);
            render(player, Page.push(page, new Page(page.object(), Page.LINES, sheet.path(), false, 0, null)), saved);
        });
    }

    private void showCopy(Player player, Page page, Component status) {
        int width = settings.get().dialogWidth();
        List<SingleOptionDialogInput.OptionEntry> parts = new ArrayList<>();
        for (String part : COPY_PARTS) {
            parts.add(SingleOptionDialogInput.OptionEntry.create(part, messages.get().text("copy.part." + part),
                    parts.isEmpty()));
        }
        List<DialogInput> inputs = List.of(
                DialogInput.text("targets", messages.get().text("dialog.copy.targets")).width(width)
                        .maxLength(settings.get().dialogTextLength()).build(),
                DialogInput.singleOption("part", messages.get().text("dialog.copy.part"), parts).width(width).build());
        List<ActionButton> buttons = List.of(button(player, label("copyrun"), tip("button.copyrun",
                "name", page.object()), view -> {
            List<String> targets = new ArrayList<>();
            for (String target : text(view, "targets").toLowerCase(Locale.ROOT).split("[\\s,]+")) {
                if (!target.isBlank()) targets.add(target);
            }
            String part = text(view, "part");
            if (targets.isEmpty()) {
                render(player, page, bad(messages.get().raw("dialog.copy.none")));
                return;
            }
            run(player, (sender, then) -> service.copy(sender, page.object(), targets, part, then),
                    (result, done) -> render(player, page, done));
        }));
        send(player, page, iconed("button.copystyle", messages.get().text("dialog.copy.title",
                "name", page.object())), intro(status, "copy", "name", page.object()), inputs, buttons);
    }

    private String spawnValue(Map<String, String> draft, String key) {
        String value = draft.get(key);
        if (value != null) return value;
        return spawnTemplate.get().yaml().getString("defaults." + key, "");
    }

    private void showSpawn(Player player, Page page, Component status) {
        Map<String, String> draft = spawnDrafts.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>());
        int width = settings.get().dialogWidth();
        int length = settings.get().dialogTextLength();
        List<DialogInput> inputs = new ArrayList<>();
        inputs.add(spawnText("name", spawnValue(draft, "name"), width, length));
        inputs.add(spawnText("title", spawnValue(draft, "title"), width, length));

        List<Map<?, ?>> presets = forms.get().yaml().getMapList("colors.presets-glow");
        String color = spawnValue(draft, "color");
        ColorChoice choice = ColorChoice.of(color, presets.stream().map(preset -> String.valueOf(preset.get("value"))).toList());
        List<SingleOptionDialogInput.OptionEntry> colors = new ArrayList<>();
        for (Map<?, ?> preset : presets) {
            String value = String.valueOf(preset.get("value"));
            colors.add(SingleOptionDialogInput.OptionEntry.create(value,
                    TextFormat.parse(swatch(value) + preset.get("label")), value.equals(choice.choice())));
        }
        inputs.add(DialogInput.singleOption("color", messages.get().text("dialog.spawn.color")
                .append(TextFormat.parse(" " + swatch(color))), colors).width(width).build());
        inputs.add(spawnText("own", draft.getOrDefault("own", choice.own()), width, length));
        inputs.add(spawnSymbols(spawnValue(draft, "symbol"), width));
        inputs.add(spawnText("line1", spawnValue(draft, "line1"), width, length));
        inputs.add(spawnText("line2", spawnValue(draft, "line2"), width, length));
        for (String key : SPAWN_SWITCHES) {
            inputs.add(DialogInput.bool(key, messages.get().text("dialog.spawn." + key))
                    .initial(!"false".equals(spawnValue(draft, key))).build());
        }

        String mode = draft.getOrDefault("mode", COMMAND_MODE);
        inputs.add(DialogInput.singleOption("mode", messages.get().text("dialog.spawn.mode"), List.of(
                SingleOptionDialogInput.OptionEntry.create(COMMAND_MODE, messages.get().text("dialog.spawn.mode-command"),
                        mode.equals(COMMAND_MODE)),
                SingleOptionDialogInput.OptionEntry.create(MESSAGE_MODE, messages.get().text("dialog.spawn.mode-message"),
                        mode.equals(MESSAGE_MODE)))).width(width).build());
        inputs.add(spawnText("command", spawnValue(draft, "command"), width, length));
        String message = spawnValue(draft, "message");
        inputs.add(DialogInput.text("message", messages.get().text("dialog.spawn.message")).width(width)
                .maxLength(Math.max(length, message.length())).initial(message)
                .multiline(TextDialogInput.MultilineOptions.create(null, settings.get().dialogTextHeight())).build());
        inputs.add(spawnText("skin", spawnValue(draft, "skin"), width, length));

        String emote = spawnValue(draft, "emote");
        List<SingleOptionDialogInput.OptionEntry> emotes = new ArrayList<>();
        for (Emote option : EmoteSupport.playable(EmoteSupport.supported(SPAWN_ENTITY, plugin.getConfig()), true)) {
            if (option.loop()) continue;
            emotes.add(SingleOptionDialogInput.OptionEntry.create(option.key(), Component.text(labels().emote(option)),
                    option.key().equalsIgnoreCase(emote)));
        }
        if (!emotes.isEmpty()) {
            inputs.add(DialogInput.singleOption("emote", messages.get().text("dialog.spawn.emote"), emotes)
                    .width(width).build());
        }

        List<ActionButton> buttons = List.of(button(player, label("spawncreate"), tip("button.spawncreate"),
                view -> createSpawn(player, page, spawnRead(view, draft))));
        send(player, page, iconed("button.spawn", messages.get().text("dialog.spawn.heading")),
                intro(status, "spawn"), inputs, buttons);
    }

    private DialogInput spawnSymbols(String current, int width) {
        Map<String, String> names = new LinkedHashMap<>();
        for (Map<?, ?> entry : symbolLibrary.get().yaml().getMapList("symbols")) {
            names.putIfAbsent(String.valueOf(entry.get("symbol")), String.valueOf(entry.get("name")));
        }
        List<String> choices = new ArrayList<>(List.of(""));
        for (String symbol : spawnTemplate.get().yaml().getStringList("symbols")) {
            if (names.containsKey(symbol) && !choices.contains(symbol)) choices.add(symbol);
        }
        if (!choices.contains(current)) choices.add(current);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        for (String symbol : choices) {
            Component shown = symbol.isEmpty() ? messages.get().text("dialog.spawn.symbol-none")
                    : Component.text(symbol + " " + names.getOrDefault(symbol, ""));
            entries.add(SingleOptionDialogInput.OptionEntry.create(symbol.isEmpty() ? KEEP
                    : SYMBOL_ID + HexFormat.of().formatHex(symbol.getBytes(StandardCharsets.UTF_8)), shown,
                    symbol.equals(current)));
        }
        return DialogInput.singleOption("symbol", messages.get().text("dialog.spawn.symbol"), entries)
                .width(width).build();
    }

    private DialogInput spawnText(String key, String value, int width, int length) {
        return DialogInput.text(key, messages.get().text("dialog.spawn." + key)).width(width)
                .maxLength(Math.max(length, value.length())).initial(value).build();
    }

    private Map<String, String> spawnRead(DialogResponseView view, Map<String, String> draft) {
        for (String key : SPAWN_TEXTS) {
            String value = view.getText(key);
            if (value != null) draft.put(key, value.replace(CARRIAGE, ""));
        }
        for (String key : SPAWN_OPTIONS) {
            String value = view.getText(key);
            if (value != null) draft.put(key, value);
        }
        String symbol = view.getText("symbol");
        if (symbol != null && symbol.startsWith(SYMBOL_ID)) {
            draft.put("symbol", new String(HexFormat.of().parseHex(symbol.substring(SYMBOL_ID.length())),
                    StandardCharsets.UTF_8));
        } else if (symbol != null) {
            draft.put("symbol", "");
        }
        for (String key : SPAWN_SWITCHES) {
            Boolean on = view.getBoolean(key);
            if (on != null) draft.put(key, String.valueOf(on));
        }
        return draft;
    }

    private void createSpawn(Player player, Page page, Map<String, String> draft) {
        String name = draft.getOrDefault("name", "").trim().toLowerCase(Locale.ROOT);
        String own = draft.getOrDefault("own", "").trim();
        String color = own.isEmpty() ? draft.getOrDefault("color", spawnValue(draft, "color")) : own;
        if (!color.startsWith("#") && GlowColors.exact(color) == null && GlowColors.exact("#" + color) != null) {
            color = "#" + color;
        }
        if (color.equals(ColorChoice.CUSTOM) || !GlowColors.valid(color)) {
            render(player, page, bad(messages.get().raw("dialog.spawn.bad-color")));
            return;
        }
        if (!DisplayObject.validName(name)) {
            render(player, page, bad(messages.get().raw(name.isEmpty() ? "dialog.spawn.no-name" : "dialog.spawn.bad-name")));
            return;
        }
        boolean command = COMMAND_MODE.equals(draft.getOrDefault("mode", COMMAND_MODE));
        String commandText = draft.getOrDefault("command", "").trim();
        if (commandText.startsWith("/")) commandText = commandText.substring(1);
        if (command && commandText.isEmpty()) {
            render(player, page, bad(messages.get().raw("dialog.spawn.bad-command")));
            return;
        }
        Map<String, String> values = new HashMap<>();
        values.put("name", name);
        String title = draft.getOrDefault("title", "").trim();
        values.put("title", title.isEmpty() ? name.toUpperCase(Locale.ROOT) : title);
        values.put("color", color);
        values.put("symbol", spawnValue(draft, "symbol").trim());
        values.put("line1", spawnValue(draft, "line1"));
        values.put("line2", spawnValue(draft, "line2"));
        values.put("command", commandText);
        values.put("skin", spawnValue(draft, "skin").trim());
        values.put("emote", spawnValue(draft, "emote"));
        List<String> message = LineSheet.read(draft.getOrDefault("message", ""), "");
        Replies replies = new Replies(player);
        YamlConfiguration template = spawnTemplate.get().yaml();
        service.grounded(ObjectType.NPC, inFront(player), (world, landed) -> {
            Set<String> hidden = new java.util.HashSet<>();
            if ("false".equals(draft.get("showcommand"))) hidden.add(SpawnNpc.ACTION);
            if ("false".equals(draft.get("showhint"))) hidden.add(SpawnNpc.HINT);
            SpawnNpc.Plan plan = SpawnNpc.build(template, values, message, command, landed, hidden);
            Map<String, String> contents = new LinkedHashMap<>();
            contents.put(plan.npc(), plan.npcYaml());
            contents.put(plan.hologram(), plan.hologramYaml());
            service.createGroup(replies.sender(), contents, result -> player.getScheduler().run(plugin, task -> {
                if (result == ObjectStore.Result.OK) {
                    spawnDrafts.remove(player.getUniqueId());
                    render(player, objectPage(plan.npc()), good(heard(replies)));
                } else {
                    render(player, page, bad(heard(replies)));
                }
            }, null));
        });
    }

    private void showVersions(Player player, Page page, Component status) {
        List<Versions.Version> versions = service.versions(page.object());
        DateTimeFormatter format = DateTimeFormatter.ofPattern(
                plugin.getConfig().getString("dialog.versions.time-format", "dd.MM. HH:mm"))
                .withZone(ZoneId.systemDefault());
        List<ActionButton> buttons = new ArrayList<>();
        String now = service.store().content(page.object());
        for (Versions.Version version : versions) {
            String time = version.at() > 0L ? format.format(Instant.ofEpochMilli(version.at()))
                    : messages.get().raw("dialog.versions.unknown-time");
            String changed = version.changed().isEmpty() ? messages.get().raw("dialog.versions.nothing")
                    : String.join(", ", version.changed());
            String lost = service.changes(Versions.parts(Versions.changed(version.content(), now)));
            String parts = ObjectList.shorten(lost,
                    Math.max(8, plugin.getConfig().getInt("dialog.versions.changes-length", 34)));
            buttons.add(button(player, iconed("button.restore", messages.get().text("dialog.versions.entry",
                            "time", time, "changes", StateLine.escape(parts))), tip("button.restore", "time", time,
                            "changed", StateLine.escape(changed), "lost", StateLine.escape(lost)),
                    view -> run(player, (sender, then) -> service.restore(sender, page.object(), version.content(), then),
                            (result, done) -> render(player, page, done))));
        }
        if (buttons.isEmpty()) {
            buttons.add(button(player, label("refresh"), tip("button.refresh"), view -> render(player, page)));
        }
        send(player, page, iconed("button.versions", messages.get().text("dialog.versions.title",
                        "name", page.object())),
                intro(status, versions.isEmpty() ? "versions-empty" : "versions", "name", page.object()), List.of(),
                buttons, 1);
    }

    private void showLines(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            render(player, Page.home());
            return;
        }
        LineSpec sheet = lineSpecs.get(player.getUniqueId());
        if (sheet == null || !sheet.path().equals(page.path())) sheet = new LineSpec(page.path(), page.path(), true, "");
        Map<String, Object> draft = drafts.remove(player.getUniqueId());
        List<String> lines = LineSheet.read(draft != null && draft.containsKey(page.path())
                ? draft.get(page.path()) : YamlPaths.get(object.config(), page.path()), sheet.split());
        int index = LineSheet.clamp(lines, page.index());
        int width = settings.get().dialogWidth();

        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        body.add(DialogBody.plainMessage(messages.get().text(sheet.mini() ? "dialog.lines.hint-mini"
                : "dialog.lines.hint"), width));
        List<Component> rows = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            Component shown = line.isEmpty() ? messages.get().text("dialog.lines.blank")
                    : sheet.mini() ? TextFormat.parse(Placeholders.apply(player, line)) : Component.text(line);
            rows.add(messages.get().text(i == index ? "dialog.lines.number-selected" : "dialog.lines.number",
                    "number", String.valueOf(i + 1)).append(shown));
        }
        if (rows.isEmpty()) rows.add(messages.get().text("dialog.lines.none"));
        body.add(DialogBody.plainMessage(joined(rows), width));

        String current = lines.isEmpty() ? "" : lines.get(index);
        List<DialogInput> inputs = new ArrayList<>();
        inputs.add(DialogInput.text("line", messages.get().text("dialog.lines.input",
                        "number", String.valueOf(lines.isEmpty() ? 1 : index + 1)))
                .width(width).maxLength(Math.max(settings.get().dialogTextLength(), current.length()))
                .initial(current).build());
        boolean choose = lines.size() > 1;
        if (choose) {
            inputs.add(DialogInput.numberRange("select", messages.get().text("dialog.lines.select"), 1, lines.size())
                    .step(1.0F).initial((float) (index + 1)).width(width)
                    .labelFormat(messages.get().raw("dialog.lines.select-format")).build());
        }

        LineSpec used = sheet;
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("save"), tip("button.lines-save"), view -> {
            List<String> work = new ArrayList<>(lines);
            LineSheet.put(work, index, text(view, "line").replace(CARRIAGE, ""));
            change(player, page, config -> YamlPaths.set(config, page.path(), new ArrayList<>(work)),
                    (result, saved) -> render(player, page.parent() == null ? Page.home() : page.parent(), saved));
        }));
        buttons.add(lineButton(player, page, lines, index, choose, "add", LineSheet::add));
        if (!lines.isEmpty()) {
            buttons.add(lineButton(player, page, lines, index, choose, "remove", LineSheet::remove));
            buttons.add(lineButton(player, page, lines, index, choose, "up", (work, at) -> LineSheet.move(work, at, -1)));
            buttons.add(lineButton(player, page, lines, index, choose, "down", (work, at) -> LineSheet.move(work, at, 1)));
        }
        if (choose) buttons.add(lineButton(player, page, lines, index, true, "selectline", (work, at) -> at));
        send(player, page, iconed("button.lines", messages.get().text("dialog.lines.title",
                "name", page.object(), "label", StateLine.escape(LineSheet.title(TextFormat.plain(used.label()))))),
                body, inputs, buttons);
    }

    private ActionButton lineButton(Player player, Page page, List<String> lines, int index, boolean choose,
                                    String key, LineOp op) {
        return button(player, label(key), tip("button.line-" + key), view -> {
            List<String> work = new ArrayList<>(lines);
            LineSheet.put(work, index, text(view, "line").replace(CARRIAGE, ""));
            Float picked = choose ? view.getFloat("select") : null;
            int selected = picked == null ? index : Math.round(picked) - 1;
            int next = op.apply(work, selected);
            Map<String, Object> draft = new HashMap<>();
            draft.put(page.path(), work);
            drafts.put(player.getUniqueId(), draft);
            render(player, page.at(next));
        });
    }

    private ActionButton skinButton(Player player, Page page, List<Field> fields, Field skinField) {
        return button(player, label("skinpreview"), tip("button.skinpreview"), view -> {
            drafts.put(player.getUniqueId(), draft(view, fields));
            String typed = text(view, skinField.id()).trim();
            SkinSource source = SkinSource.parse(typed);
            Component status;
            if (source == null) {
                status = messages.get().text("dialog.skin.invalid", "skin", StateLine.escape(typed));
            } else if (source.type() == SkinSource.Type.VIEWER || source.type() == SkinSource.Type.TEMPLATE) {
                status = messages.get().text("dialog.skin.viewer");
            } else if (source.type() == SkinSource.Type.NONE) {
                status = messages.get().text("dialog.skin.none");
            } else {
                Boolean found = skins.get().state(source);
                if (found == null) {
                    status = messages.get().text("dialog.skin.loading", "skin", StateLine.escape(typed));
                } else if (!found) {
                    status = messages.get().text("dialog.skin.missing", "skin", StateLine.escape(typed));
                } else {
                    skinHeads.put(player.getUniqueId(), head(skins.get().get(source)));
                    status = messages.get().text("dialog.skin.found", "skin", StateLine.escape(typed));
                }
            }
            show(player, page, status);
        });
    }

    private static ItemStack head(Texture texture) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (texture == null) return head;
        head.editMeta(SkullMeta.class, meta -> {
            PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), null);
            profile.setProperty(new ProfileProperty(TEXTURES, texture.value(), texture.signature()));
            meta.setPlayerProfile(profile);
        });
        return head;
    }

    private ActionButton soundButton(Player player, Page page, List<Field> fields, Field soundField) {
        return button(player, label("playsound"), tip("button.playsound"), view -> {
            drafts.put(player.getUniqueId(), draft(view, fields));
            String typed = text(view, soundField.id()).trim();
            SoundCue cue = SoundCue.parse(typed);
            Component status;
            if (cue == null) {
                status = messages.get().text("dialog.sound.none");
            } else {
                player.playSound(player.getLocation(), cue.key(), cue.volume(), cue.pitch());
                status = messages.get().text("dialog.sound.playing", "sound", StateLine.escape(cue.key()));
            }
            show(player, page, status);
        });
    }

    private String fallback(Emote emote) {
        if (!emote.rigOnly()) return labels().emote(emote);
        Emote base = Emote.parse(emote.baseKey());
        return base == null ? messages.get().raw("dialog.preview.nothing") : labels().emote(base);
    }

    private static Map<String, Object> draft(DialogResponseView view, List<Field> fields) {
        Map<String, Object> values = new HashMap<>();
        for (Field field : fields) {
            Object value = switch (field.type()) {
                case "bool" -> view.getBoolean(field.id());
                case "option", "text", "lines", "name", "id" -> view.getText(field.id());
                default -> null;
            };
            if (value instanceof String text) value = text.replace(CARRIAGE, "");
            if (value != null) values.put(field.path(), value);
        }
        return values;
    }

    private void undo(Player player, Page page) {
        Replies replies = new Replies(player);
        service.undo(replies.sender(), result -> player.getScheduler().run(plugin, task -> {
            String reason = heard(replies);
            boolean empty = reason.equals(TextFormat.plain(Messages.fill(messages.get().raw("undo.empty"),
                    "prefix", "")));
            Component status = empty ? bad(reason) : good(reason);
            if (service.store().get(page.object()) == null) render(player, Page.home(), status);
            else show(player, page, status);
        }, null));
    }

    private void run(Player player, BiConsumer<CommandSender, Consumer<ObjectStore.Result>> job,
                     BiConsumer<ObjectStore.Result, Component> then) {
        Replies replies = new Replies(player);
        job.accept(replies.sender(), result -> player.getScheduler().run(plugin, task -> then.accept(result,
                result == ObjectStore.Result.OK ? good(heard(replies)) : bad(heard(replies))),
                null));
    }

    private void change(Player player, Page page, Consumer<YamlConfiguration> change,
                        BiConsumer<ObjectStore.Result, Component> then) {
        run(player, (sender, done) -> service.edit(sender, page.object(), change, done), then);
    }

    private String heard(Replies replies) {
        return replies.last(TextFormat.plain(messages.get().raw("prefix")));
    }

    private Component good(String reason) {
        return reason.isEmpty() ? messages.get().text("dialog.status.saved")
                : messages.get().text("dialog.status.done", "reason", StateLine.escape(reason));
    }

    private Component bad(String reason) {
        return reason.isEmpty() ? messages.get().text("dialog.status.failed-unknown")
                : messages.get().text("dialog.status.failed", "reason", StateLine.escape(reason));
    }

    private void fromHand(Player player, Page page) {
        ItemStack held = editor.equipped(player)[0];
        boolean block = page.form().equals("block");
        if (held == null || held.isEmpty() || block && !held.getType().isBlock()) {
            String reason = messages.get().raw(block ? "object.no-block" : "object.no-item");
            show(player, page, bad(TextFormat.plain(Messages.fill(reason, "prefix", ""))));
            return;
        }
        String value = block
                ? held.getType().createBlockData().getAsString()
                : held.getType().getKey() + held.getItemMeta().getAsComponentString();
        change(player, page, config -> config.set(block ? "block" : "item", value),
                (result, status) -> show(player, page, status));
    }

    private void copyEquipment(Player player, Page page) {
        ItemStack[] worn = editor.equipped(player);
        List<String> slots = List.of("main-hand", "off-hand", "helmet", "chestplate", "leggings", "boots");
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < slots.size(); i++) {
            ItemStack item = worn[i];
            values.put(slots.get(i), item == null || item.isEmpty() || editor.tools().is(item) ? null
                    : item.getType().getKey() + item.getItemMeta().getAsComponentString());
        }
        change(player, page, config -> values.forEach((slot, value) -> config.set("equipment." + slot, value)),
                (result, status) -> show(player, page, status));
    }

    public void teleport(Player player, String name) {
        Position position = engine.get().position(name);
        if (position == null) {
            messages.get().send(player, "object.unknown", "name", name);
            return;
        }
        org.bukkit.World world = Bukkit.getWorld(position.world());
        if (world == null) {
            messages.get().send(player, "object.no-world", "world", position.world());
            return;
        }
        Location target = position.toLocation(world);
        target.setPitch(player.getPitch());
        target.setYaw(player.getYaw());
        player.teleportAsync(target);
    }

    private void confirmDelete(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            show(player, page, status);
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(preview(object)).showDecorations(false).build());
        body.addAll(intro(status, "delete", "name", page.object()));
        List<String> riders = service.store().all().stream()
                .filter(other -> Attach.read(other.config()) instanceof Attach attach
                        && attach.to().equals(object.name()))
                .map(DisplayObject::name).sorted().toList();
        if (!riders.isEmpty()) body.addAll(intro(null, "delete-followers", "names", String.join(", ", riders)));
        send(player, page, iconed("type." + kind(object), messages.get().text("dialog.delete-title", "name", page.object())),
                body, List.of(), List.of(button(player, label("delete"),
                        tip("button.confirmdelete", facts(player, page.object())), view -> run(player,
                        (sender, then) -> service.delete(sender, page.object(), then),
                        (result, outcome) -> {
                            if (page.parent() == null) {
                                player.sendActionBar(outcome);
                                return;
                            }
                            if (result != ObjectStore.Result.OK) {
                                render(player, page.parent(), outcome);
                                return;
                            }
                            Page rest = page.without(page.object());
                            render(player, rest != null && rest.form().equals(Page.LIST)
                                    ? rest : Page.push(rest, Page.home()), outcome);
                        }))));
    }

    private ActionButton save(Player player, Page page, Component label, Component tooltip, List<Field> fields,
                              Consumer<Component> then) {
        return button(player, label, tooltip, view -> edit(player, page, fields, view, null, then));
    }

    private void edit(Player player, Page page, List<Field> fields, DialogResponseView view,
                      Consumer<YamlConfiguration> extra, Consumer<Component> then) {
        List<Consumer<YamlConfiguration>> changes = new ArrayList<>();
        for (Field field : fields) {
            Consumer<YamlConfiguration> change = changed(field, view);
            if (change != null) changes.add(change);
        }
        if (extra != null) changes.add(extra);
        if (changes.isEmpty()) {
            then.accept(null);
            return;
        }
        change(player, page, config -> changes.forEach(change -> change.accept(config)), (result, status) -> {
            if (result == ObjectStore.Result.OK) then.accept(status);
            else show(player, page, status);
        });
    }

    private Consumer<YamlConfiguration> changed(Field field, DialogResponseView view) {
        if (field.initial() instanceof Slider slider) {
            Float shown = view.getFloat(field.id());
            if (shown == null || slider.unchanged(shown)) return null;
            Double value = slider.stored(shown);
            Object stored = value == null ? null
                    : field.type().equals("int") ? (Object) Math.round(value) : value;
            return config -> YamlPaths.set(config, field.path(), stored);
        }
        if (field.initial() instanceof Choice choice) {
            String picked = view.getText(field.id());
            Double shown = picked == null || picked.equals(choice.selected()) ? null : number(picked);
            if (shown == null) return null;
            Object stored = shown == 0.0D ? null : (Object) Math.round(shown / choice.factor());
            return config -> YamlPaths.set(config, field.path(), stored);
        }
        if (field.initial() instanceof ColorChoice choice) {
            String value = choice.changed(view.getText(field.id()), view.getText(field.id() + OWN));
            return value == null ? null : config -> YamlPaths.set(config, field.path(), value);
        }
        if (field.initial() instanceof GroupChoice choice) {
            String value = choice.changed(view.getText(field.id()), view.getText(field.id() + OWN));
            return value == null ? null : config -> Groups.set(config, value);
        }
        if (field.type().equals("bool")) {
            Boolean value = view.getBoolean(field.id());
            if (value == null || value.equals(field.initial())) return null;
            return config -> YamlPaths.set(config, field.path(), value);
        }
        String raw = view.getText(field.id());
        if (raw == null || raw.replace("\r", "").equals(field.initial())) return null;
        String value = raw.replace("\r", "");

        return switch (field.type()) {
            case "preset" -> {
                SlidePreset preset = SlidePreset.parse(value, null);
                yield preset == null ? null : config -> {
                    YamlPaths.set(config, YamlPaths.join(field.base(), "transition.type"), "SLIDE");
                    YamlPaths.set(config, YamlPaths.join(field.base(), "transition.direction"), preset.exit().name());
                    YamlPaths.set(config, YamlPaths.join(field.base(), "transition.enter-direction"),
                            preset.enter().name());
                };
            }
            case "number", "int" -> {
                if (value.isBlank()) yield config -> YamlPaths.set(config, field.path(), null);
                Double number = number(value);
                Object stored = number == null ? value
                        : field.type().equals("int") && number == Math.rint(number) ? (Object) Math.round(number) : number;
                yield config -> YamlPaths.set(config, field.path(), stored);
            }
            case "lines" -> {
                List<String> lines = value.isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(value.split("\n", -1)));
                yield config -> YamlPaths.set(config, field.path(), lines);
            }
            case "name" -> config -> YamlPaths.set(config, field.path(),
                    value.isBlank() ? null : Labels.entityId(value));
            case "id" -> config -> YamlPaths.set(config, field.path(),
                    value.isBlank() ? null : Labels.fullId(value));
            default -> config -> YamlPaths.set(config, field.path(), value.isEmpty() ? null : value);
        };
    }

    public static Double number(String raw) {
        try {
            double value = Double.parseDouble(raw.trim().replace(',', '.'));
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private ActionButton button(Player player, Component label, Component tooltip,
                                Consumer<DialogResponseView> action) {
        return button(player, label, settings.get().dialogButtonWidth(), tooltip, action);
    }

    private ActionButton button(Player player, Component label, int width, Component tooltip,
                                Consumer<DialogResponseView> action) {
        ClickCallback.Options options = ClickCallback.Options.builder()
                .uses(1)
                .lifetime(Duration.ofMinutes(settings.get().dialogMinutes()))
                .build();
        return ActionButton.builder(label)
                .tooltip(tooltip)
                .width(width)
                .action(DialogAction.customClick((view, audience) -> player.getScheduler().run(plugin, task -> {
                    long before = opened.getOrDefault(player.getUniqueId(), 0L);
                    if (player.hasPermission(ObjectService.PERMISSION)) action.accept(view);
                    player.getScheduler().runDelayed(plugin, later -> {
                        if (opened.getOrDefault(player.getUniqueId(), 0L) == before) player.closeDialog();
                    }, null, settings.get().dialogCloseDelayTicks());
                }, null), options))
                .build();
    }

    private ActionButton back(Player player, Page target) {
        String where = ObjectList.shorten(destination(player, target),
                Math.max(8, plugin.getConfig().getInt("dialog.back-length", 22)));
        return button(player, iconed("button.back", messages.get().text("dialog.back.to",
                "target", StateLine.escape(where))), tip("button.back", "target", where),
                view -> render(player, target));
    }

    private String destination(Player player, Page target) {
        return switch (target.form()) {
            case Page.HOME -> messages.get().raw("dialog.back.home");
            case Page.LIST -> {
                if (SEARCHED.equals(target.path())) yield messages.get().raw("dialog.back.results");
                ObjectList.View view = listViews.getOrDefault(player.getUniqueId(), Map.of()).get(target);
                yield view == null ? messages.get().raw("dialog.back.list")
                        : TextFormat.plain(ObjectList.filter(view, messages.get()::raw));
            }
            case Page.SELECTION, Page.SELECTION_EDIT, Page.SELECTION_DELETE -> messages.get().raw("dialog.back.selection");
            case Page.SEARCH -> messages.get().raw("dialog.back.search");
            default -> {
                if (target.object() == null) yield messages.get().raw("dialog.back.menu");
                String title = forms.get().yaml().getString("screens." + target.form() + ".title");
                yield title == null ? target.object()
                        : TextFormat.plain(Messages.fill(title, "name", target.object()));
            }
        };
    }

    private Component label(String key) {
        return iconed("button." + key, messages.get().text("dialog.button." + key));
    }

    private Component iconed(String id, Component text) {
        String icon = forms.get().yaml().getString("symbols." + id, "");
        if (icon.isEmpty()) return text;
        return Component.empty().append(TextFormat.parse(icon)).append(Component.space()).append(text);
    }

    private static String text(DialogResponseView view, String key) {
        String value = view.getText(key);
        return value == null ? "" : value;
    }

    private void send(Player player, Page page, Component title, List<DialogBody> body, List<DialogInput> inputs,
                      List<ActionButton> buttons) {
        send(player, page, title, body, inputs, buttons, settings.get().dialogColumns());
    }

    private void send(Player player, Page page, Component title, List<DialogBody> body, List<DialogInput> inputs,
                      List<ActionButton> buttons, int columns) {
        boolean done = finished.remove(player.getUniqueId()) && page.parent() != null;
        if (done) {
            buttons = new ArrayList<>(buttons);
            buttons.add(back(player, page.parent()));
        }
        ActionButton back = page.parent() == null || done
                ? button(player, label(done ? "done" : "close"), tip(done ? "button.done" : "button.close"),
                view -> player.closeDialog())
                : back(player, page.parent());
        boolean bedrock = Bedrock.detect(settings.get().bedrockEnabled()).is(player.getUniqueId());
        ActionButton exit = bedrock ? BedrockDialog.button(back) : back;
        List<ActionButton> actions = bedrock ? BedrockDialog.buttons(buttons) : buttons;
        DialogBase base = DialogBase.builder(bedrock ? BedrockDialog.text(title) : title).canCloseWithEscape(true)
                .pause(false).afterAction(AFTER_CLICK).body(bedrock ? BedrockDialog.body(body) : body)
                .inputs(bedrock ? BedrockDialog.inputs(inputs) : inputs).build();
        DialogType type = actions.isEmpty() ? DialogType.notice(exit)
                : Page.pinsSave(inputs.size(), buttons.size())
                ? DialogType.confirmation(actions.get(0), exit)
                : DialogType.multiAction(actions, exit, columns);
        Dialog dialog = Dialog.create(builder -> builder.empty().base(base).type(type));
        opened.merge(player.getUniqueId(), 1L, Long::sum);
        player.showDialog(dialog);
    }
}
