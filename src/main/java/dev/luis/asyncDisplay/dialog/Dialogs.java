package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.animation.SlidePreset;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.Wand;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.object.DisplayObject;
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
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class Dialogs {

    private record Page(String object, String form, String path, boolean item, Page parent) {
    }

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
        if (object == null) {
            list(player, 0);
            return;
        }
        DisplayObject found = service.store().get(object);
        String form = found == null ? "main" : switch (found.type()) {
            case HOLOGRAM -> "main";
            case MODEL -> "model";
            case NPC -> "npc";
        };
        show(player, new Page(object, form, "", false, null));
    }

    public void list(Player player, int page) {
        List<String> names = service.store().all().stream().map(DisplayObject::name).sorted().toList();
        int size = settings.get().dialogPageSize();
        int pages = Math.max(1, (names.size() + size - 1) / size);
        int current = Math.max(0, Math.min(pages - 1, page));

        List<ActionButton> buttons = new ArrayList<>();
        for (String name : names.subList(Math.min(names.size(), current * size),
                Math.min(names.size(), (current + 1) * size))) {
            buttons.add(button(player, Component.text(name), view -> open(player, name)));
        }
        buttons.add(button(player, label("create"), view -> create(player)));
        buttons.add(button(player, label("wand"), view -> wand.give(player)));
        if (current > 0) buttons.add(button(player, label("previous"), view -> list(player, current - 1)));
        if (current < pages - 1) buttons.add(button(player, label("next"), view -> list(player, current + 1)));

        Component title = messages.get().text("dialog.list-title",
                "count", String.valueOf(names.size()), "page", String.valueOf(current + 1),
                "pages", String.valueOf(pages));
        send(player, title, List.of(), buttons);
    }

    public void create(Player player) {
        List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
        for (String content : List.of("TEXT", "ITEM", "BLOCK", NPC)) {
            options.add(SingleOptionDialogInput.OptionEntry.create(content,
                    messages.get().text("dialog.content." + content.toLowerCase(Locale.ROOT)), options.isEmpty()));
        }
        List<DialogInput> inputs = List.of(
                DialogInput.text("name", label("name")).width(settings.get().dialogWidth()).build(),
                DialogInput.singleOption("content", label("type"), options)
                        .width(settings.get().dialogWidth()).build());

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(player, label("create"), view -> {
            String name = text(view, "name").trim().toLowerCase(Locale.ROOT);
            Consumer<ObjectStore.Result> then = result -> {
                if (result == ObjectStore.Result.OK) open(player, name);
            };
            String content = text(view, "content");
            if (content.equals(NPC)) service.createNpc(player, name, null, inFront(player), then);
            else service.create(player, name, content, inFront(player), then);
        }));
        buttons.add(button(player, label("back"), view -> list(player, 0)));
        send(player, messages.get().text("dialog.create-title"), inputs, buttons);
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
            return;
        }
        ConfigurationSection form = forms.get().yaml().getConfigurationSection("forms." + page.form());
        if (form == null) return;
        YamlConfiguration config = object.config();
        if (!page.path().isEmpty() && page.item() && YamlPaths.get(config, page.path()) == null) {
            show(player, page.parent());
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
        for (String action : form.getStringList("actions")) {
            buttons.add(action(player, page, action, fields));
        }
        if (page.item()) itemButtons(player, page, fields, buttons);

        if (buttons.isEmpty()) buttons.add(button(player, label("refresh"), view -> show(player, page)));
        buttons.add(page.parent() == null
                ? button(player, label("objects"), view -> list(player, 0))
                : button(player, label("back"), view -> show(player, page.parent())));

        send(player, TextFormat.parse(Messages.fill(form.getString("title", page.form()), "name", object.name())),
                inputs, buttons);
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
            Page next = new Page(page.object(), String.valueOf(link.get("form")), path, false, page);
            buttons.add(save(player, page, TextFormat.parse(String.valueOf(link.get("label"))), fields,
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
            Component text = messages.get().text("dialog.entry",
                    "key", map ? item.getKey() : String.valueOf(Integer.parseInt(item.getKey()) + 1),
                    "text", TextFormat.plain(String.valueOf(item.getValue())));
            Page next = new Page(page.object(), itemForm, YamlPaths.join(path, item.getKey()), true, page);
            buttons.add(save(player, page, text, fields, () -> show(player, next)));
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
                config -> YamlPaths.set(config, page.path(), null), result -> show(player, page.parent()))));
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
        }, () -> show(player, page.parent())));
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
                service.duplicate(player, name, copy, inFront(player), result -> open(player, copy));
            });
            case "delete" -> button(player, label, view -> confirmDelete(player, page));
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
        send(player, messages.get().text("dialog.delete-title", "name", page.object()), List.of(), List.of(
                button(player, label("delete"), view -> service.delete(player, page.object(),
                        result -> list(player, 0))),
                button(player, label("back"), view -> show(player, page))));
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
                    if (result == dev.luis.asyncDisplay.store.ObjectStore.Result.OK) then.run();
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
        return messages.get().text("dialog.button." + key);
    }

    private static String text(DialogResponseView view, String key) {
        String value = view.getText(key);
        return value == null ? "" : value;
    }

    private void send(Player player, Component title, List<DialogInput> inputs, List<ActionButton> buttons) {
        ActionButton close = ActionButton.builder(label("close")).width(settings.get().dialogButtonWidth()).build();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title).canCloseWithEscape(true).inputs(inputs).build())
                .type(DialogType.multiAction(buttons, close, settings.get().dialogColumns())));
        player.showDialog(dialog);
    }
}
