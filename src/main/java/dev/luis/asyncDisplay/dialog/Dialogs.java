package dev.luis.asyncDisplay.dialog;

import java.time.format.DateTimeFormatter;
import org.bukkit.inventory.meta.SkullMeta;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.destroystokyo.paper.profile.PlayerProfile;
import dev.luis.asyncDisplay.image.ImageMaps;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.store.Versions;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.interact.LookHint;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.image.ImageSpec;
import dev.luis.asyncDisplay.editor.EditorMode;
import dev.luis.asyncDisplay.editor.Grabber;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.Retype;
import dev.luis.asyncDisplay.editor.Snap;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Templates;
import dev.luis.asyncDisplay.life.Trigger;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.menu.MenuPlace;
import dev.luis.asyncDisplay.menu.MenuSpec;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.render.Bedrock;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.YamlPaths;
import dev.luis.asyncDisplay.tour.Station;
import dev.luis.asyncDisplay.tour.TourConfig;
import dev.luis.asyncDisplay.tour.TourManager;
import dev.luis.asyncDisplay.tour.Tuning;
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
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import dev.luis.asyncDisplay.npc.EmoteSupport;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class Dialogs implements Listener {

    record Field(String id, String path, String base, String type, Object initial) {
    }

    private record SoundPick(String path, String typed) {
    }

    private record EmotePick(String path, EmotePicker.Mode mode, String picked) {
    }

    private record LineSpec(String path, String label, boolean mini, String split) {
    }

    record Shown(String object, String path, Object item) {
        boolean stale(String current, String at, Object now) {
            return object.equals(current) && path.equals(at) && !Objects.equals(item, now);
        }
    }

    record Fresh(String object, String path, Map<String, Object> reaction) {

        boolean covers(Page page) {
            return object.equals(page.object()) && (page.path().equals(path) || page.path().startsWith(path + "."));
        }
    }

    private interface LineOp {
        int apply(List<String> lines, int selected);
    }

    private static final String NPC = "NPC";
    private static final String TOUR_SOUND = "tour.sound";
    private static final String MENU = "MENU";
    private static final String MENU_PAGES = "menu.pages";
    private static final String OWN = "c";
    private static final int COLOR_LENGTH = 64;

    private final JavaPlugin plugin;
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
    private final Map<UUID, Map<Page, ObjectList.View>> listViews = new ConcurrentHashMap<>();
    private static final String SEARCHED = "searched";
    private static final int REMEMBERED_LISTS = 16;
    private final Set<UUID> undoable = ConcurrentHashMap.newKeySet();
    private static final String KINDS = "kinds";
    private final Map<UUID, Position> anchors = new ConcurrentHashMap<>();
    private final Map<UUID, Long> opened = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Object>> drafts = new ConcurrentHashMap<>();
    private final Map<UUID, LineSpec> lineSpecs = new ConcurrentHashMap<>();
    private final Supplier<SkinService> skins;
    private volatile TourManager tours;
    private final Map<UUID, ItemStack> skinHeads = new ConcurrentHashMap<>();
    private final Map<UUID, EmotePick> emotePicks = new ConcurrentHashMap<>();
    private final Map<UUID, SoundPick> soundPicks = new ConcurrentHashMap<>();
    private final Map<UUID, Station> tourPicks = new ConcurrentHashMap<>();
    private final Map<UUID, Fresh> fresh = new ConcurrentHashMap<>();
    private final Map<UUID, CountdownInsert.Values> countdownDrafts = new ConcurrentHashMap<>();
    private final Map<UUID, Shown> shownItems = new ConcurrentHashMap<>();
    private static final String SKIN_PREVIEW = "skin";
    private static final String TEXTURES = "textures";
    private static final Object DRAFT = new Object();
    private static final List<String> COPY_PARTS = List.of("reactions", "style", "all");
    private static final String EMOTE_PREVIEW = "emote";
    private static final String ATTACH_FORM = "attach";
    private static final String MENU_ATTACH_FORM = "menuattach";
    private static final String REACTIONS_FORM = "reactions";
    private static final String REACTION_FORM = "reaction";
    private static final String REACTION_PAGE = "reaction-page";
    private static final String EMOTE_PAGE = "emote-page";
    private static final String EMOTES_FORM = "npcemotes";
    private static final String REACTION_NAME = "{reaction-name}";
    private static final String NO_TARGET = "-";
    private static final String SOUND_PREVIEW = "sound";
    private static final String CARRIAGE = "\r";
    private static final String SHOWN = "shown-lines";
    private static final List<String> DRAFTED = List.of("option", "text", "lines", "bool", "number", "int");

    public Dialogs(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                   Supplier<Messages> forms, Supplier<HologramEngine> engine, ObjectService service, EditorMode editor,
                   Templates templates, Supplier<SkinService> skins) {
        this.skins = skins;
        this.templates = templates;
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.forms = forms;
        this.engine = engine;
        this.service = service;
        this.editor = editor;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void tours(TourManager tours) {
        this.tours = tours;
    }

    public void tour(Player player) {
        anchors.remove(player.getUniqueId());
        render(player, Page.of(Page.TOUR_OBJECT, Page.TOUR));
    }

    public void open(Player player, String object) {
        anchors.remove(player.getUniqueId());
        render(player, object == null ? Page.home() : objectPage(object));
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
            case Page.EMOTES, Page.EMOTE_GROUP -> showEmotes(player, page, status);
            case Page.REACTION_ADD -> showReactionAdd(player, page, status);
            case Page.COUNTDOWN -> showCountdownInsert(player, page, status);
            case Page.AUTO_HINT -> showAutoHint(player, page, status);
            case Page.COUNTDOWN_EDIT -> showCountdownEdit(player, page, status);
            case Page.SHOWS -> showShows(player, page, status);
            case Page.SOUNDS, Page.SOUND_GROUP -> showSounds(player, page, status);
            case Page.TOUR -> showTour(player, page, status);
            case Page.TOUR_STATION -> showTourStation(player, page, status);
            case Page.TOUR_EXTRA -> showTourExtra(player, page, status);
            default -> show(player, page, status);
        }
    }

    private void showHome(Player player, Page page, Component status) {
        ObjectList.View view = view(player).browse(null, false, "");
        List<DisplayObject> scoped = ObjectList.scoped(service.store().all(), view,
                Position.of(player.getLocation()), 0.0D);
        Map<String, Integer> counts = ObjectList.kinds(scoped);
        int width = width("dialog.browse.home-width", 200);
        int tool = width("dialog.browse.tool-width", 150);

        List<ActionButton> buttons = new ArrayList<>();
        if (undoable.remove(player.getUniqueId())) buttons.add(undoDelete(player, page, width));
        for (String id : ObjectList.HOME) {
            if (id.equals(KINDS)) {
                counts.forEach((kind, count) -> {
                    if (count > 0) buttons.add(kindButton(player, page, width, kind, count));
                });
                continue;
            }
            buttons.add(switch (id) {
                case "search" -> open(player, page, width, label("search"), searchTip(player), Page.SEARCH);
                case "create" -> open(player, page, width,
                        iconed("button.create", messages.get().text("dialog.home.create")), tip("button.new"),
                        Page.CREATE);
                case "mode" -> button(player, label("mode"), tool,
                        tip("button.mode", "state", onOff(editor.active(player.getUniqueId()))),
                        response -> editor.toggle(player));
                default -> open(player, page, tool, label("editor"), tip("button.editor", "grid", grid(player)),
                        Page.EDITOR);
            });
        }

        if (tours != null) {
            buttons.add(button(player, label("tour"), tool, tip("button.tour"),
                    response -> render(player, Page.push(page, Page.of(Page.TOUR_OBJECT, Page.TOUR)))));
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        body.add(DialogBody.plainMessage(messages.get().text(
                view.world() ? "dialog.home.count-world" : "dialog.home.count",
                "count", String.valueOf(scoped.size())), settings.get().dialogWidth()));
        send(player, page, messages.get().text("dialog.home.title"), body, List.of(), buttons,
                columns("dialog.browse.columns"));
    }

    private ActionButton kindButton(Player player, Page page, int width, String kind, int count) {
        String shown = messages.get().raw("dialog.content." + kind);
        Component label = messages.get().text("dialog.list.option", "label", shown, "count", String.valueOf(count));
        return button(player, iconed("type." + kind, label), width,
                tip("kind", "kind", shown, "count", String.valueOf(count)), response -> {
                    ObjectList.View next = view(player).kind(kind).resume(pages.getOrDefault(player.getUniqueId(), Map.of()));
                    Page target = Page.push(page, new Page(null, Page.LIST, "", false, 0, null));
                    views.put(player.getUniqueId(), next);
                    remember(player, target, next);
                    render(player, target);
                });
    }

    private ActionButton undoDelete(Player player, Page page, int width) {
        return button(player, label("undodelete"), width, tip("button.undodelete"), view -> {
            Replies replies = new Replies(player);
            service.undo(replies.sender(), result -> player.getScheduler().run(plugin,
                    task -> render(player, page, good(heard(replies))), null));
        });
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
        ObjectList.Slice<DisplayObject> slice = ObjectList.slice(arranged, view.page(),
                config.getInt("dialog.browse.per-page", 12));
        remember(player, page, view.page(slice.page()));
        views.put(player.getUniqueId(), view.page(slice.page()));
        pages.computeIfAbsent(player.getUniqueId(), id -> new ConcurrentHashMap<>()).put(view.key(), slice.page());
        int width = width("dialog.browse.button-width", 200);
        int nameLength = config.getInt("dialog.browse.name-length", 22);

        List<ActionButton> buttons = new ArrayList<>();
        if (undoable.remove(player.getUniqueId())) buttons.add(undoDelete(player, page, width));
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
        for (DisplayObject object : slice.entries()) {
            String name = object.name();
            String shown = ObjectList.shorten(name, nameLength);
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
            if (Double.isFinite(distance)) values.put("distance", String.valueOf(Math.round(distance)));
            buttons.add(button(player, iconed("type." + kind(object), label), width, tip("object", values),
                    response -> render(player, Page.push(page, objectPage(name)))));
        }

        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        String empty = arranged.isEmpty() ? ObjectList.empty(view, radius, messages.get()::raw) : null;
        body.add(DialogBody.plainMessage(TextFormat.parse(empty != null ? empty
                        : ObjectList.header(view, slice, messages.get()::raw)),
                settings.get().dialogWidth()));
        send(player, page, messages.get().text("dialog.list.title", "filter", ObjectList.filter(view, messages.get()::raw)),
                body, List.of(), buttons, columns("dialog.browse.columns"));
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
        listViews.remove(event.getPlayer().getUniqueId());
        undoable.remove(event.getPlayer().getUniqueId());
        anchors.remove(event.getPlayer().getUniqueId());
        opened.remove(event.getPlayer().getUniqueId());
        drafts.remove(event.getPlayer().getUniqueId());
        lineSpecs.remove(event.getPlayer().getUniqueId());
        emotePicks.remove(event.getPlayer().getUniqueId());
        soundPicks.remove(event.getPlayer().getUniqueId());
        tourPicks.remove(event.getPlayer().getUniqueId());
        skinHeads.remove(event.getPlayer().getUniqueId());
        fresh.remove(event.getPlayer().getUniqueId());
        countdownDrafts.remove(event.getPlayer().getUniqueId());
        shownItems.remove(event.getPlayer().getUniqueId());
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
        if (page.parent() == null) buttons.add(objectsButton(player, page));
        send(player, page, messages.get().text("dialog.create-title"), intro(status, "create"), inputs, buttons);
    }

    private Component tourTitle(Page page) {
        List<Station> stations = tours.config().stations();
        boolean station = (page.form().equals(Page.TOUR_STATION) || page.form().equals(Page.TOUR_EXTRA))
                && page.index() < stations.size();
        return iconed("button.tour", messages.get().text(station ? "tour.editor.title-station" : "tour.editor.title",
                "name", station ? StateLine.escape(stations.get(page.index()).name()) : ""));
    }

    private boolean tourSave(TourConfig next) {
        try {
            tours.save(next);
            return true;
        } catch (IOException exception) {
            plugin.getLogger().warning("tour.yml: " + exception.getMessage());
            return false;
        }
    }

    private Component tourStatus(boolean saved, String done) {
        return saved ? messages.get().text(done) : messages.get().text("tour.editor.failed");
    }

    private void showTour(Player player, Page page, Component status) {
        TourConfig tour = tours.config();
        int width = settings.get().dialogWidth();
        Tuning look = tours.tuning();
        List<DialogInput> inputs = List.of(
                DialogInput.bool("enabled", messages.get().text("tour.editor.enabled")).initial(tour.enabled()).build(),
                DialogInput.bool("first", messages.get().text("tour.editor.first-join")).initial(tour.onFirstJoin())
                        .build(),
                DialogInput.text("delay", messages.get().text("tour.editor.delay")).width(width)
                        .initial(TourPage.seconds(tour.joinDelayTicks() * 50L)).build(),
                DialogInput.text("world", messages.get().text("tour.editor.world")).width(width)
                        .maxLength(room(settings.get().dialogTextLength(), tour.world()))
                        .initial(tour.world()).build(),
                DialogInput.text("walk", messages.get().text("tour.editor.walk")).width(width)
                        .initial(TourPage.seconds(Math.round(tour.walkSpeed() * 1000.0D))).build(),
                DialogInput.text("bheight", messages.get().text("tour.editor.bubble-height")).width(width)
                        .initial(TourPage.seconds(Math.round(look.bubbleHeight() * 1000.0D))).build(),
                DialogInput.text("bscale", messages.get().text("tour.editor.bubble-scale")).width(width)
                        .initial(TourPage.seconds(Math.round(look.bubbleScale() * 1000.0D))).build(),
                DialogInput.text("bper", messages.get().text("tour.editor.bubble-per-block")).width(width)
                        .initial(TourPage.seconds(Math.round(look.bubblePerBlock() * 1000.0D))).build(),
                DialogInput.text("bback", messages.get().text("tour.editor.bubble-background")).width(width)
                        .initial(String.format(java.util.Locale.ROOT, "%08X", look.bubbleBackground())).build());
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("save"), tip("button.tour"), view -> {
            boolean saved = tourSave(TourPage.bubble(TourPage.walk(TourPage.settings(tours.config(),
                    view.getBoolean("enabled"), view.getBoolean("first"), text(view, "delay"), text(view, "world")),
                    text(view, "walk")), text(view, "bheight"), text(view, "bscale"), text(view, "bper"),
                    text(view, "bback")));
            render(player, page, tourStatus(saved, "tour.editor.saved"));
        }));
        for (int index = 0; index < tour.stations().size(); index++) {
            int at = index;
            Station station = tour.stations().get(index);
            buttons.add(button(player, iconed("button.tourstation", messages.get().text("tour.editor.station",
                    "number", String.valueOf(index + 1), "name", StateLine.escape(station.name()))),
                    tip("tourstation", "pages", String.valueOf(station.text().size())),
                    view -> render(player, Page.push(page, new Page(Page.TOUR_OBJECT, Page.TOUR_STATION, "", false,
                            at, null)))));
        }
        buttons.add(button(player, label("touradd"), tip("touradd"), view -> {
            TourConfig current = tours.config();
            Location eye = player.getEyeLocation();
            TourConfig next = current.add(TourPage.fresh(current.freshName(), eye.getX(), eye.getY(), eye.getZ(),
                    eye.getYaw(), eye.getPitch(), player.getLocation().getY()));
            if (current.world().isBlank()) next = next.with(next.enabled(), next.onFirstJoin(),
                    next.joinDelayTicks(), player.getWorld().getName());
            boolean saved = tourSave(next);
            render(player, saved ? Page.push(page, new Page(Page.TOUR_OBJECT, Page.TOUR_STATION, "", false,
                    next.stations().size() - 1, null)) : page, tourStatus(saved, "tour.editor.added"));
        }));
        if (!tour.stations().isEmpty()) {
            buttons.add(button(player, label("tourwatch"), tip("tourwatch"), view -> watchTour(player, 0)));
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        body.add(DialogBody.plainMessage(messages.get().text("tour.editor.intro",
                "count", String.valueOf(tour.stations().size())), width));
        send(player, page, tourTitle(page), body, inputs, buttons, columns("dialog.browse.columns"));
    }

    private void watchTour(Player player, int first) {
        player.getScheduler().runDelayed(plugin, task -> {
            TourManager.Start result = tours.start(player, first, true);
            if (result != TourManager.Start.OK) {
                messages.get().send(player, "tour.start-" + result.name().toLowerCase(Locale.ROOT));
            }
        }, null, Math.max(2L, settings.get().dialogCloseDelayTicks() + 2L));
    }

    private void showTourStation(Player player, Page page, Component status) {
        TourConfig tour = tours.config();
        int index = page.index();
        if (index < 0 || index >= tour.stations().size()) {
            render(player, page.parent() == null ? Page.of(Page.TOUR_OBJECT, Page.TOUR) : page.parent(), status);
            return;
        }
        Station station = tour.stations().get(index);
        int width = settings.get().dialogWidth();
        String text = TourPage.pages(station.text());
        List<DialogInput> inputs = List.of(
                DialogInput.text("name", messages.get().text("tour.editor.name")).width(width)
                        .maxLength(room(settings.get().dialogTextLength(), station.name()))
                        .initial(station.name()).build(),
                DialogInput.text("text", messages.get().text("tour.editor.text")).width(width)
                        .maxLength(room(Math.max(settings.get().dialogTextLength(), 4000), text))
                        .initial(text)
                        .multiline(TextDialogInput.MultilineOptions.create(null,
                                Math.max(settings.get().dialogTextHeight(), 160)))
                        .build());
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("save"), tip("tourstation", "pages", String.valueOf(station.text().size())),
                view -> tourEdit(player, page, station, view, spot -> spot, "tour.editor.saved")));
        buttons.add(button(player, label("tourcamera"), tip("tourcamera"), view -> {
            Location eye = player.getEyeLocation();
            tourEdit(player, page, station, view, spot -> spot.withCamera(new Station.Spot(eye.getX(), eye.getY(),
                    eye.getZ(), eye.getYaw(), eye.getPitch())), "tour.editor.camera-set");
        }));
        buttons.add(button(player, label("tournpc"), tip("tournpc"), view -> {
            Location feet = player.getLocation();
            tourEdit(player, page, station, view, spot -> spot.withNpc(new Station.Spot(feet.getX(), feet.getY(),
                    feet.getZ(), feet.getYaw(), 0.0F)), "tour.editor.npc-set");
        }));
        buttons.add(button(player, label("tourextra"), tip("tourextra"), view -> {
            if (!tourEdit(player, page, station, view, spot -> spot, null)) return;
            render(player, Page.push(page, new Page(page.object(), Page.TOUR_EXTRA, "", false, index, null)));
        }));
        buttons.add(button(player, label("tourwatch"), tip("tourwatch"), view -> {
            if (tourEdit(player, page, station, view, spot -> spot, null)) watchTour(player, index);
        }));
        buttons.add(button(player, label("up"), tip("tourmove"), view -> tourMove(player, page, station, view, -1)));
        buttons.add(button(player, label("down"), tip("tourmove"), view -> tourMove(player, page, station, view, 1)));
        buttons.add(button(player, label("delete"), tip("tourdelete"), view -> {
            if (!TourPage.same(tours.config(), index, station)) {
                tourChanged(player, page);
                return;
            }
            boolean saved = tourSave(tours.config().remove(index));
            render(player, page.parent() == null ? Page.of(Page.TOUR_OBJECT, Page.TOUR) : page.parent(),
                    tourStatus(saved, "tour.editor.deleted"));
        }));
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        body.add(DialogBody.plainMessage(messages.get().text("tour.editor.spots",
                "camera", station.camera().write(true),
                "npc", station.npc() == null ? messages.get().raw("tour.editor.none") : station.npc().write(false),
                "walk", String.valueOf(station.via().size()), "fly", String.valueOf(station.flyVia().size())),
                width));
        body.add(DialogBody.plainMessage(messages.get().text("tour.editor.pages-hint"), width));
        send(player, page, tourTitle(page), body, inputs, buttons, columns("dialog.browse.columns"));
    }

    private void showTourExtra(Player player, Page page, Component status) {
        TourConfig tour = tours.config();
        int index = page.index();
        if (index < 0 || index >= tour.stations().size()) {
            render(player, page.parent() == null ? Page.of(Page.TOUR_OBJECT, Page.TOUR) : page.parent(), status);
            return;
        }
        Station station = tour.stations().get(index);
        int width = settings.get().dialogWidth();
        Map<String, Object> picked = drafts.remove(player.getUniqueId());
        Station picking = tourPicks.remove(player.getUniqueId());
        String pickedCue = picked != null && picked.get(TOUR_SOUND) instanceof String cue ? cue : null;
        if (pickedCue != null && picking != null && !TourPage.same(tour, index, picking)) {
            tourChanged(player, page);
            return;
        }
        String sound = TourPage.withFirst(station.sounds(), pickedCue);
        String voice = TourPage.voiceText(station.voice());
        String chat = TourPage.lines(station.chat());
        List<DialogInput> inputs = List.of(
                DialogInput.text("fly", messages.get().text("tour.editor.fly")).width(width)
                        .initial(TourPage.seconds(station.flyMillis())).build(),
                DialogInput.text("hold", messages.get().text("tour.editor.hold")).width(width)
                        .initial(TourPage.seconds(station.holdMillis())).build(),
                DialogInput.text("sounds", messages.get().text("tour.editor.sounds")).width(width)
                        .maxLength(room(500, sound)).initial(sound)
                        .multiline(TextDialogInput.MultilineOptions.create(null, 40)).build(),
                DialogInput.text("voice", messages.get().text("tour.editor.voice")).width(width)
                        .maxLength(room(200, voice)).initial(voice).build(),
                DialogInput.text("chat", messages.get().text("tour.editor.chat")).width(width)
                        .maxLength(room(1000, chat)).initial(chat)
                        .multiline(TextDialogInput.MultilineOptions.create(null, 60)).build());
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("save"), tip("tourstation", "pages", String.valueOf(station.text().size())),
                view -> tourEdit(player, page, station, view, spot -> spot, "tour.editor.saved")));
        buttons.add(button(player, label("sounds"), tip("button.sounds"), view -> {
            if (!tourEdit(player, page, station, view, spot -> spot, null)) return;
            tourPicks.put(player.getUniqueId(), tours.config().stations().get(index));
            soundPicks.put(player.getUniqueId(), new SoundPick(TOUR_SOUND, TourPage.firstCue(text(view, "sounds"))));
            render(player, Page.push(page, new Page(page.object(), Page.SOUNDS, TOUR_SOUND, false, 0, null)));
        }));
        buttons.add(button(player, label("tourpathadd"), tip("tourpath"), view -> {
            Location feet = player.getLocation();
            tourEdit(player, page, station, view, spot -> TourPage.addPoint(spot, new Station.Spot(feet.getX(),
                    feet.getY(), feet.getZ(), 0.0F, 0.0F), false), "tour.editor.path-added");
        }));
        buttons.add(button(player, label("tourpathclear"), tip("tourpath"), view -> tourEdit(player, page, station,
                view, spot -> TourPage.clearPoints(spot, false), "tour.editor.path-cleared")));
        buttons.add(button(player, label("tourflyadd"), tip("tourfly"), view -> {
            Location eye = player.getEyeLocation();
            tourEdit(player, page, station, view, spot -> TourPage.addPoint(spot, new Station.Spot(eye.getX(),
                    eye.getY(), eye.getZ(), 0.0F, 0.0F), true), "tour.editor.path-added");
        }));
        buttons.add(button(player, label("tourflyclear"), tip("tourfly"), view -> tourEdit(player, page, station,
                view, spot -> TourPage.clearPoints(spot, true), "tour.editor.path-cleared")));
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        body.add(DialogBody.plainMessage(messages.get().text("tour.editor.extra-intro",
                "walk", String.valueOf(station.via().size()), "fly", String.valueOf(station.flyVia().size())), width));
        send(player, page, tourTitle(page), body, inputs, buttons, columns("dialog.browse.columns"));
    }

    static int room(int limit, String value) {
        return Math.max(limit, value.length());
    }

    private void tourChanged(Player player, Page page) {
        render(player, TourPage.overview(page), messages.get().text("tour.editor.changed"));
    }

    private boolean tourEdit(Player player, Page page, Station shown, DialogResponseView view,
                             java.util.function.UnaryOperator<Station> then, String done) {
        TourConfig tour = tours.config();
        int index = page.index();
        if (!TourPage.same(tour, index, shown)) {
            tourChanged(player, page);
            return false;
        }
        Station form = TourPage.apply(tour.stations().get(index), view.getText("name"), view.getText("text"),
                view.getText("sounds"), view.getText("chat"),
                view.getText("voice"), view.getText("fly"), view.getText("hold"));
        boolean saved = tourSave(tour.replace(index, then.apply(form)));
        if (done != null) render(player, page, tourStatus(saved, done));
        return true;
    }

    private void tourMove(Player player, Page page, Station shown, DialogResponseView view, int direction) {
        if (!tourEdit(player, page, shown, view, spot -> spot, null)) return;
        int index = page.index();
        TourConfig tour = tours.config();
        TourConfig moved = tour.move(index, direction);
        boolean changed = moved != tour;
        boolean saved = !changed || tourSave(moved);
        render(player, changed ? page.at(index + direction) : page, tourStatus(saved, changed
                ? "tour.editor.moved" : "tour.editor.saved"));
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
        Map<String, Object> draft = drafts.remove(player.getUniqueId());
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
        if (REACTIONS_FORM.equals(form.getString("custom"))) {
            showReactions(player, page, object, form, status);
            return;
        }
        YamlConfiguration config = object.config();
        Fresh made = fresh(player, page);
        if (made != null && !adds(config, made)) {
            fresh.remove(player.getUniqueId());
            made = null;
        }
        if (!page.path().isEmpty() && page.item() && YamlPaths.get(config, page.path()) == null) {
            render(player, page.parent());
            return;
        }
        Object shownItem = indexed(page.path()) ? item(config, page.path()) : null;
        Shown earlier = shownItems.get(player.getUniqueId());
        if (draft != null && made == null && earlier != null && earlier.stale(page.object(), page.path(), shownItem)) {
            render(player, page.parent(), messages.get().text("dialog.status.moved"));
            return;
        }
        if (shownItem == null) shownItems.remove(player.getUniqueId());
        else shownItems.put(player.getUniqueId(), new Shown(page.object(), page.path(), shownItem));

        List<Field> fields = new ArrayList<>();
        List<DialogInput> inputs = new ArrayList<>();
        String trigger = reaction(config, page, "trigger");
        String effect = reaction(config, page, "effect");
        String target = reaction(config, page, "target");
        String kind = buttonKind(config, page);
        String clickAction = buttonAction(config, page);
        List<Field> previews = new ArrayList<>();
        EmotePicker.Mode pickMode = EmotePicker.Mode.REACTION;
        List<Field> sounds = new ArrayList<>();
        Map<String, String> soundLabels = new HashMap<>();
        List<Field> skinFields = new ArrayList<>();
        List<LineSpec> sheets = new ArrayList<>();
        for (Map<?, ?> spec : form.getMapList("fields")) {
            if (!FieldFilter.fits(spec, trigger, effect, target, kind, clickAction)) continue;
            if (!FieldFilter.shows(spec, kind(object).toUpperCase(Locale.ROOT))) continue;
            if (!turnFits(spec, config, page)) continue;
            if (spec.containsKey("emotes") && emotes(object).isEmpty()) continue;
            int before = fields.size();
            input(object, config, page, standard(spec, trigger), "f" + fields.size(), fields, inputs, draft);
            if (EMOTE_PREVIEW.equals(spec.get("preview")) && fields.size() > before) {
                previews.add(fields.get(before));
                pickMode = EmotePicker.mode(spec);
            }
            if (SOUND_PREVIEW.equals(spec.get("preview")) && fields.size() > before) {
                sounds.add(fields.get(before));
                soundLabels.put(fields.get(before).id(), String.valueOf(spec.get("label")));
            }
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
                        show(player, page, saved != null ? saved
                                : messages.get().text("dialog.status.unchanged"));
                    })));
        }
        if (!previews.isEmpty()) buttons.add(emotesButton(player, page, fields, previews.get(0), pickMode));
        if (!sounds.isEmpty()) buttons.add(soundButton(player, page, fields, sounds.get(0)));
        for (Field sound : sounds) {
            buttons.add(soundsButton(player, page, fields, sound, sounds.size() == 1 ? label("sounds")
                    : iconed("button.sounds", messages.get().text("dialog.sounds.field",
                    "label", StateLine.escape(soundLabels.get(sound.id()))))));
        }
        if (!skinFields.isEmpty()) buttons.add(skinButton(player, page, fields, skinFields.get(0)));
        for (LineSpec sheet : sheets) buttons.add(linesButton(player, page, fields, sheet, sheets.size() == 1));
        links(player, object, page, form, config, fields, buttons);
        if (EMOTES_FORM.equals(page.form())) emoteSlots(player, page, object, config, fields, buttons);
        boolean root = page.path().isEmpty() && page.form().equals(rootForm(object));
        if (form.getBoolean("carrier-buttons")) hologramButtons(player, page, object, fields, buttons);
        entries(player, page, form, config, fields, buttons);
        for (String key : List.of("actions", "object-actions")) {
            for (String action : form.getStringList(key)) {
                List<String> only = form.getStringList("action-effects." + action);
                if (!only.isEmpty() && !only.contains(effect)) continue;
                buttons.add(action(player, page, action, fields));
            }
        }
        if (page.item() && made == null) itemButtons(player, page, fields, buttons);

        if (buttons.isEmpty()) {
            buttons.add(button(player, label("refresh"), tip("button.refresh"), view -> show(player, page, null)));
        }
        if (root && page.parent() == null) buttons.add(objectsButton(player, page));

        List<DialogBody> body = body(object, page, form, status);
        ItemStack head = skinHeads.remove(player.getUniqueId());
        if (head != null) body.add(0, DialogBody.item(head).showDecorations(false).build());
        send(player, page, pathTitle(page), body, inputs, buttons,
                Math.max(1, form.getInt("columns", settings.get().dialogColumns())));
    }

    private String reactionName(YamlConfiguration config, Page page) {
        if (!REACTION_FORM.equals(page.form())) return "";
        Object entry = YamlPaths.get(config, page.path());
        Map<?, ?> values = entry instanceof ConfigurationSection section ? section.getValues(false)
                : entry instanceof Map<?, ?> map ? map : null;
        for (Fresh made : fresh.values()) {
            if (values == null && made.object().equals(page.object()) && made.path().equals(page.path())) {
                values = made.reaction();
            }
        }
        return values == null ? "" : ReactionsPage.name(values, reactionLayout(), labels());
    }

    private Fresh fresh(Player player, Page page) {
        Fresh made = fresh.get(player.getUniqueId());
        return made != null && made.covers(page) ? made : null;
    }

    private static boolean adds(YamlConfiguration config, Fresh made) {
        List<Map<?, ?>> reactions = config.getMapList(Reaction.KEY);
        if (!made.path().equals(YamlPaths.join(Reaction.KEY, String.valueOf(reactions.size())))) return false;
        List<Object> next = new ArrayList<>(reactions);
        next.add(new LinkedHashMap<>(made.reaction()));
        config.set(Reaction.KEY, next);
        return true;
    }

    private ConfigurationSection reactionLayout() {
        ConfigurationSection layout = forms.get().yaml().getConfigurationSection(REACTION_PAGE);
        return layout == null ? new YamlConfiguration() : layout;
    }

    private void showReactions(Player player, Page page, DisplayObject object, ConfigurationSection form,
                               Component status) {
        ConfigurationSection layout = reactionLayout();
        int width = layout.getInt("button-width", settings.get().dialogButtonWidth());
        List<ReactionsPage.Section> sections = ReactionsPage.sections(layout);
        List<ActionButton> buttons = new ArrayList<>();
        List<Map<?, ?>> reactions = object.config().getMapList(Reaction.KEY);
        Set<Integer> emotes = object.type() == ObjectType.NPC
                ? EmotesPage.owned(reactions, EmotesPage.slots(emoteLayout())) : Set.of();
        ReactionsPage.group(sections, reactions, emotes, layout, labels()).forEach((section, items) -> {
            Page add = Page.push(page, new Page(page.object(), Page.REACTION_ADD, section.add(), false, 0, null));
            buttons.add(button(player, iconed("trigger." + section.add(), TextFormat.parse(Messages.fill(
                            layout.getString("header", "{section}"), "section", StateLine.escape(section.label())))),
                    width, tip("reactionsection", "section", section.label()), view -> render(player, add)));
            for (ReactionsPage.Item item : items) {
                Page next = Page.push(page, new Page(page.object(), REACTION_FORM,
                        YamlPaths.join(Reaction.KEY, String.valueOf(item.index())), true, 0, null));
                buttons.add(button(player, TextFormat.parse(Messages.fill(layout.getString("item", "{name}"),
                                "name", StateLine.escape(item.name()))), width,
                        tip("reactionitem", "name", item.name()), view -> show(player, next, null)));
            }
            if (object.type() == ObjectType.NPC) emoteHints(player, page, object, sections, section, width, buttons);
            if (section.triggers().contains(Trigger.LOOK.name())) autoHint(player, page, object, layout, width, buttons);
        });
        for (String action : form.getStringList("actions")) buttons.add(action(player, page, action, List.of()));
        send(player, page, pathTitle(page), body(object, page, form, status), List.of(), buttons,
                Math.max(1, layout.getInt("columns", 1)));
    }

    private ConfigurationSection emoteLayout() {
        ConfigurationSection layout = forms.get().yaml().getConfigurationSection(EMOTE_PAGE);
        return layout == null ? new YamlConfiguration() : layout;
    }

    private String rigIdle() {
        return plugin.getConfig().getString("npc.rig.idle", "breathe");
    }

    private String autoHintText(DisplayObject object) {
        String kind = LookHint.kind(List.of(object));
        return messages.get().yaml().getString("look-hint." + kind, messages.get().raw("look-hint.standard"));
    }

    private void autoHint(Player player, Page page, DisplayObject object, ConfigurationSection layout, int width,
                          List<ActionButton> buttons) {
        if (!settings.get().lookHint() || !ReactionsPage.automatic(object.config().getMapList(Reaction.KEY),
                object.yaml().contains(Pages.KEY + ":")
                && Pages.read(object.config()) instanceof Pages pages && pages.clickable())) return;
        String text = TextFormat.plain(autoHintText(object));
        Page next = Page.push(page, new Page(page.object(), Page.AUTO_HINT, "", false, 0, null));
        buttons.add(button(player, TextFormat.parse(Messages.fill(layout.getString("automatic", "{text}"),
                        "text", StateLine.escape(text))), width, tip("autohint", "text", text),
                view -> render(player, next)));
    }

    private void showAutoHint(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        Page back = page.parent() == null ? Page.home() : page.parent();
        if (object == null) {
            render(player, back, status);
            return;
        }
        String text = autoHintText(object);
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("hinttext"), tip("button.hinttext", "text", TextFormat.plain(text)), view -> {
            String path = YamlPaths.join(Reaction.KEY, String.valueOf(object.config().getMapList(Reaction.KEY).size()));
            fresh.put(player.getUniqueId(), new Fresh(page.object(), path, ReactionsPage.actionbar(text)));
            show(player, Page.push(back, new Page(page.object(), REACTION_FORM, path, true, 0, null)), null);
        }));
        buttons.add(button(player, label("hintoff"), tip("button.hintoff"), view -> change(player, page, config -> {
            List<Object> reactions = new ArrayList<>(config.getMapList(Reaction.KEY));
            reactions.add(ReactionsPage.actionbar(""));
            config.set(Reaction.KEY, reactions);
        }, (result, outcome) -> render(player, back, result == ObjectStore.Result.OK
                ? messages.get().text("dialog.status.saved") : outcome))));
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        body.add(DialogBody.plainMessage(messages.get().text("dialog.autohint", "text", StateLine.escape(TextFormat.plain(text))),
                settings.get().dialogWidth()));
        send(player, page, pathTitle(page), body, List.of(), buttons);
    }

    private void emoteHints(Player player, Page page, DisplayObject object, List<ReactionsPage.Section> sections,
                            ReactionsPage.Section section, int width, List<ActionButton> buttons) {
        ConfigurationSection layout = emoteLayout();
        boolean rig = rigged(object);
        Page emotes = Page.push(page, new Page(page.object(), EMOTES_FORM, "", false, 0, null));
        for (EmotesPage.Slot slot : EmotesPage.slots(layout)) {
            if (!slot.shows(rig)) continue;
            String at = slot.keyed() ? Trigger.IDLE.name() : slot.add();
            if (ReactionsPage.of(sections, at) != section) continue;
            String current = EmotesPage.current(object.config(), slot, rigIdle(), layout.getString("none", "none"));
            if (current.isEmpty()) continue;
            Emote emote = Emote.parse(current);
            String shown = emote == null ? current : labels().emote(emote);
            buttons.add(button(player, TextFormat.parse(Messages.fill(layout.getString("hint", "{emote}"),
                            "emote", StateLine.escape(shown))), width,
                    tip("emotehint", "slot", slot.label(), "emote", shown), view -> show(player, emotes, null)));
        }
    }

    private void emoteSlots(Player player, Page page, DisplayObject object, YamlConfiguration config, List<Field> fields,
                            List<ActionButton> buttons) {
        ConfigurationSection layout = emoteLayout();
        boolean rig = rigged(object);
        String none = layout.getString("none", "none");
        int width = layout.getInt("button-width", settings.get().dialogButtonWidth());
        for (EmotesPage.Slot slot : EmotesPage.slots(layout)) {
            if (!slot.shows(rig)) continue;
            String current = EmotesPage.current(config, slot, rigIdle(), none);
            Emote emote = Emote.parse(current);
            String shown = current.isEmpty() ? TextFormat.plain(layout.getString("empty", ""))
                    : emote == null ? current : labels().emote(emote);
            Component label = TextFormat.parse(Messages.fill(layout.getString("slot", "{slot}: {emote}"),
                    "slot", StateLine.escape(slot.label()), "emote", current.isEmpty()
                            ? layout.getString("empty", "") : StateLine.escape(shown)));
            EmotePicker.Mode mode = EmotePicker.Mode.REACTION;
            for (EmotePicker.Mode each : EmotePicker.Mode.values()) {
                if (each.name().equalsIgnoreCase(slot.mode())) mode = each;
            }
            EmotePicker.Mode picked = mode;
            buttons.add(button(player, iconed("trigger." + (slot.keyed() ? Trigger.IDLE.name() : slot.add()), label),
                    width, tip("emoteslot", "slot", slot.label(), "emote", shown),
                    view -> edit(player, page, fields, view, null,
                            saved -> openEmotes(player, page, EmotesPage.path(slot), picked, current))));
        }
    }

    private void showReactionAdd(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            render(player, page.parent() == null ? Page.home() : page.parent());
            return;
        }
        ConfigurationSection layout = reactionLayout();
        int width = layout.getInt("add-width", settings.get().dialogButtonWidth());
        List<ActionButton> buttons = new ArrayList<>();
        for (String effect : layout.getStringList("effects")) {
            List<String> only = layout.getStringList("only." + effect);
            if (!only.isEmpty() && !only.contains(object.type().name())) continue;
            String shown = labels().option("effect", effect);
            buttons.add(button(player, iconed("effect." + effect, Component.text(shown)), width,
                    tip("reactionadd", "effect", shown), view -> {
                DisplayObject now = service.store().get(page.object());
                if (now == null || page.parent() == null) {
                    render(player, page);
                    return;
                }
                String path = YamlPaths.join(Reaction.KEY, String.valueOf(now.config().getMapList(Reaction.KEY).size()));
                Map<String, Object> made = new LinkedHashMap<>();
                made.put("trigger", page.path());
                made.put("effect", effect);
                fresh.put(player.getUniqueId(), new Fresh(page.object(), path, made));
                show(player, Page.push(page.parent(), new Page(page.object(), REACTION_FORM, path, true, 0, null)), null);
            }));
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        body.add(DialogBody.plainMessage(TextFormat.parse(layout.getString("add-intro", "")), settings.get().dialogWidth()));
        send(player, page, pathTitle(page), body, List.of(), buttons,
                Math.max(1, layout.getInt("add-columns", 3)));
    }

    private ConfigurationSection countdownLayout() {
        ConfigurationSection layout = forms.get().yaml().getConfigurationSection("countdown-insert");
        return layout == null ? new YamlConfiguration() : layout;
    }

    private void showCountdownInsert(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            render(player, page.parent() == null ? Page.home() : page.parent());
            return;
        }
        countdownDrafts.remove(player.getUniqueId());
        ConfigurationSection layout = countdownLayout();
        int width = layout.getInt("button-width", settings.get().dialogButtonWidth());
        List<ActionButton> buttons = new ArrayList<>();
        ConfigurationSection known = object.config().getConfigurationSection(Countdowns.KEY);
        for (String key : known == null ? List.<String>of() : known.getKeys(false)) {
            ConfigurationSection one = known.getConfigurationSection(key);
            if (one == null) continue;
            String shown = CountdownInsert.describe(one.getValues(false), key, layout);
            Page next = Page.push(page, new Page(object.name(), Page.COUNTDOWN_EDIT,
                    YamlPaths.join(Countdowns.KEY, key), false, CountdownInsert.kind(one.getValues(false)), null));
            buttons.add(button(player, iconed("button.insertcountdown", Component.text(shown)), width,
                    tip("countdownedit", "when", shown, "end", TextFormat.plain(one.getString("end", ""))),
                    view -> render(player, next)));
            String token = Countdowns.token(object.name(), key);
            buttons.add(ActionButton.builder(label("copyplaceholder")).tooltip(tip("button.copyplaceholder", "token", token))
                    .width(layout.getInt("copy-width", settings.get().dialogButtonWidth()))
                    .action(DialogAction.staticAction(ClickEvent.copyToClipboard(token))).build());
        }
        Page fresh = Page.push(page, new Page(object.name(), Page.COUNTDOWN_EDIT, Countdowns.KEY, false,
                Math.max(0, Math.min(CountdownInsert.KINDS.size() - 1, layout.getInt("kind-default", 1))), null));
        buttons.add(button(player, label("newcountdown"), width, tip("button.newcountdown"), view -> render(player, fresh)));
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        send(player, page, pathTitle(page), body, List.of(), buttons, Math.max(1, layout.getInt("columns", 2)));
    }

    private void showCountdownEdit(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        Page list = page.parent() == null ? Page.home() : page.parent();
        boolean fresh = page.path().equals(Countdowns.KEY);
        ConfigurationSection one = object == null || fresh ? null : object.config().getConfigurationSection(page.path());
        if (object == null || !fresh && one == null || !list.form().equals(Page.COUNTDOWN)) {
            render(player, list, status);
            return;
        }
        ConfigurationSection layout = countdownLayout();
        Map<String, Object> old = one == null ? Map.of() : one.getValues(false);
        float standard = (float) layout.getDouble("stay-default", 1.0D);
        CountdownInsert.Values stored = countdownDrafts.getOrDefault(player.getUniqueId(),
                CountdownInsert.values(old, standard));
        boolean fileOnly = !fresh && CountdownInsert.kind(old) >= CountdownInsert.KINDS.size();
        int kind = Math.floorMod(page.index(), CountdownInsert.KINDS.size() + (fileOnly ? 1 : 0));
        boolean other = kind >= CountdownInsert.KINDS.size();
        boolean repeats = other ? CountdownInsert.target(old) != Countdown.Target.DATE
                : CountdownInsert.KINDS.get(kind) != Countdown.Target.DATE;
        int width = settings.get().dialogWidth();
        List<DialogInput> inputs = new ArrayList<>();
        if (!other && CountdownInsert.KINDS.get(kind) == Countdown.Target.DATE) {
            inputs.add(DialogInput.text("date", TextFormat.parse(layout.getString("date", ""))).width(width)
                    .maxLength(room(settings.get().dialogTextLength(), stored.date()))
                    .initial(stored.date()).build());
        }
        if (!other && CountdownInsert.KINDS.get(kind) == Countdown.Target.WEEKLY) {
            List<SingleOptionDialogInput.OptionEntry> days = new ArrayList<>();
            for (java.time.DayOfWeek day : java.time.DayOfWeek.values()) {
                String id = CountdownInsert.name(day);
                days.add(SingleOptionDialogInput.OptionEntry.create(id,
                        Component.text(layout.getString("day-labels." + id, id)),
                        stored.day().isEmpty() ? day == java.time.DayOfWeek.FRIDAY : id.equals(stored.day())));
            }
            inputs.add(DialogInput.singleOption("day", TextFormat.parse(layout.getString("day", "")), days)
                    .width(width).build());
        }
        if (!other) {
            String time = stored.time().isEmpty() ? layout.getString("time-default", "") : stored.time();
            inputs.add(DialogInput.text("time", TextFormat.parse(layout.getString("time", ""))).width(width)
                    .maxLength(room(settings.get().dialogTextLength(), time)).initial(time).build());
        }
        inputs.add(DialogInput.text("end", TextFormat.parse(layout.getString("end", ""))).width(width)
                .maxLength(room(settings.get().dialogTextLength(), stored.end())).initial(stored.end()).build());
        if (repeats) {
            float max = (float) layout.getDouble("stay-max", 60.0D);
            inputs.add(DialogInput.numberRange("stay", TextFormat.parse(layout.getString("stay", "")), 0.0F, max)
                    .step(1.0F).initial(Math.min(max, Math.max(0.0F, Math.round(stored.minutes())))).width(width)
                    .labelFormat(layout.getString("stay-format", "%s: %s")).build());
        }
        List<ActionButton> buttons = new ArrayList<>();
        String often = other ? layout.getString("kinds.OTHER", "") : layout.getString("kinds." + CountdownInsert.KINDS.get(kind).name(), "");
        buttons.add(button(player, TextFormat.parse(Messages.fill(layout.getString("how-often", "{kind}"), "kind", often)),
                tip("button.howoften", "kind", TextFormat.plain(often)), view -> {
                    countdownDrafts.put(player.getUniqueId(), typed(view, stored));
                    render(player, page.at(kind + 1));
                }));
        buttons.add(button(player, label("save"), tip("button.save", "count", String.valueOf(inputs.size())), view -> {
            CountdownInsert.Values typed = typed(view, stored);
            Map<String, Object> countdown = CountdownInsert.build(old, kind, typed, layout);
            if (countdown == null) {
                countdownDrafts.put(player.getUniqueId(), typed);
                render(player, page, TextFormat.parse(layout.getString("bad", "")));
                return;
            }
            AtomicReference<String> key = new AtomicReference<>(fresh ? null : YamlPaths.last(page.path()));
            change(player, page, config -> key.set(CountdownInsert.put(config, key.get(),
                    layout.getString("prefix", "timer"), countdown)), (result, outcome) -> {
                if (result == ObjectStore.Result.OK) {
                    countdownDrafts.remove(player.getUniqueId());
                    messages.get().send(player, "countdown.copy", "token", Countdowns.token(page.object(), key.get()));
                }
                render(player, list, result == ObjectStore.Result.OK
                        ? TextFormat.parse(layout.getString(fresh ? "done" : "changed", "")) : outcome);
            });
        }));
        if (!fresh) {
            String token = Countdowns.token(object.name(), YamlPaths.last(page.path()));
            buttons.add(button(player, label("removecountdown"), tip("button.removecountdown"), view -> change(player, page,
                    config -> {
                        config.set(page.path(), null);
                        Object text = YamlPaths.get(config, list.path());
                        List<String> left = CountdownInsert.strip(textLines(text), token);
                        YamlPaths.set(config, list.path(), text instanceof List<?> || left.size() != 1 ? left : left.getFirst());
                    }, (result, outcome) -> {
                        countdownDrafts.remove(player.getUniqueId());
                        render(player, list, result == ObjectStore.Result.OK
                                ? TextFormat.parse(layout.getString("removed", "")) : outcome);
                    })));
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, width));
        if (other) body.add(DialogBody.plainMessage(TextFormat.parse(layout.getString("other", "")), width));
        send(player, page, pathTitle(page), body, inputs, buttons, Math.max(1, layout.getInt("form-columns", 2)));
    }

    private static CountdownInsert.Values typed(DialogResponseView view, CountdownInsert.Values stored) {
        Float minutes = view.getFloat("stay");
        return new CountdownInsert.Values(view.getText("date") == null ? stored.date() : text(view, "date"),
                view.getText("time") == null ? stored.time() : text(view, "time"),
                view.getText("day") == null ? stored.day() : text(view, "day"),
                view.getText("end") == null ? stored.end() : text(view, "end"),
                minutes == null ? stored.minutes() : minutes);
    }

    private static List<String> textLines(Object raw) {
        List<String> lines = new ArrayList<>();
        if (raw instanceof List<?> list) list.forEach(line -> lines.add(String.valueOf(line)));
        else if (raw != null && !String.valueOf(raw).isEmpty()) lines.add(String.valueOf(raw));
        return lines;
    }

    static boolean turnFits(Map<?, ?> spec, YamlConfiguration config, Page page) {
        if (spec.get("transitions") instanceof List<?> types) {
            Object raw = YamlPaths.get(config, YamlPaths.join(page.path(), "transition.type"));
            String type = TransitionType.parse(raw == null ? null : String.valueOf(raw), TransitionType.NONE).name();
            if (types.stream().noneMatch(entry -> String.valueOf(entry).equals(type))) return false;
        }
        return !(spec.get("personal") instanceof Boolean wanted) || wanted == personal(config);
    }

    static boolean personal(YamlConfiguration config) {
        Pages pages = Pages.read(config);
        return pages != null && (pages.click() || Unfold.turns(config));
    }

    private static boolean bar(YamlConfiguration config) {
        Pages pages = Pages.read(config);
        return pages != null && pages.barRow() >= 0;
    }

    private Map<?, ?> standard(Map<?, ?> spec, String trigger) {
        if (spec.get("standard-from") instanceof String from && plugin.getConfig().get(from) instanceof Number value) {
            Map<Object, Object> filled = new LinkedHashMap<>(spec);
            filled.put("default", value);
            filled.put("empty", value);
            return filled;
        }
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
        if (page.form().equals("image")) return ImageSpec.chosen(config).name();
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
                default -> YamlPaths.get(config, YamlPaths.join(page.path(), key));
            }, (key, value) -> labels().state(key, value, mainWorld(), length))));
        }

        for (Map<?, ?> note : form.getMapList("notes")) {
            if (turnFits(note, config, page)) lines.add(TextFormat.parse(String.valueOf(note.get("text"))));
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
        Object typed = draft == null ? null : draft.get(path);
        boolean drafted = typed != null && DRAFTED.contains(type) && !(spec.get("range") instanceof List<?>);
        int before = fields.size();
        input(object, config, page, spec, id, fields, inputs, type, path,
                drafted ? typed : YamlPaths.get(config, path), drafted ? null : typed);
        if (drafted && fields.size() > before) {
            Field field = fields.get(before);
            fields.set(before, new Field(field.id(), field.path(), field.base(), field.type(), DRAFT));
        }
    }

    private void input(DisplayObject object, YamlConfiguration config, Page page, Map<?, ?> spec, String id,
                       List<Field> fields, List<DialogInput> inputs, String type, String path, Object given,
                       Object typed) {
        Object current = given;
        if (current == null) current = spec.get("default");
        String hint = forms.get().yaml()
                .getString("tooltips.fields." + String.valueOf(spec.get("key")).replace('.', '-'));
        Component label = TextFormat.parse(spec.get("label") + (hint == null ? ""
                : Messages.fill(forms.get().raw("tooltips.field-hint"), "hint", hint)));
        int width = settings.get().dialogWidth();

        if (spec.get("range") instanceof List<?> range && range.size() == 3) {
            slider(spec, range, id, path, page.path(), type, label, YamlPaths.get(config, path),
                    typed instanceof Float moved ? moved : null, fields, inputs);
            return;
        }
        switch (type) {
            case "bool" -> {
                boolean value = Boolean.parseBoolean(String.valueOf(current));
                inputs.add(DialogInput.bool(id, label).initial(value).build());
                fields.add(new Field(id, path, page.path(), type, value));
            }
            case "color" -> color(id, path, page.path(), label, stringify(current), fields, inputs,
                    spec.get("presets") instanceof String set ? "-" + set : "",
                    typed instanceof ColorChoice picked ? picked : null);
            case "option" -> {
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
                } else if (spec.get("options") instanceof List<?> list) {
                    for (Object option : list) values.add(option(option));
                    if (Boolean.TRUE.equals(spec.get("keep")) && current != null) {
                        values = Labels.kept(values, option(current));
                    }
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
                    Component shown = spec.get("labels") instanceof Map<?, ?> own && own.get(value) != null
                            ? TextFormat.parse(String.valueOf(own.get(value))) : Component.text(name);
                    entries.add(SingleOptionDialogInput.OptionEntry.create(value, shown, value.equals(selected)));
                }
                inputs.add(DialogInput.singleOption(id, label, entries).width(width).build());
                Object initial = !emoting || matched ? selected : current;
                fields.add(new Field(id, path, page.path(), type, initial));
            }
            case "choice" -> choice(spec, id, path, page.path(), label, current,
                    typed instanceof String picked ? picked : null, fields, inputs);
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
                        Component label, Object current, Float moved, List<Field> fields, List<DialogInput> inputs) {
        ConfigurationSection unit = forms.get().yaml().getConfigurationSection("units." + spec.get("unit"));
        double factor = unit == null ? 1.0D : unit.getDouble("factor", 1.0D);
        Double stored = current == null ? null : number(String.valueOf(current));
        Double fallback = number(String.valueOf(spec.get("default")));
        Double empty = spec.get("empty") instanceof Number none ? none.doubleValue() : null;
        Slider slider = Slider.of(number(String.valueOf(range.get(0))), number(String.valueOf(range.get(1))),
                number(String.valueOf(range.get(2))), factor, empty, stored, fallback == null ? 0.0D : fallback);
        var builder = DialogInput.numberRange(id, label, slider.start(), slider.end())
                .step(slider.step())
                .initial(moved == null ? slider.initial() : Math.clamp(moved, slider.start(), slider.end()))
                .width(settings.get().dialogWidth());
        if (unit != null) builder.labelFormat(unit.getString("format"));
        inputs.add(builder.build());
        fields.add(new Field(id, path, base, type, slider));
    }

    private void choice(Map<?, ?> spec, String id, String path, String base, Component label, Object current,
                        String picked, List<Field> fields, List<DialogInput> inputs) {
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
                    key.equals(picked == null ? selected : picked)));
        }
        inputs.add(DialogInput.singleOption(id, label, entries).width(settings.get().dialogWidth()).build());
        fields.add(new Field(id, path, base, "choice", new Choice(selected, factor)));
    }

    private void color(String id, String path, String base, Component label, String current,
                       List<Field> fields, List<DialogInput> inputs, String set, ColorChoice typed) {
        List<Map<?, ?>> presets = forms.get().yaml().getMapList("colors.presets" + set);
        List<String> values = presets.stream().map(preset -> String.valueOf(preset.get("value"))).toList();
        ColorChoice choice = ColorChoice.of(current, values);
        ColorChoice seen = typed == null ? choice : typed;
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        for (Map<?, ?> preset : presets) {
            String value = String.valueOf(preset.get("value"));
            entries.add(SingleOptionDialogInput.OptionEntry.create(value,
                    TextFormat.parse(swatch(value) + preset.get("label")), value.equals(seen.choice())));
        }
        int width = settings.get().dialogWidth();
        String shown = swatch(current);
        inputs.add(DialogInput.singleOption(id, shown.isEmpty() ? label : label.append(TextFormat.parse(" " + shown)),
                        entries)
                .width(width).build());
        String own = forms.get().yaml().isString("colors.own" + set) ? "colors.own" + set : "colors.own";
        inputs.add(DialogInput.text(id + OWN, forms.get().text(own))
                .width(width).maxLength(Math.max(COLOR_LENGTH, seen.own().length())).initial(seen.own()).build());
        fields.add(new Field(id, path, base, "color", choice));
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
        String content = kind(object).toUpperCase(Locale.ROOT);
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
            if (Boolean.TRUE.equals(link.get("bar")) && !bar(config)) continue;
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
                view -> {
            if (!moved(player, page)) change(player, page, config -> YamlPaths.set(config, page.path(), null),
                    (result, status) -> render(player, page.parent(), status));
        }));
    }

    private boolean moved(Player player, Page page) {
        DisplayObject object = service.store().get(page.object());
        if (object == null || !indexed(page.path())) return false;
        Shown shown = shownItems.get(player.getUniqueId());
        if (!overtaken(object.config(), page.path(), fresh(player, page), shown == null ? null : shown.item())) {
            return false;
        }
        render(player, page.parent(), messages.get().text("dialog.status.moved"));
        return true;
    }

    static boolean overtaken(YamlConfiguration config, String path, Fresh made, Object shown) {
        return made == null ? !sameItem(config, path, shown) : !adds(config, made);
    }

    static boolean indexed(String path) {
        return path.matches(".*\\.\\d+");
    }

    static boolean sameItem(YamlConfiguration config, String path, Object shown) {
        return Objects.equals(item(config, path), shown);
    }

    static Object item(YamlConfiguration config, String path) {
        return YamlPaths.plain(YamlPaths.get(config, path));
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
            case "shows" -> save(player, page, showsLabel(name), tooltip, fields,
                    saved -> render(player, Page.push(page, Page.of(name, Page.SHOWS))));
            case "fromhand" -> button(player, label, tooltip, view -> fromHand(player, page));
            case "versions" -> button(player, label, tooltip, view -> render(player,
                    Page.push(page, Page.of(name, Page.VERSIONS))));
            case "copystyle" -> button(player, label, tooltip, view -> render(player,
                    Page.push(page, Page.of(name, Page.COPY))));
            case "unfold" -> save(player, page, label, tooltip, fields, saved -> change(player, page,
                    config -> Unfold.apply(config, forms.get().yaml().getConfigurationSection("screens." + page.form()
                            + ".unfold")), (result, status) -> show(player, page, status)));
            case "insertcountdown" -> save(player, page, label, tooltip, fields, saved -> render(player,
                    Page.push(page, new Page(name, Page.COUNTDOWN, YamlPaths.join(page.path(), forms.get().yaml()
                            .getString("screens." + page.form() + ".countdown-key", "text")), false, 0, null))));
            default -> button(player, label, tooltip, view -> show(player, page, null));
        };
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
            return;
        }
        buttons.add(save(player, page, label("attachnew"), tip("button.attachnew", "name", name), fields,
                saved -> newHologramAbove(player, page, object)));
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

    private void detach(Player player, Page page, String hologram) {
        Position now = engine.get().position(hologram);
        run(player, (sender, done) -> service.edit(sender, hologram, config -> {
            if (now != null) now.write(config);
            config.set(Attach.KEY, null);
        }, done), (result, status) -> render(player, page, result == ObjectStore.Result.OK
                ? messages.get().text("dialog.attach.freed", "name", hologram) : status));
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
        List<DialogInput> inputs = List.of(
                DialogInput.singleOption("to", messages.get().text("dialog.menu-attach.target"), entries)
                        .width(width).build(),
                range("ahead", "dialog.menu-attach.ahead", limits, "ahead-range", ahead * 100.0D, width),
                range("height", "dialog.menu-attach.height", limits, "height-range", height * 100.0D, width));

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
            MenuPlace place = MenuPlace.facing(at.x(), at.z(), player.getLocation().getX(),
                    player.getLocation().getZ(), distance);
            run(player, (sender, done) -> service.edit(sender, object.name(), edit -> {
                edit.set("attach.to", to);
                edit.set("attach.offset.x", rounded(place.x()));
                edit.set("attach.offset.y", rounded(up));
                edit.set("attach.offset.z", rounded(place.z()));
                edit.set("position.yaw", (double) place.yaw());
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

    private ActionButton emotesButton(Player player, Page page, List<Field> fields, Field emoteField,
                                      EmotePicker.Mode mode) {
        return button(player, label("emotes"), tip("button.emotes"), view -> {
            drafts.put(player.getUniqueId(), draft(view, fields));
            openEmotes(player, page, emoteField.path(), mode, text(view, emoteField.id()));
        });
    }

    private void openEmotes(Player player, Page page, String path, EmotePicker.Mode mode, String current) {
        emotePicks.put(player.getUniqueId(), new EmotePick(path, mode, current));
        render(player, Page.push(page, new Page(page.object(), Page.EMOTES, path, false, 0, null)));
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
                capable = object != null && rigged(object);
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
        Page origin = emoteOrigin(page);
        if (groups.isEmpty()) {
            render(player, origin, status);
            return;
        }
        boolean showGroup = page.form().equals(Page.EMOTE_GROUP);
        EmotePicker.Group open = null;
        for (EmotePicker.Group group : groups) {
            if (showGroup && group.key().equals(page.path())) open = group;
        }
        if (showGroup && open == null) {
            render(player, page.parent() == null ? origin : page.parent(), status);
            return;
        }
        List<ActionButton> buttons = new ArrayList<>();
        Emote picked = Emote.parse(pick.picked());
        int width = width(showGroup ? "dialog.emotes.button-width" : "dialog.emotes.group-width", showGroup ? 100 : 200);
        if (showGroup) {
            for (Emote emote : open.emotes()) buttons.add(emotePickButton(player, page, emote, emote.equals(picked), width));
        } else {
            for (EmotePicker.Group group : groups) {
                Page next = Page.push(page, new Page(page.object(), Page.EMOTE_GROUP, group.key(), false, 0, null));
                buttons.add(button(player, iconed("emotegroup." + group.key(), Component.text(group.label())), width,
                        tip("emotegroup", "about", group.about(), "count", String.valueOf(group.emotes().size())),
                        view -> render(player, next)));
            }
        }
        EmotesPage.Slot slot = EmotesPage.slot(EmotesPage.slots(emoteLayout()), pick.path());
        if (slot != null) {
            buttons.add(button(player, label("noemote"), width, tip("button.noemote", "slot", slot.label()), view -> {
                emotePicks.remove(player.getUniqueId());
                setSlot(player, origin, object, slot, null, messages.get().text("dialog.status.saved"));
            }));
        }
        boolean marks = !showGroup && !rigged(object) && human(object) && !object.config().getBoolean("rig.enabled", false)
                && !plugin.getConfig().getString("npc.rig.mineskin-key", "").isBlank();
        if (marks) {
            buttons.add(button(player, label("rigon"), width, tip("button.rigon", "name", page.object()),
                    view -> turnRigOn(player, page)));
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        List<Component> lines = new ArrayList<>();
        if (showGroup) {
            lines.add(messages.get().text("dialog.emotes.group", "group", open.label(), "about", open.about()));
            lines.add(messages.get().text("dialog.emotes.help"));
        } else {
            lines.add(messages.get().text("dialog.emotes.pick-kind"));
        }
        if (marks) lines.add(messages.get().text("dialog.emotes.rig-hint"));
        body.add(DialogBody.plainMessage(joined(lines), settings.get().dialogWidth()));
        send(player, page, pathTitle(page), body, List.of(), buttons,
                columns(showGroup ? "dialog.emotes.columns" : "dialog.emotes.group-columns"));
    }

    private static Page emoteOrigin(Page page) {
        Page at = page;
        while (at != null && (at.form().equals(Page.EMOTES) || at.form().equals(Page.EMOTE_GROUP))) at = at.parent();
        return at == null ? Page.home() : at;
    }

    private ActionButton emotePickButton(Player player, Page page, Emote emote, boolean chosen, int width) {
        String key = emote.key();
        String icon = forms.get().yaml().isString("symbols.emote." + key) ? "emote." + key : "emote.other";
        String name = labels().emote(emote);
        Component shownName = chosen ? messages.get().text("dialog.emotes.marked", "emote", StateLine.escape(name))
                : Component.text(name);
        String about = messages.get().yaml().getString("dialog.emote-about." + key,
                messages.get().raw("dialog.emote-about.own"));
        String rig = messages.get().raw(emote.loop() ? "dialog.emotes.loops"
                : emote.rigOnly() ? "dialog.emotes.plays-rig" : "dialog.emotes.plays-same");
        String click = messages.get().raw("dialog.emotes.click-preview");
        return button(player, iconed(icon, shownName), width,
                tip("emotepick", "about", about, "rig", rig, "click", click), view -> {
                    EmotePick pick = emotePicks.get(player.getUniqueId());
                    if (pick == null) {
                        render(player, page);
                        return;
                    }
                    emotePicks.put(player.getUniqueId(), new EmotePick(pick.path(), pick.mode(), key));
                    useEmote(player, page);
                });
    }

    private void turnRigOn(Player player, Page page) {
        change(player, page, config -> config.set("rig.enabled", true), (result, status) -> render(player, page,
                result == ObjectStore.Result.OK ? messages.get().text("dialog.emotes.rig-on") : status));
    }

    private void useEmote(Player player, Page page) {
        EmotePick pick = emotePicks.remove(player.getUniqueId());
        Page back = emoteOrigin(page);
        Emote emote = pick == null ? null : Emote.parse(pick.picked());
        if (emote == null) {
            render(player, back);
            return;
        }
        String shown = StateLine.escape(labels().emote(emote));
        DisplayObject object = service.store().get(page.object());
        EmotesPage.Slot slot = EmotesPage.slot(EmotesPage.slots(emoteLayout()), pick.path());
        if (slot != null && object != null) {
            setSlot(player, back, object, slot, emote.key(), messages.get().text("dialog.preview.saved", "emote", shown));
            return;
        }
        Object stored = object == null ? null : YamlPaths.get(object.config(), pick.path());
        if (stored != null && emote.equals(Emote.parse(String.valueOf(stored)))) {
            render(player, back, messages.get().text("dialog.preview.kept", "emote", shown));
            return;
        }
        if (stored != null) {
            if (moved(player, back)) return;
            change(player, back, config -> YamlPaths.set(config, pick.path(), emote.key()), (result, status) -> {
                Map<String, Object> draft = drafts.get(player.getUniqueId());
                if (draft != null) draft.remove(pick.path());
                if (result == ObjectStore.Result.OK) shownItems.remove(player.getUniqueId());
                render(player, back, result == ObjectStore.Result.OK
                        ? messages.get().text("dialog.preview.saved", "emote", shown) : status);
            });
            return;
        }
        drafts.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(pick.path(), emote.key());
        render(player, back, messages.get().text("dialog.preview.used", "emote", shown));
    }

    private void setSlot(Player player, Page back, DisplayObject object, EmotesPage.Slot slot, String emote,
                         Component done) {
        change(player, back, config -> EmotesPage.apply(config, slot, emote),
                (result, status) -> render(player, back, result == ObjectStore.Result.OK ? done : status));
    }

    private ActionButton linesButton(Player player, Page page, List<Field> fields, LineSpec sheet, boolean single) {
        Component label = iconed("button.lines", messages.get().text(single ? "dialog.lines-one" : "dialog.button.lines",
                "label", StateLine.escape(LineSheet.title(TextFormat.plain(sheet.label())))));
        return save(player, page, label, tip("button.lines"), fields, saved -> {
            lineSpecs.put(player.getUniqueId(), sheet);
            render(player, Page.push(page, new Page(page.object(), Page.LINES, sheet.path(), false, 0, null)), saved);
        });
    }

    private Component showsLabel(String name) {
        DisplayObject object = service.store().get(name);
        String content = object == null ? "TEXT" : object.config().getString("content", "TEXT").toUpperCase(Locale.ROOT);
        return iconed("button.shows", messages.get().text("dialog.button.shows",
                "type", messages.get().raw("dialog.shows." + content)));
    }

    private void showShows(Player player, Page page, Component status) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            render(player, Page.home());
            return;
        }
        String now = object.config().getString("content", "TEXT").toUpperCase(Locale.ROOT);
        Page look = page.parent();
        Page base = look == null ? null : look.parent();
        ConfigurationSection defaults = plugin.getConfig().getConfigurationSection("defaults");
        List<ActionButton> buttons = new ArrayList<>();
        for (String content : Retype.CONTENTS) {
            String name = messages.get().raw("dialog.shows." + content);
            Component text = content.equals(now) ? messages.get().text("dialog.shows.now", "label", name)
                    : messages.get().text("dialog.shows.other", "label", name);
            buttons.add(button(player, iconed("type." + content.toLowerCase(Locale.ROOT), text),
                    tip("button.showsas", "label", name), view -> {
                if (content.equals(now)) {
                    render(player, look == null ? page : look);
                    return;
                }
                change(player, page, config -> Retype.apply(config, defaults, content),
                        (result, done) -> render(player, result == ObjectStore.Result.OK
                                ? Page.push(base, Page.of(page.object(), content.toLowerCase(Locale.ROOT))) : page, done));
            }));
        }
        send(player, page, showsLabel(page.object()), intro(status, "shows", "name", page.object()), List.of(), buttons, 1);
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
        Object opened = draft != null && draft.containsKey(SHOWN) ? draft.get(SHOWN)
                : LineSheet.read(YamlPaths.get(object.config(), page.path()), sheet.split());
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
            DisplayObject now = service.store().get(page.object());
            if (now != null && LineSheet.changed(YamlPaths.get(now.config(), page.path()), used.split(), opened)) {
                render(player, page.parent() == null ? Page.home() : page.parent(),
                        messages.get().text("dialog.status.moved"));
                return;
            }
            List<String> work = new ArrayList<>(lines);
            LineSheet.put(work, index, text(view, "line").replace(CARRIAGE, ""));
            change(player, page, config -> YamlPaths.set(config, page.path(), new ArrayList<>(work)),
                    (result, saved) -> render(player, page.parent() == null ? Page.home() : page.parent(), saved));
        }));
        buttons.add(lineButton(player, page, lines, opened, index, choose, "add", LineSheet::add));
        if (!lines.isEmpty()) {
            buttons.add(lineButton(player, page, lines, opened, index, choose, "remove", LineSheet::remove));
            buttons.add(lineButton(player, page, lines, opened, index, choose, "up", (work, at) -> LineSheet.move(work, at, -1)));
            buttons.add(lineButton(player, page, lines, opened, index, choose, "down", (work, at) -> LineSheet.move(work, at, 1)));
        }
        if (choose) buttons.add(lineButton(player, page, lines, opened, index, true, "selectline", (work, at) -> at));
        send(player, page, iconed("button.lines", messages.get().text("dialog.lines.title",
                "name", page.object(), "label", StateLine.escape(LineSheet.title(TextFormat.plain(used.label()))))),
                body, inputs, buttons);
    }

    private ActionButton lineButton(Player player, Page page, List<String> lines, Object opened, int index,
                                    boolean choose, String key, LineOp op) {
        return button(player, label(key), tip("button.line-" + key), view -> {
            List<String> work = new ArrayList<>(lines);
            LineSheet.put(work, index, text(view, "line").replace(CARRIAGE, ""));
            Float picked = choose ? view.getFloat("select") : null;
            int selected = picked == null ? index : Math.round(picked) - 1;
            int next = op.apply(work, selected);
            Map<String, Object> draft = new HashMap<>();
            draft.put(page.path(), work);
            draft.put(SHOWN, opened);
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
                lookUp(player, page, source, typed);
                return;
            }
            show(player, page, status);
        });
    }

    private void lookUp(Player player, Page page, SkinSource source, String typed) {
        Boolean known = skins.get().state(source);
        if (known != null) {
            showSkin(player, page, source, typed, known);
            return;
        }
        Map<String, Object> kept = new HashMap<>(drafts.getOrDefault(player.getUniqueId(), Map.of()));
        show(player, page, messages.get().text("dialog.skin.searching", "skin", StateLine.escape(typed)));
        long waiting = opened.getOrDefault(player.getUniqueId(), 0L);
        skins.get().whenLoaded(source, found -> player.getScheduler().run(plugin, task -> {
            if (opened.getOrDefault(player.getUniqueId(), 0L) != waiting) return;
            drafts.put(player.getUniqueId(), kept);
            showSkin(player, page, source, typed, found);
        }, null));
    }

    private void showSkin(Player player, Page page, SkinSource source, String typed, boolean found) {
        if (found) skinHeads.put(player.getUniqueId(), head(skins.get().get(source)));
        show(player, page, messages.get().text(found ? "dialog.skin.found" : "dialog.skin.missing",
                "skin", StateLine.escape(typed)));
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

    private ActionButton soundsButton(Player player, Page page, List<Field> fields, Field soundField, Component label) {
        return button(player, label, tip("button.sounds"), view -> {
            drafts.put(player.getUniqueId(), draft(view, fields));
            soundPicks.put(player.getUniqueId(), new SoundPick(soundField.path(), text(view, soundField.id()).trim()));
            render(player, Page.push(page, new Page(page.object(), Page.SOUNDS, soundField.path(), false, 0, null)));
        });
    }

    private void showSounds(Player player, Page page, Component status) {
        SoundPick pick = soundPicks.get(player.getUniqueId());
        Page origin = soundOrigin(page);
        List<SoundPicker.Group> groups = SoundPicker.groups(forms.get().yaml().getMapList("sound-groups"));
        if (pick == null || groups.isEmpty()) {
            render(player, origin, status);
            return;
        }
        boolean showGroup = page.form().equals(Page.SOUND_GROUP);
        SoundPicker.Group open = null;
        for (SoundPicker.Group group : groups) {
            if (showGroup && group.key().equals(page.path())) open = group;
        }
        if (showGroup && open == null) {
            render(player, page.parent() == null ? origin : page.parent(), status);
            return;
        }
        int width = width(showGroup ? "dialog.sounds.button-width" : "dialog.sounds.group-width", showGroup ? 150 : 200);
        String current = SoundPicker.key(pick.typed());
        List<ActionButton> buttons = new ArrayList<>();
        if (showGroup) {
            for (String key : open.sounds()) buttons.add(soundPickButton(player, page, key, key.equals(current), width));
        } else {
            for (SoundPicker.Group group : groups) {
                Page next = Page.push(page, new Page(page.object(), Page.SOUND_GROUP, group.key(), false, 0, null));
                buttons.add(button(player, iconed("soundgroup." + group.key(), Component.text(group.label())), width,
                        tip("soundgroup", "about", group.about(), "count", String.valueOf(group.sounds().size())),
                        view -> render(player, next)));
            }
        }
        List<DialogBody> body = new ArrayList<>();
        if (status != null) body.add(DialogBody.plainMessage(status, settings.get().dialogWidth()));
        body.add(DialogBody.plainMessage(showGroup
                ? joined(List.of(messages.get().text("dialog.sounds.group", "group", open.label(), "about", open.about()),
                messages.get().text("dialog.sounds.help")))
                : messages.get().text("dialog.sounds.pick-kind"), settings.get().dialogWidth()));
        send(player, page, pathTitle(page), body, List.of(), buttons,
                columns(showGroup ? "dialog.sounds.columns" : "dialog.sounds.group-columns"));
    }

    private ActionButton soundPickButton(Player player, Page page, String key, boolean chosen, int width) {
        String name = SoundPicker.name(key);
        Component shown = chosen ? messages.get().text("dialog.sounds.marked", "sound", StateLine.escape(name))
                : Component.text(name);
        return button(player, iconed("form.sound", shown), width, tip("soundpick", "key", key),
                view -> useSound(player, page, key));
    }

    private void useSound(Player player, Page page, String key) {
        SoundPick pick = soundPicks.remove(player.getUniqueId());
        Page back = soundOrigin(page);
        if (pick == null) {
            render(player, back);
            return;
        }
        String value = SoundPicker.with(pick.typed(), key);
        SoundCue cue = SoundCue.parse(value);
        if (cue != null) player.playSound(player.getLocation(), cue.key(), cue.volume(), cue.pitch());
        drafts.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(pick.path(), value);
        render(player, back, messages.get().text("dialog.sounds.used", "sound", StateLine.escape(key)));
    }

    private static Page soundOrigin(Page page) {
        Page at = page;
        while (at != null && (at.form().equals(Page.SOUNDS) || at.form().equals(Page.SOUND_GROUP))) at = at.parent();
        return at == null ? Page.home() : at;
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

    static Map<String, Object> draft(DialogResponseView view, List<Field> fields) {
        Map<String, Object> values = new HashMap<>();
        for (Field field : fields) {
            Object value;
            if (field.initial() instanceof Slider) {
                value = view.getFloat(field.id());
            } else if (field.initial() instanceof ColorChoice) {
                String picked = view.getText(field.id());
                String own = view.getText(field.id() + OWN);
                value = picked == null || own == null ? null : new ColorChoice(picked, own);
            } else {
                value = field.type().equals("bool") ? view.getBoolean(field.id()) : view.getText(field.id());
            }
            if (value instanceof String text) value = text.replace(CARRIAGE, "");
            if (value != null && !untouched(field.initial(), value)) values.put(field.path(), value);
        }
        return values;
    }

    private static boolean untouched(Object initial, Object value) {
        if (initial instanceof Slider slider) return slider.unchanged((Float) value);
        if (initial instanceof ColorChoice choice) {
            ColorChoice typed = (ColorChoice) value;
            return choice.changed(typed.choice(), typed.own()) == null;
        }
        if (initial instanceof Choice choice) return choice.selected().equals(value);
        return value.equals(initial);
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
        editor.leave(player, target);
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
        if (!riders.isEmpty()) {
            body.addAll(intro(null, riders.size() == 1 ? "delete-follower" : "delete-followers",
                    "names", String.join(", ", riders)));
        }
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
                            undoable.add(player.getUniqueId());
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
        Fresh made = fresh(player, page);
        if (moved(player, page)) return;
        if (made != null) changes.add(config -> adds(config, made));
        for (Field field : fields) {
            if (field.initial() instanceof ColorChoice choice) {
                String value = choice.changed(view.getText(field.id()), view.getText(field.id() + OWN));
                if (value != null && !ColorChoice.usable(value)) {
                    drafts.put(player.getUniqueId(), draft(view, fields));
                    show(player, page, bad(TextFormat.plain(Messages.fill(messages.get().raw("invalid.tint"),
                            "prefix", "", "key", field.path(), "value", value))));
                    return;
                }
            }
            Consumer<YamlConfiguration> change = changed(field, view);
            if (change != null) changes.add(change);
        }
        if (extra != null) changes.add(extra);
        if (changes.isEmpty()) {
            then.accept(null);
            return;
        }
        change(player, page, config -> changes.forEach(change -> change.accept(config)), (result, status) -> {
            if (result == ObjectStore.Result.OK) {
                if (made != null) fresh.remove(player.getUniqueId(), made);
                then.accept(status);
            } else {
                drafts.put(player.getUniqueId(), draft(view, fields));
                show(player, page, status);
            }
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
        if (field.type().equals("bool")) {
            Boolean value = view.getBoolean(field.id());
            if (value == null || value.equals(field.initial())) return null;
            return config -> YamlPaths.set(config, field.path(), value);
        }
        String raw = view.getText(field.id());
        if (raw == null || raw.replace("\r", "").equals(field.initial())) return null;
        String value = raw.replace("\r", "");

        return switch (field.type()) {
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
            case Page.SEARCH -> messages.get().raw("dialog.back.search");
            default -> {
                if (target.object() == null) yield messages.get().raw("dialog.back.menu");
                String step = step(target);
                yield step.isEmpty() ? target.object() : step;
            }
        };
    }

    private Component label(String key) {
        return iconed("button." + key, messages.get().text("dialog.button." + key));
    }

    Component pathTitle(Page page) {
        if (Page.TOUR_OBJECT.equals(page.object())) return tourTitle(page);
        DisplayObject object = service.store().get(page.object());
        List<String> steps = new ArrayList<>();
        for (Page at = page; at != null && java.util.Objects.equals(at.object(), page.object()); at = at.parent()) {
            if (object != null && at.path().isEmpty() && at.form().equals(rootForm(object))) break;
            String step = step(at);
            if (!step.isEmpty() && (steps.isEmpty() || !steps.getFirst().equals(step))) steps.addFirst(step);
        }
        ConfigurationSection paths = forms.get().yaml().getConfigurationSection("paths");
        StringBuilder text = new StringBuilder(Messages.fill(paths == null ? "{name}" : paths.getString("root", "{name}"),
                "name", StateLine.escape(page.object()),
                "kind", object == null ? "" : messages.get().raw("dialog.content." + ObjectList.kind(object))));
        for (String step : steps) {
            text.append(Messages.fill(paths == null ? " {step}" : paths.getString("step", " {step}"),
                    "step", StateLine.escape(step)));
        }
        String icon = object == null ? "" : steps.isEmpty() ? "type." + kind(object) : icon(page);
        return iconed(icon, TextFormat.parse(text.toString()));
    }

    private String step(Page page) {
        String label;
        if (page.form().equals(Page.REACTION_ADD)) {
            ReactionsPage.Section section = ReactionsPage.of(ReactionsPage.sections(reactionLayout()), page.path());
            return Messages.fill(forms.get().yaml().getString("paths.pages.reactionadd.label", ""),
                    "section", section == null ? page.path() : section.label());
        }
        if (page.form().equals(Page.COUNTDOWN_EDIT)) {
            DisplayObject object = service.store().get(page.object());
            ConfigurationSection one = object == null ? null : object.config().getConfigurationSection(page.path());
            return one == null || page.path().equals(Countdowns.KEY) ? countdownLayout().getString("new-label", "")
                    : CountdownInsert.describe(one.getValues(false), YamlPaths.last(page.path()), countdownLayout());
        }
        if (page.form().equals(Page.SOUND_GROUP)) {
            for (SoundPicker.Group group : SoundPicker.groups(forms.get().yaml().getMapList("sound-groups"))) {
                if (page.path().equals(group.key())) return group.label();
            }
        }
        if (page.form().equals(Page.EMOTE_GROUP)) {
            for (Map<?, ?> group : forms.get().yaml().getMapList("emote-groups")) {
                if (page.path().equals(String.valueOf(group.get("key")))) return String.valueOf(group.get("label"));
            }
        }
        EmotesPage.Slot slot = page.form().equals(Page.EMOTES)
                ? EmotesPage.slot(EmotesPage.slots(emoteLayout()), page.path()) : null;
        if (slot != null) return slot.label();
        if (page.form().startsWith("@")) {
            label = forms.get().yaml().getString("paths.pages." + page.form().substring(1) + ".label", "");
        } else {
            String title = forms.get().yaml().getString("screens." + page.form() + ".title", "");
            if (title.contains(REACTION_NAME)) {
                DisplayObject object = service.store().get(page.object());
                return object == null ? "" : lastStep(TextFormat.plain(Messages.fill(title, "reaction-name",
                        StateLine.escape(reactionName(object.config(), page)))));
            }
            label = lastStep(TextFormat.plain(title));
        }
        if (label.isEmpty() || !page.item()) return label;
        String key = YamlPaths.last(page.path());
        return label + " " + (key.matches("\\d+") ? String.valueOf(Integer.parseInt(key) + 1) : key);
    }

    static String lastStep(String title) {
        int cut = title.lastIndexOf('▷');
        return cut < 0 ? "" : title.substring(cut + 1).trim();
    }

    private String icon(Page page) {
        if (!page.form().startsWith("@")) return "form." + page.form();
        String icon = forms.get().yaml().getString("paths.pages." + page.form().substring(1) + ".icon", "");
        return icon.isEmpty() ? "" : "button." + icon;
    }

    static String symbol(ConfigurationSection forms, String id) {
        String path = "symbols." + id;
        return id == null || id.isBlank() || !forms.isString(path) ? "" : forms.getString(path, "");
    }

    private Component iconed(String id, Component text) {
        String icon = symbol(forms.get().yaml(), id);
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
        if (page.object() != null) title = pathTitle(page);
        ActionButton back = page.parent() == null || page.form().equals(Page.HOME)
                ? button(player, label("close"), tip("button.close"), view -> {
                    opened.merge(player.getUniqueId(), 1L, Long::sum);
                    player.closeDialog();
                })
                : back(player, page.parent());
        boolean bedrock = Bedrock.detect(settings.get().bedrockEnabled()).is(player.getUniqueId());
        ActionButton exit = bedrock ? BedrockDialog.button(back) : back;
        List<ActionButton> actions = bedrock ? BedrockDialog.buttons(buttons) : buttons;
        DialogBase base = DialogBase.builder(bedrock ? BedrockDialog.readable(BedrockDialog.text(title)) : title).canCloseWithEscape(true)
                .pause(false).afterAction(bedrock ? BedrockDialog.AFTER_CLICK : AFTER_CLICK).body(bedrock ? BedrockDialog.body(body) : body)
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
