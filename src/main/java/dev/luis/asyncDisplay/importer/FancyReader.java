package dev.luis.asyncDisplay.importer;

import dev.luis.asyncDisplay.life.Trigger;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.model.Snbt;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.store.OldKeys;
import org.bukkit.configuration.InvalidConfigurationException;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.YamlPaths;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

public final class FancyReader {

    public record Options(Path npcs, Path holograms, Path animations, String suffix, double lookRadius,
                          double linkedOffsetY, String backgroundAlpha, boolean urlSkins, String skinUrl) {
    }

    public record Note(String source, String reason, String value) {
    }

    public record Planned(String name, ObjectType type, YamlConfiguration config) {
    }

    public record Skin(String source, Texture texture) {
    }

    public record Plan(List<Planned> objects, int animations, List<Note> notes, Map<String, Skin> skins,
                       int files) {

        public long count(ObjectType type) {
            return objects.stream().filter(object -> object.type() == type).count();
        }
    }

    private record Npc(String name, Position position, double scale) {
    }

    private static final Map<String, String> SLOTS = Map.of("MAINHAND", "main-hand", "OFFHAND", "off-hand",
            "HEAD", "helmet", "CHEST", "chestplate", "LEGS", "leggings", "FEET", "boots");
    private static final Map<String, String> POSES = Map.of("standing", "STANDING", "crouching", "SNEAKING",
            "sneaking", "SNEAKING", "sleeping", "SLEEPING", "swimming", "SWIMMING", "sitting", "SITTING");
    private static final Set<String> ESSENTIAL = Set.of("entity", "content");
    private static final int NAME_LENGTH = 48;
    private static final int MAX_VIEW_DISTANCE = 512;
    private static final double LINKED_DRIFT = 1.0D;

    private final Options options;
    private final ValueCheck check;
    private final Predicate<String> taken;
    private final Set<String> planned = new HashSet<>();
    private final List<Planned> objects = new ArrayList<>();
    private final List<Note> notes = new ArrayList<>();
    private final Map<String, Skin> skins = new LinkedHashMap<>();
    private final Map<String, Texture> cached = new HashMap<>();
    private final Map<String, Npc> npcs = new HashMap<>();
    private final Map<String, Map<?, ?>> animations = new LinkedHashMap<>();
    private final Map<String, String> links = new HashMap<>();
    private int animated;
    private int files;

    private FancyReader(Options options, ValueCheck check, Predicate<String> taken) {
        this.options = options;
        this.check = check;
        this.taken = taken;
    }

    public static Plan read(Options options, ValueCheck check, Predicate<String> taken) {
        FancyReader reader = new FancyReader(options, check, taken);
        reader.run();
        return new Plan(reader.objects, reader.animated, reader.notes, reader.skins, reader.files);
    }

    private void run() {
        readAnimations();
        readSkinCache();
        readNpcs();
        readHolograms();
        for (String name : animations.keySet()) note("animation " + name, "no-hologram", name);
    }

    private Map<?, ?> load(Path file) {
        if (!Files.isRegularFile(file)) return Map.of();
        try {
            Object root = new Yaml(new SafeConstructor(new LoaderOptions()))
                    .load(Files.readString(file, StandardCharsets.UTF_8));
            files++;
            return map(root);
        } catch (IOException | RuntimeException exception) {
            note(file.getFileName().toString(), "unreadable", "");
            return Map.of();
        }
    }

    private void readAnimations() {
        map(load(options.animations().resolve("animations.yml")).get("holograms"))
                .forEach((name, section) -> animations.put(lower(name), map(section)));
        map(load(options.animations().resolve("npc-links.yml")).get("links"))
                .forEach((npc, hologram) -> links.put(lower(npc), lower(hologram)));
    }

    private void readSkinCache() {
        Path folder = options.npcs().resolve(".data").resolve("skins");
        if (!Files.isDirectory(folder)) return;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder, "*.json")) {
            for (Path file : entries) {
                try {
                    JsonObject data = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                            .getAsJsonObject().getAsJsonObject("skinData");
                    String identifier = data.get("identifier").getAsString();
                    Texture texture = new Texture(data.get("textureValue").getAsString(),
                            data.get("textureSignature").getAsString());
                    cached.put(identifier + '|' + data.get("variant").getAsString(), texture);
                    cached.putIfAbsent(identifier, texture);
                } catch (IOException | RuntimeException exception) {
                    note(file.getFileName().toString(), "unreadable", "");
                }
            }
        } catch (IOException exception) {
            note(folder.toString(), "unreadable", "");
        }
    }

    private void readNpcs() {
        map(load(options.npcs().resolve("npcs.yml")).get("npcs")).forEach((key, value) -> {
            Map<?, ?> data = map(value);
            String original = string(data.get("name"), String.valueOf(key));
            try {
                npc(original, data);
            } catch (RuntimeException exception) {
                note("npc " + original, "unreadable", "");
            }
        });
    }

    private void npc(String original, Map<?, ?> data) {
        String source = "npc " + original;
        if (Boolean.FALSE.equals(data.get("spawnEntity"))) {
            note(source, "not-spawned", "");
            return;
        }
        String name = free(original);
        YamlConfiguration config = base(ObjectType.NPC);
        config.set("entity", "minecraft:" + lower(string(data.get("type"), "player")));
        Position position = position(map(data.get("location")), 0.0D, 0.0D, 0.0D);
        position.write(config);

        String display = string(data.get("displayName"), original);
        config.set("name", display.isBlank() || display.equalsIgnoreCase("<empty>")
                ? List.of() : List.of(LegacyText.convert(display)));

        double scale = number(data.get("scale"), 1.0D);
        config.set("style.scale", scale);
        viewDistance(config, data.get("visibility_distance"));
        config.set("skin", skin(source, map(data.get("skin"))));

        if (truthy(data.get("glowing"))) {
            config.set("glow.enabled", true);
            config.set("glow.color", lower(string(data.get("glowingColor"), "white")));
        }
        if (truthy(data.get("turnToPlayer"))) {
            double radius = number(data.get("turnToPlayerDistance"), -1.0D);
            config.set("look.enabled", true);
            config.set("look.radius", radius > 0.0D ? radius : options.lookRadius());
            config.set("look.mode", "BODY");
        }

        map(data.get("equipment")).forEach((slot, item) -> {
            String target = SLOTS.get(String.valueOf(slot).toUpperCase(Locale.ROOT));
            String id = item(source, item);
            if (target != null && id != null) config.set("equipment." + target, id);
        });
        attributes(source, config, map(data.get("attributes")));

        double cooldown = number(data.get("interactionCooldown"), 0.0D);
        actions(source, original, config, map(data.get("actions")), Math.round(Math.max(0.0D, cooldown) * 1000.0D));
        visibility(source, data.get("visibility"));

        if (accept(source, name, ObjectType.NPC, config)) {
            npcs.put(lower(original), new Npc(name, position, scale));
        }
    }

    private String skin(String source, Map<?, ?> skin) {
        if (truthy(skin.get("mirrorSkin"))) return "viewer";
        String identifier = string(skin.get("identifier"), "");
        String value = string(skin.get("value"), "");
        Texture texture = value.isEmpty()
                ? cached.getOrDefault(identifier + '|' + string(skin.get("variant"), "AUTO"), cached.get(identifier))
                : new Texture(value, string(skin.get("signature"), null));
        if (identifier.isEmpty() && texture == null) return "none";

        SkinSource parsed = identifier.isEmpty() ? null : SkinSource.parse(identifier);
        boolean usable = parsed != null
                && (parsed.type() == SkinSource.Type.NAME || parsed.type() == SkinSource.Type.URL);
        if (texture != null) {
            String raw = usable ? identifier : options.skinUrl()
                    + UUID.nameUUIDFromBytes(texture.value().getBytes(StandardCharsets.UTF_8));
            skins.put(SkinSource.parse(raw).key(), new Skin(raw, texture));
            return raw;
        }
        if (usable && (parsed.type() == SkinSource.Type.NAME || options.urlSkins())) return identifier;
        note(source, usable ? "skin-key" : "skin", identifier);
        return "none";
    }

    private void attributes(String source, YamlConfiguration config, Map<?, ?> attributes) {
        attributes.forEach((rawKey, rawValue) -> {
            String key = lower(rawKey);
            String value = String.valueOf(rawValue);
            if (key.equals("pose") && POSES.containsKey(lower(value))) {
                config.set("pose", POSES.get(lower(value)));
            } else if ((key.equals("width") || key.equals("height"))
                    && "minecraft:interaction".equals(config.getString("entity"))) {
                double size = number(rawValue, 0.0D);
                if (size > 0.0D) config.set("hitbox." + key, size);
            } else {
                note(source, "attribute", key + "=" + value);
            }
        });
    }

    private void actions(String source, String original, YamlConfiguration config, Map<?, ?> triggers,
                         long cooldown) {
        List<String> left = new ArrayList<>();
        List<String> right = new ArrayList<>();
        List<String> any = new ArrayList<>();
        triggers.forEach((rawTrigger, entries) -> {
            String trigger = String.valueOf(rawTrigger).toUpperCase(Locale.ROOT);
            List<String> converted = commands(source, map(entries));
            switch (trigger) {
                case "ANY_CLICK" -> any.addAll(converted);
                case "LEFT_CLICK" -> left.addAll(converted);
                case "RIGHT_CLICK" -> right.addAll(converted);
                default -> note(source, "trigger", trigger);
            }
        });
        link(source, original, right, any);
        List<Map<String, Object>> reactions = new ArrayList<>();
        clickReactions(reactions, Trigger.CLICK, any, cooldown);
        clickReactions(reactions, Trigger.RIGHT_CLICK, right, cooldown);
        clickReactions(reactions, Trigger.LEFT_CLICK, left, cooldown);
        if (!reactions.isEmpty()) config.set(Reaction.KEY, reactions);
    }

    private static void clickReactions(List<Map<String, Object>> reactions, Trigger trigger, List<String> commands,
                                       long cooldown) {
        for (String command : commands) {
            int split = command.indexOf(':');
            Map<String, Object> reaction = new LinkedHashMap<>();
            reaction.put("trigger", trigger.name());
            reaction.put("effect", command.substring(0, split).trim().toUpperCase(Locale.ROOT));
            reaction.put("value", command.substring(split + 1).trim());
            if (cooldown > 0L) reaction.put("cooldown-millis", cooldown);
            reactions.add(reaction);
        }
    }

    private List<String> commands(String source, Map<?, ?> entries) {
        Map<Integer, Map<?, ?>> ordered = new TreeMap<>();
        entries.forEach((order, entry) -> ordered.put((int) number(order, ordered.size()), map(entry)));
        List<String> result = new ArrayList<>();
        for (Map<?, ?> entry : ordered.values()) {
            String action = lower(string(entry.get("action"), ""));
            String value = string(entry.get("value"), "").replace("{player}", "%player%");
            switch (action) {
                case "message" -> result.add("message: " + LegacyText.convert(value));
                case "player_command" -> result.add("command: " + unslashed(value));
                case "console_command" -> result.add("console: " + unslashed(value));
                case "play_sound" -> result.add("sound: " + value);
                case "wait", "send_to_server", "player_command_as_op" -> note(source, "action", action + " " + value);
                default -> {
                    note(source, "guard", action);
                    return List.of();
                }
            }
        }
        return result;
    }

    private void link(String source, String original, List<String> right, List<String> any) {
        String hologram = links.get(lower(original));
        if (hologram == null) return;
        Set<String> commands = new LinkedHashSet<>();
        Object frames = map(animations.get(hologram)).get("frames");
        boolean every = true;
        if (frames instanceof List<?> list) {
            for (Object frame : list) {
                String command = string(map(frame).get("click-command"), "");
                if (command.isBlank()) every = false;
                else commands.add(command);
            }
        }
        if (every && commands.size() == 1) {
            String command = "command: " + unslashed(commands.iterator().next());
            if (!right.contains(command) && !any.contains(command)) right.add(command);
        } else {
            note(source, commands.isEmpty() ? "link-empty" : "link-frames",
                    commands.isEmpty() ? hologram : hologram + ": " + String.join(", ", commands));
        }
    }

    private void readHolograms() {
        Path file = options.holograms().resolve("holograms.yml");
        Map<?, ?> root = load(file);
        if (root.isEmpty()) return;
        if (number(root.get("version"), 0.0D) != 2.0D) {
            note("holograms.yml", "version", String.valueOf(root.get("version")));
            return;
        }
        map(root.get("holograms")).forEach((key, value) -> {
            String original = String.valueOf(key);
            try {
                hologram(original, map(value));
            } catch (RuntimeException exception) {
                note("hologram " + original, "unreadable", "");
            }
        });
    }

    private void hologram(String original, Map<?, ?> data) {
        String source = "hologram " + original;
        Map<?, ?> animation = animations.remove(lower(original));
        String content = string(data.get("type"), "TEXT").toUpperCase(Locale.ROOT);
        YamlConfiguration config = base(ObjectType.HOLOGRAM);
        config.set("content", content);

        double scale = number(data.get("scale_y"), 1.0D);
        if (number(data.get("scale_x"), scale) != scale || number(data.get("scale_z"), scale) != scale) {
            note(source, "scale", data.get("scale_x") + " " + scale + " " + data.get("scale_z"));
        }
        config.set("style.scale", scale);
        config.set("style.billboard", string(data.get("billboard"), "CENTER").toUpperCase(Locale.ROOT));
        config.set("style.shadow-radius", number(data.get("shadow_radius"), 0.0D));
        config.set("style.shadow-strength", number(data.get("shadow_strength"), 1.0D));
        viewDistance(config, data.get("visibility_distance"));
        place(source, config, data, content, scale);
        if (!body(source, config, data, content, animation)) return;
        if (data.get("block_brightness") != null || data.get("sky_brightness") != null) {
            note(source, "brightness", "");
        }
        visibility(source, data.get("visibility"));

        boolean moving = animation != null && content.equals("TEXT");
        if (animation != null && !moving) note(source, "animation-content", content);
        if (moving) config.createSection("animation", animation);
        if (accept(source, free(original), ObjectType.HOLOGRAM, config) && moving) animated++;
    }

    private void place(String source, YamlConfiguration config, Map<?, ?> data, String content, double scale) {
        Map<?, ?> location = map(data.get("location"));
        double x = number(data.get("translation_x"), 0.0D);
        double y = number(data.get("translation_y"), 0.0D);
        double z = number(data.get("translation_z"), 0.0D);
        if (content.equals("BLOCK")) {
            double yaw = Math.toRadians(number(location.get("yaw"), 0.0D));
            double half = scale / 2.0D;
            x += half * Math.cos(yaw) - half * Math.sin(yaw);
            z += half * Math.sin(yaw) + half * Math.cos(yaw);
        }
        Position position = position(location, x, y, z);

        String linked = string(data.get("linkedNpc"), "");
        if (!linked.isEmpty()) {
            Npc npc = npcs.get(lower(linked));
            if (npc == null) {
                note(source, "linked-npc", linked);
            } else {
                Position at = npc.position();
                Position synced = position(location, 0.0D, 0.0D, 0.0D);
                boolean current = synced.world().equals(at.world())
                        && Math.hypot(synced.x() - at.x(), synced.z() - at.z()) <= LINKED_DRIFT
                        && !Double.isNaN(synced.y());
                double lift = (current ? synced.y() - at.y() : options.linkedOffsetY() * npc.scale()) + y;
                position = new Position(at.world(), at.x() + x, at.y() + lift, at.z() + z,
                        position.yaw(), position.pitch());
                config.set("attach.to", npc.name());
                config.set("attach.offset.x", x);
                config.set("attach.offset.y", lift);
                config.set("attach.offset.z", z);
            }
        }
        position.write(config);
    }

    private boolean body(String source, YamlConfiguration config, Map<?, ?> data, String content,
                         Map<?, ?> animation) {
        if (content.equals("TEXT")) return text(source, config, data, animation);
        if (content.equals("ITEM")) {
            String item = item(source, data.get("item"));
            if (item == null) {
                note(source, "empty", "item");
                return false;
            }
            config.set("item", item);
            config.set("item-transform", "NONE");
        }
        if (content.equals("BLOCK")) {
            String block = qualified(string(data.get("block"), ""));
            if (block == null) {
                note(source, "empty", "block");
                return false;
            }
            config.set("block", block);
        }
        return true;
    }

    private boolean text(String source, YamlConfiguration config, Map<?, ?> data, Map<?, ?> animation) {
        List<String> lines = new ArrayList<>();
        if (data.get("text") instanceof List<?> list) {
            for (Object line : list) lines.add(LegacyText.convert(String.valueOf(line)));
        }
        if (lines.isEmpty() && animation != null) {
            if (animation.get("frames") instanceof List<?> frames && !frames.isEmpty()) {
                Object first = frames.getFirst();
                Object text = first instanceof Map<?, ?> frame ? frame.get("text") : first;
                if (text instanceof List<?> list) list.forEach(line -> lines.add(String.valueOf(line)));
                else if (text != null) lines.add(String.valueOf(text));
            }
        }
        if (lines.isEmpty() && animation == null) {
            note(source, "empty", "text");
            return false;
        }
        config.set("text", lines);
        config.set("style.shadow", truthy(data.get("text_shadow")));
        config.set("style.see-through", truthy(data.get("see_through")));
        config.set("style.alignment", string(data.get("text_alignment"), "CENTER").toUpperCase(Locale.ROOT));
        config.set("style.background", background(string(data.get("background"), "default")));
        return true;
    }

    private String background(String raw) {
        String value = lower(raw);
        NamedTextColor named = NamedTextColor.NAMES.value(value);
        if (named == null) return value;
        return lower("#" + options.backgroundAlpha() + named.asHexString().substring(1));
    }

    private String item(String source, Object raw) {
        if (raw instanceof String id) return qualified(id);
        Map<?, ?> data = map(raw);
        String id = qualified(string(data.get("id"), string(data.get("type"), "")));
        if (id == null) return null;
        if (data.get("meta") != null) note(source, "item-data", id);
        List<String> kept = new ArrayList<>();
        map(data.get("components")).forEach((rawKey, value) -> {
            String key = String.valueOf(rawKey);
            String entry = key.startsWith("!") ? key : component(key, value);
            if (entry != null && check.item(id + "[" + entry + "]")) kept.add(entry);
            else note(source, "item-data", id + " " + key);
        });
        return kept.isEmpty() ? id : id + "[" + String.join(",", kept) + "]";
    }

    private static String component(String key, Object value) {
        if (!(value instanceof String snbt)) return writable(value) ? key + "=" + Snbt.write(value) : null;
        try {
            Snbt.parse(snbt);
        } catch (IllegalArgumentException exception) {
            return null;
        }
        return key + "=" + snbt;
    }

    private static boolean writable(Object value) {
        return switch (value) {
            case Boolean ignored -> true;
            case String ignored -> true;
            case Number number -> Double.isFinite(number.doubleValue());
            case Map<?, ?> map -> map.values().stream().allMatch(FancyReader::writable);
            case List<?> list -> list.stream().allMatch(FancyReader::writable);
            case null, default -> false;
        };
    }

    private static String qualified(String id) {
        String value = lower(id);
        if (value.isEmpty() || value.equals("air") || value.equals("minecraft:air")) return null;
        return value.contains(":") ? value : "minecraft:" + value;
    }

    private boolean accept(String source, String name, ObjectType original, YamlConfiguration given) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(OldKeys.migrate(given.saveToString()));
        } catch (InvalidConfigurationException exception) {
            config = given;
        }
        ObjectType type = ObjectType.MENU.name().equalsIgnoreCase(config.getString("type")) ? ObjectType.MENU : original;
        YamlConfiguration before = new YamlConfiguration();
        before.set("id", config.getString("id"));
        before.set("type", type.name());
        ValueCheck.Problem problem = check.check(before, config);
        while (problem != null) {
            String key = problem.key();
            String current = config.saveToString();
            boolean removable = !ESSENTIAL.contains(key) && !key.startsWith("position.")
                    && YamlPaths.set(config, key, null) && !config.saveToString().equals(current);
            note(source, removable ? "value" : "object", key + "=" + problem.value());
            if (!removable) return false;
            problem = check.check(before, config);
        }
        if (!source.substring(source.indexOf(' ') + 1).equalsIgnoreCase(name)) note(source, "renamed", name);
        planned.add(name);
        objects.add(new Planned(name, type, config));
        return true;
    }

    private String free(String original) {
        String stem = lower(original).replaceAll("[^a-z0-9_-]", "-");
        if (stem.isEmpty()) stem = "object";
        String name = cut(stem, "");
        for (int number = 1; planned.contains(name) || taken.test(name); number++) {
            name = cut(stem, number == 1 ? options.suffix() : options.suffix() + "-" + number);
        }
        if (!DisplayObject.validName(name)) throw new IllegalStateException(name);
        return name;
    }

    private static String cut(String stem, String tail) {
        return stem.substring(0, Math.min(stem.length(), NAME_LENGTH - tail.length())) + tail;
    }

    private static YamlConfiguration base(ObjectType type) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", UUID.randomUUID().toString());
        config.set("type", type.name());
        return config;
    }

    private static Position position(Map<?, ?> location, double x, double y, double z) {
        return new Position(string(location.get("world"), ""),
                number(location.get("x"), Double.NaN) + x,
                number(location.get("y"), Double.NaN) + y,
                number(location.get("z"), Double.NaN) + z,
                (float) number(location.get("yaw"), 0.0D),
                (float) number(location.get("pitch"), 0.0D));
    }

    private static void viewDistance(ConfigurationSection config, Object raw) {
        double distance = number(raw, -1.0D);
        if (distance > 0.0D) config.set("style.view-distance", (int) Math.min(MAX_VIEW_DISTANCE, Math.max(1.0D, distance)));
    }

    private void visibility(String source, Object raw) {
        String value = string(raw, "ALL");
        if (!value.equalsIgnoreCase("ALL")) note(source, "visibility", value);
    }

    private void note(String source, String reason, String value) {
        notes.add(new Note(source, reason, value));
    }

    private static Map<?, ?> map(Object raw) {
        return raw instanceof Map<?, ?> map ? map : Map.of();
    }

    private static String string(Object raw, String fallback) {
        return raw == null ? fallback : String.valueOf(raw);
    }

    private static double number(Object raw, double fallback) {
        if (raw instanceof Number number) return number.doubleValue();
        if (raw == null) return fallback;
        try {
            return Double.parseDouble(String.valueOf(raw));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static boolean truthy(Object raw) {
        return Boolean.parseBoolean(String.valueOf(raw));
    }

    private static String lower(Object raw) {
        return String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
    }

    private static String unslashed(String command) {
        return command.startsWith("/") ? command.substring(1) : command;
    }
}
