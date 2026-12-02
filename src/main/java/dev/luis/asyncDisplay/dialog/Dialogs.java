package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.animation.SlidePreset;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.Snap;
import dev.luis.asyncDisplay.editor.Wand;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.render.HologramEngine;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.YamlPaths;
import org.bukkit.inventory.PlayerInventory;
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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class Dialogs {

    private record Field(String path, String base, String type, Object initial) {
    }

    private static final String KEEP = "-";
    private static final String NPC = "NPC";

    private final JavaPlugin plugin;
    private final Supplier<Settings> settings;
    private final Supplier<Messages> messages;
    private final Supplier<Messages> forms;
    private final Supplier<HologramEngine> engine;
    private final ObjectService service;
    private final Wand wand;

    public Dialogs(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                   Supplier<Messages> forms, Supplier<HologramEngine> engine, ObjectService service, Wand wand) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.forms = forms;
        this.engine = engine;
        this.service = service;
        this.wand = wand;
    }

    public void open(Player player, String object) {
        if (object == null) list(player, 0);
        else render(player, objectPage(object));
    }

    public void list(Player player, int page) {
        render(player, Page.list(page));
    }

    public void create(Player player) {
        render(player, Page.of(null, Page.CREATE));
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
        };
    }

    private static String kind(DisplayObject object) {
        String kind = object.type() == ObjectType.HOLOGRAM
                ? object.config().getString("content", "TEXT") : object.type().name();
        return kind.toLowerCase(Locale.ROOT);
    }

    private void render(Player player, Page page) {
        switch (page.form()) {
            case Page.LIST -> showList(player, page);
            case Page.CREATE -> showCreate(player, page);
            case Page.DELETE -> confirmDelete(player, page);
            case Page.EDITOR -> showEditor(player, page);
            default -> show(player, page);
        }
    }

    private void showList(Player player, Page page) {
        List<DisplayObject> objects = service.store().all().stream()
                .sorted(Comparator.comparing(DisplayObject::name)).toList();
        int size = settings.get().dialogPageSize();
        int pages = Math.max(1, (objects.size() + size - 1) / size);
        int current = Math.max(0, Math.min(pages - 1, page.index()));
        Page here = page.at(current);

        List<ActionButton> buttons = new ArrayList<>();
        for (DisplayObject object : objects.subList(Math.min(objects.size(), current * size),
                Math.min(objects.size(), (current + 1) * size))) {
            String name = object.name();
            buttons.add(button(player, iconed("type." + kind(object), Component.text(name)),
                    view -> render(player, Page.push(here, objectPage(name)))));
        }
        buttons.add(button(player, label("create"),
                view -> render(player, Page.push(here, Page.of(null, Page.CREATE)))));
        buttons.add(button(player, label("wand"), view -> wand.give(player)));
        buttons.add(editorButton(player, here));
        if (current > 0) buttons.add(button(player, label("previous"), view -> render(player, here.at(current - 1))));
        if (current < pages - 1) buttons.add(button(player, label("next"), view -> render(player, here.at(current + 1))));

        Component title = messages.get().text("dialog.list-title",
                "count", String.valueOf(objects.size()), "page", String.valueOf(current + 1),
                "pages", String.valueOf(pages));
        send(player, here, title, body("list"), List.of(), buttons);
    }

    private void showCreate(Player player, Page page) {
        List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
        for (String content : List.of("TEXT", "ITEM", "BLOCK", NPC)) {
            String id = content.toLowerCase(Locale.ROOT);
            options.add(SingleOptionDialogInput.OptionEntry.create(content,
                    iconed("type." + id, messages.get().text("dialog.content." + id)), options.isEmpty()));
        }
        List<DialogInput> inputs = List.of(
                DialogInput.text("name", label("name")).width(settings.get().dialogWidth()).build(),
                DialogInput.singleOption("content", label("type"), options)
                        .width(settings.get().dialogWidth()).build());

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("create"), view -> {
            String name = text(view, "name").trim().toLowerCase(Locale.ROOT);
            Consumer<ObjectStore.Result> then = result -> render(player,
                    result == ObjectStore.Result.OK ? Page.push(page.parent(), objectPage(name)) : page);
            String content = text(view, "content");
            if (content.equals(NPC)) service.createNpc(player, name, null, inFront(player), then);
            else service.create(player, name, content, inFront(player), then);
        }));
        if (page.parent() == null) buttons.add(objectsButton(player, page));
        send(player, page, messages.get().text("dialog.create-title"), body("create"), inputs, buttons);
    }

    private void showEditor(Player player, Page page) {
        Snap snap = wand.snap(player);
        List<DialogInput> inputs = List.of(
                DialogInput.bool("snap", messages.get().text("dialog.editor.snap")).initial(snap.on()).build(),
                steps("move", settings.get().snapMoveSteps(), snap.move()),
                steps("angle", settings.get().snapAngleSteps(), snap.angle()));
        List<ActionButton> buttons = List.of(button(player, label("save"), view -> {
            Boolean on = view.getBoolean("snap");
            Double move = number(text(view, "move"));
            Double angle = number(text(view, "angle"));
            wand.snap(player, new Snap(on == null ? snap.on() : on,
                    move == null ? snap.move() : move, angle == null ? snap.angle() : angle));
            render(player, page);
        }));
        send(player, page, iconed("button.editor", messages.get().text("dialog.editor.title")), body("editor"),
                inputs, buttons);
    }

    private DialogInput steps(String id, List<Double> values, double current) {
        double selected = values.contains(current) ? current : values.get(0);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        for (double value : values) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(Wand.number(value),
                    messages.get().text("dialog.editor." + id + "-value", "value", Wand.number(value)),
                    value == selected));
        }
        return DialogInput.singleOption(id, messages.get().text("dialog.editor." + id), entries)
                .width(settings.get().dialogWidth()).build();
    }

    private ActionButton editorButton(Player player, Page page) {
        return button(player, label("editor"),
                view -> render(player, Page.push(page, Page.of(null, Page.EDITOR))));
    }

    private ActionButton objectsButton(Player player, Page page) {
        return button(player, label("objects"), view -> render(player, Page.push(page, Page.list(0))));
    }

    public Position inFront(Player player) {
        Location eye = player.getEyeLocation();
        Vector target = eye.toVector().add(eye.getDirection().multiply(settings.get().spawnDistance()));
        float yaw = (float) Math.floorMod(Math.round(player.getYaw()) + 180, 360);
        return new Position(player.getWorld().getName(), target.getX(), target.getY(), target.getZ(), yaw, 0.0F);
    }

    private void show(Player player, Page page) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            messages.get().send(player, "object.unknown", "name", page.object());
            Page rest = page.without(page.object());
            if (rest != null) render(player, rest);
            return;
        }
        ConfigurationSection form = forms.get().yaml().getConfigurationSection("forms." + page.form());
        if (form == null) return;
        YamlConfiguration config = object.config();
        if (!page.path().isEmpty() && page.item() && YamlPaths.get(config, page.path()) == null) {
            render(player, page.parent());
            return;
        }

        List<Field> fields = new ArrayList<>();
        List<DialogInput> inputs = new ArrayList<>();
        for (Map<?, ?> spec : form.getMapList("fields")) {
            input(config, page, spec, "f" + fields.size(), fields, inputs);
        }

        List<ActionButton> buttons = new ArrayList<>();
        if (!fields.isEmpty()) {
            buttons.add(save(player, page, label("save"), fields, () -> show(player, page)));
        }
        links(player, page, form, config, fields, buttons);
        entries(player, page, form, config, fields, buttons);
        for (String key : List.of("actions", "object-actions")) {
            for (String action : form.getStringList(key)) {
                buttons.add(action(player, page, action, fields));
            }
        }
        if (page.item()) itemButtons(player, page, fields, buttons);

        if (buttons.isEmpty()) buttons.add(button(player, label("refresh"), view -> show(player, page)));
        boolean root = page.path().isEmpty() && page.form().equals(rootForm(object));
        if (root && page.parent() == null) buttons.add(objectsButton(player, page));

        Component title = TextFormat.parse(Messages.fill(form.getString("title", page.form()), "name", object.name()));
        send(player, page, iconed(root ? "type." + kind(object) : "form." + page.form(), title),
                body(object, page), inputs, buttons);
    }

    private List<DialogBody> body(String form, String... replacements) {
        List<Component> lines = forms.get().yaml().getStringList("bodies." + form).stream()
                .map(line -> TextFormat.parse(Messages.fill(line, replacements)))
                .toList();
        if (lines.isEmpty()) return List.of();
        return List.of(DialogBody.plainMessage(Component.join(JoinConfiguration.newlines(), lines),
                settings.get().dialogWidth()));
    }

    private List<DialogBody> body(DisplayObject object, Page page) {
        List<DialogBody> body = new ArrayList<>();
        if (forms.get().yaml().getStringList("preview.object").contains(page.form())) {
            body.add(DialogBody.item(preview(object)).showDecorations(false).build());
        }
        ConfigurationSection equipment = object.config().getConfigurationSection("equipment");
        if (equipment != null && forms.get().yaml().getStringList("preview.equipment").contains(page.form())) {
            for (String slot : equipment.getKeys(false)) {
                ItemStack worn = HologramEngine.item(equipment.getString(slot, ""));
                if (!worn.isEmpty()) body.add(DialogBody.item(worn).showDecorations(false).build());
            }
        }
        Position at = object.position();
        body.addAll(body(page.form(), "name", object.name(), "type", kind(object), "world", at.world(),
                "x", rounded(at.x()), "y", rounded(at.y()), "z", rounded(at.z())));
        return body;
    }

    private static String rounded(double value) {
        return Wand.number(Math.round(value * 100.0D) / 100.0D);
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

    private void input(YamlConfiguration config, Page page, Map<?, ?> spec, String id,
                       List<Field> fields, List<DialogInput> inputs) {
        String type = String.valueOf(spec.get("type"));
        String path = YamlPaths.join(page.path(), String.valueOf(spec.get("key")));
        Object current = type.equals("preset") ? KEEP : YamlPaths.get(config, path);
        if (current == null) current = spec.get("default");
        Component label = TextFormat.parse(String.valueOf(spec.get("label")));
        int width = settings.get().dialogWidth();

        switch (type) {
            case "bool" -> {
                boolean value = Boolean.parseBoolean(String.valueOf(current));
                inputs.add(DialogInput.bool(id, label).initial(value).build());
                fields.add(new Field(path, page.path(), type, value));
            }
            case "option", "preset" -> {
                List<String> values = new ArrayList<>();
                if (type.equals("preset")) {
                    values.add(KEEP);
                    for (SlidePreset preset : SlidePreset.values()) values.add(preset.name());
                } else if (spec.get("options") instanceof List<?> list) {
                    for (Object option : list) values.add(option(option));
                }
                String selected = values.get(0);
                for (String value : values) {
                    if (value.equalsIgnoreCase(option(current))) selected = value;
                }
                List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
                for (String value : values) {
                    entries.add(SingleOptionDialogInput.OptionEntry.create(value, Component.text(value),
                            value.equals(selected)));
                }
                inputs.add(DialogInput.singleOption(id, label, entries).width(width).build());
                fields.add(new Field(path, page.path(), type, selected));
            }
            default -> {
                String value = stringify(current);
                int max = Math.max(settings.get().dialogTextLength(), value.length());
                TextDialogInput.Builder builder = DialogInput.text(id, label)
                        .width(width).maxLength(max).initial(value);
                if (type.equals("lines")) {
                    builder.multiline(TextDialogInput.MultilineOptions.create(null, settings.get().dialogTextHeight()));
                }
                inputs.add(builder.build());
                fields.add(new Field(path, page.path(), type, value));
            }
        }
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

    private void links(Player player, Page page, ConfigurationSection form, YamlConfiguration config,
                       List<Field> fields, List<ActionButton> buttons) {
        String content = config.getString("content", "TEXT").toUpperCase(Locale.ROOT);
        List<Map<?, ?>> all = new ArrayList<>(form.getMapList("links"));
        all.addAll(form.getMapList("extra-links"));
        for (Map<?, ?> link : all) {
            if (link.get("when") instanceof List<?> when && !when.contains(content)) continue;
            String path = YamlPaths.join(page.path(), link.get("path") == null ? "" : String.valueOf(link.get("path")));
            String target = String.valueOf(link.get("form"));
            Page next = Page.push(page, new Page(page.object(), target, path, false, 0, null));
            buttons.add(save(player, page,
                    iconed("form." + target, TextFormat.parse(String.valueOf(link.get("label")))), fields,
                    () -> show(player, next)));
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

        for (Map.Entry<String, Object> item : items.entrySet()) {
            Component text = map ? messages.get().text("dialog.entry-named", "key", item.getKey())
                    : messages.get().text("dialog.entry",
                    "key", String.valueOf(Integer.parseInt(item.getKey()) + 1),
                    "text", TextFormat.plain(String.valueOf(item.getValue())));
            Page next = Page.push(page,
                    new Page(page.object(), itemForm, YamlPaths.join(path, item.getKey()), true, 0, null));
            buttons.add(save(player, page, iconed("form." + itemForm, text), fields, () -> show(player, next)));
        }

        buttons.add(button(player, label("add"), view -> edit(player, page, fields, view, target -> {
            Object fresh = list.get("new");
            Object template = fresh instanceof ConfigurationSection section ? section.getValues(true) : fresh;
            if (map) {
                int number = 1;
                while (target.get(path + ".page" + number) != null) number++;
                target.createSection(path + ".page" + number, template instanceof Map<?, ?> values ? values : Map.of());
            } else {
                int size = YamlPaths.get(target, path) instanceof List<?> elements ? elements.size() : 0;
                if (size == 0) target.set(path, new ArrayList<>());
                YamlPaths.set(target, path + "." + size, template instanceof Map<?, ?> values
                        ? new LinkedHashMap<>(values) : template);
            }
        }, () -> show(player, page))));
    }

    private static String summary(Object element) {
        Object text = element instanceof Map<?, ?> map ? map.get("text") : element;
        if (text instanceof List<?> lines) return lines.isEmpty() ? "" : String.valueOf(lines.get(0));
        return text == null ? "" : String.valueOf(text);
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
        buttons.add(button(player, label("remove"), view -> service.edit(player, page.object(),
                config -> YamlPaths.set(config, page.path(), null), result -> render(player, page.parent()))));
    }

    private ActionButton move(Player player, Page page, List<Field> fields, String name, String parent,
                              int index, int by) {
        return button(player, label(name), view -> edit(player, page, fields, view, config -> {
            if (!(YamlPaths.get(config, parent) instanceof List<?> elements)) return;
            int target = index + by;
            if (target < 0 || target >= elements.size()) return;
            List<Object> copy = new ArrayList<>(elements);
            java.util.Collections.swap(copy, index, target);
            YamlPaths.set(config, parent, copy);
        }, () -> render(player, page.parent())));
    }

    private ActionButton action(Player player, Page page, String action, List<Field> fields) {
        String name = page.object();
        Component label = label(action);
        return switch (action) {
            case "grab" -> save(player, page, label, fields, () -> wand.grab(player, name));
            case "movehere" -> button(player, label, view -> {
                Position target = inFront(player);
                service.edit(player, name, config -> engine.get().place(config, target), result -> show(player, page));
            });
            case "copyequipment" -> button(player, label, view -> copyEquipment(player, page));
            case "addpoint" -> save(player, page, label, fields,
                    () -> service.addPoint(player, name, 0L, result -> show(player, page)));
            case "removepoint" -> button(player, label,
                    view -> service.removePoint(player, name, -1, result -> show(player, page)));
            case "clearpoints" -> button(player, label,
                    view -> service.clearPoints(player, name, result -> show(player, page)));
            case "recordpoints" -> save(player, page, label, fields, () -> wand.record(player, name));
            case "wave", "swing", "sit", "look-around" -> save(player, page, label, fields, () -> {
                engine.get().emote(name, player.getUniqueId(), Emote.parse(action));
                show(player, page);
            });
            case "teleport" -> button(player, label, view -> teleport(player, name));
            case "duplicate" -> save(player, page, label, fields, () -> {
                String copy = service.freeName(name);
                service.duplicate(player, name, copy, inFront(player), result -> render(player,
                        result == ObjectStore.Result.OK ? Page.push(page.parent(), objectPage(copy)) : page));
            });
            case "delete" -> button(player, label,
                    view -> render(player, Page.push(page, Page.of(name, Page.DELETE))));
            case "center" -> button(player, label, view -> center(player, name, result -> show(player, page)));
            case "editor" -> editorButton(player, page);
            case "undo" -> button(player, label, view -> service.undo(player, result -> show(player, page)));
            case "play", "trigger" -> save(player, page, label, fields, () -> {
                engine.get().skip(name);
                show(player, page);
            });
            case "fromhand" -> button(player, label, view -> fromHand(player, page));
            default -> button(player, label, view -> show(player, page));
        };
    }

    private void fromHand(Player player, Page page) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (wand.isWand(held)) held = player.getInventory().getItemInOffHand();
        boolean block = page.form().equals("block");
        if (held.isEmpty() || block && !held.getType().isBlock()) {
            messages.get().send(player, block ? "object.no-block" : "object.no-item");
            show(player, page);
            return;
        }
        String value = block
                ? held.getType().createBlockData().getAsString()
                : held.getType().getKey() + held.getItemMeta().getAsComponentString();
        service.edit(player, page.object(), config -> config.set(block ? "block" : "item", value),
                result -> show(player, page));
    }

    private void copyEquipment(Player player, Page page) {
        PlayerInventory inventory = player.getInventory();
        Map<String, ItemStack> worn = new LinkedHashMap<>();
        worn.put("main-hand", inventory.getItemInMainHand());
        worn.put("off-hand", inventory.getItemInOffHand());
        worn.put("helmet", inventory.getHelmet());
        worn.put("chestplate", inventory.getChestplate());
        worn.put("leggings", inventory.getLeggings());
        worn.put("boots", inventory.getBoots());
        Map<String, String> values = new LinkedHashMap<>();
        worn.forEach((slot, item) -> values.put(slot, item == null || item.isEmpty() || wand.isWand(item) ? null
                : item.getType().getKey() + item.getItemMeta().getAsComponentString()));
        service.edit(player, page.object(),
                config -> values.forEach((slot, value) -> config.set("equipment." + slot, value)),
                result -> show(player, page));
    }

    public void teleport(Player player, String name) {
        Position position = engine.get().position(name);
        if (position == null) {
            messages.get().send(player, "object.unknown", "name", name);
            return;
        }
        org.bukkit.World world = org.bukkit.Bukkit.getWorld(position.world());
        if (world == null) {
            messages.get().send(player, "object.no-world", "world", position.world());
            return;
        }
        Location target = position.toLocation(world);
        target.setPitch(player.getPitch());
        target.setYaw(player.getYaw());
        player.teleportAsync(target);
    }

    private void confirmDelete(Player player, Page page) {
        DisplayObject object = service.store().get(page.object());
        if (object == null) {
            show(player, page);
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(preview(object)).showDecorations(false).build());
        body.addAll(body("delete", "name", page.object()));
        send(player, page, iconed("button.delete", messages.get().text("dialog.delete-title", "name", page.object())),
                body, List.of(), List.of(button(player, label("delete"),
                        view -> service.delete(player, page.object(), result -> {
                            if (result != ObjectStore.Result.OK) {
                                render(player, page.parent());
                                return;
                            }
                            Page rest = page.without(page.object());
                            render(player, rest != null && rest.form().equals(Page.LIST)
                                    ? rest : Page.push(rest, Page.list(0)));
                        }))));
    }

    private ActionButton save(Player player, Page page, Component label, List<Field> fields, Runnable then) {
        return button(player, label, view -> edit(player, page, fields, view, null, then));
    }

    private void edit(Player player, Page page, List<Field> fields, DialogResponseView view,
                      Consumer<YamlConfiguration> extra, Runnable then) {
        List<Consumer<YamlConfiguration>> changes = new ArrayList<>();
        for (int i = 0; i < fields.size(); i++) {
            Consumer<YamlConfiguration> change = change(player, fields.get(i), view, "f" + i);
            if (change != null) changes.add(change);
        }
        if (extra != null) changes.add(extra);
        if (changes.isEmpty()) {
            then.run();
            return;
        }
        service.edit(player, page.object(), config -> changes.forEach(change -> change.accept(config)),
                result -> {
                    if (result == ObjectStore.Result.OK) then.run();
                    else show(player, page);
                });
    }

    private Consumer<YamlConfiguration> change(Player player, Field field, DialogResponseView view, String id) {
        if (field.type().equals("bool")) {
            Boolean value = view.getBoolean(id);
            if (value == null || value.equals(field.initial())) return null;
            return config -> YamlPaths.set(config, field.path(), value);
        }
        String raw = view.getText(id);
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

    private ActionButton button(Player player, Component label, Consumer<DialogResponseView> action) {
        ClickCallback.Options options = ClickCallback.Options.builder()
                .uses(1)
                .lifetime(Duration.ofMinutes(settings.get().dialogMinutes()))
                .build();
        return ActionButton.builder(label)
                .width(settings.get().dialogButtonWidth())
                .action(DialogAction.customClick((view, audience) -> player.getScheduler().run(plugin, task -> {
                    if (player.hasPermission(ObjectService.PERMISSION)) action.accept(view);
                }, null), options))
                .build();
    }

    private Component label(String key) {
        return iconed("button." + key, messages.get().text("dialog.button." + key));
    }

    private Component iconed(String id, Component text) {
        String icon = forms.get().yaml().getString("icons." + id, "");
        if (icon.isEmpty()) return text;
        return Component.empty().append(TextFormat.parse(icon)).append(Component.space()).append(text);
    }

    private static String text(DialogResponseView view, String key) {
        String value = view.getText(key);
        return value == null ? "" : value;
    }

    private void send(Player player, Page page, Component title, List<DialogBody> body, List<DialogInput> inputs,
                      List<ActionButton> buttons) {
        ActionButton exit = page.parent() == null
                ? ActionButton.builder(label("close")).width(settings.get().dialogButtonWidth()).build()
                : button(player, label("back"), view -> render(player, page.parent()));
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title).canCloseWithEscape(true).body(body).inputs(inputs).build())
                .type(DialogType.multiAction(buttons, exit, settings.get().dialogColumns())));
        player.showDialog(dialog);
    }
}
