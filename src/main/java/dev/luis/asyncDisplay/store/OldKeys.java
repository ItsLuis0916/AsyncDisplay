package dev.luis.asyncDisplay.store;

import dev.luis.asyncDisplay.interact.ClickCommand;
import dev.luis.asyncDisplay.life.Effect;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Trigger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class OldKeys {

    private static final String ACTIONS = "actions";
    private static final String LEFT = "left";
    private static final String RIGHT = "right";
    private static final String COOLDOWN = "cooldown-millis";
    private static final String HINT = "hint";
    private static final Pattern OLD = Pattern.compile("(?m)^(" + ACTIONS + "|" + HINT + "):");
    private static final Pattern MODEL_TRIGGER = Pattern.compile("(?im)^\\s+trigger:\\s*['\"]?(click|near)\\b");
    private static final String ANIMATION = "animation.";
    private static final Pattern FRAMES = Pattern.compile("(?m)^\\s*\"?frames\"?\\s*:");
    private static final String FRAME_LIST = ANIMATION + "frames";
    private static final String FRAME_MILLIS = ANIMATION + "frame-duration-millis";
    private static final long FRAME_DEFAULT = 4000L;
    private static final double MILLIS = 1000.0D;

    private OldKeys() {
    }

    public static String migrate(String yaml) {
        if (yaml == null || !OLD.matcher(yaml).find() && !MODEL_TRIGGER.matcher(yaml).find()
                && !FRAMES.matcher(yaml).find() && !PagedMenu.FOUND.matcher(yaml).find()) return yaml;
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (InvalidConfigurationException exception) {
            return yaml;
        }
        if (config.contains(Reaction.KEY) && !config.isList(Reaction.KEY)) return yaml;
        List<Map<String, Object>> added = new ArrayList<>();
        boolean changed = actions(config, added) | hint(config, added) | model(config, added)
                | PagedMenu.convert(config) | frames(config);
        if (!changed) return yaml;
        List<Object> reactions = new ArrayList<>(config.getList(Reaction.KEY, List.of()));
        reactions.addAll(added);
        config.set(Reaction.KEY, reactions.isEmpty() ? null : reactions);
        return config.saveToString();
    }

    private static boolean actions(YamlConfiguration config, List<Map<String, Object>> added) {
        ConfigurationSection actions = config.getConfigurationSection(ACTIONS);
        if (actions == null || !actions.contains(LEFT) && !actions.contains(RIGHT) && !actions.contains(COOLDOWN)) {
            return false;
        }
        List<String> left = lines(actions, LEFT);
        List<String> right = lines(actions, RIGHT);
        Object cooldown = actions.get(COOLDOWN);
        if (left.equals(right)) {
            clicks(added, Trigger.CLICK, right, cooldown);
        } else {
            clicks(added, Trigger.RIGHT_CLICK, right, cooldown);
            clicks(added, Trigger.LEFT_CLICK, left, cooldown);
        }
        actions.set(LEFT, null);
        actions.set(RIGHT, null);
        actions.set(COOLDOWN, null);
        if (actions.getKeys(false).isEmpty()) config.set(ACTIONS, null);
        return true;
    }

    private static void clicks(List<Map<String, Object>> added, Trigger trigger, List<String> commands, Object cooldown) {
        for (String raw : commands) {
            ClickCommand command = ClickCommand.parse(raw);
            if (command == null) continue;
            String effect = switch (command.action()) {
                case PAGE, PAGE_NEXT, PAGE_PREV -> null;
                default -> command.action().name();
            };
            if (effect == null) continue;
            Map<String, Object> reaction = new LinkedHashMap<>();
            reaction.put("trigger", trigger.name());
            reaction.put("effect", effect);
            reaction.put("value", command.value());
            if (cooldown instanceof Number number) reaction.put(COOLDOWN, number.longValue());
            added.add(reaction);
        }
    }

    private static boolean model(YamlConfiguration config, List<Map<String, Object>> added) {
        if (!"MODEL".equalsIgnoreCase(config.getString("type", ""))) return false;
        String trigger = config.getString(ANIMATION + "trigger", "").trim().toUpperCase(Locale.ROOT);
        if (!trigger.equals(Trigger.CLICK.name()) && !trigger.equals(Trigger.NEAR.name())) return false;
        Map<String, Object> reaction = new LinkedHashMap<>();
        if (trigger.equals(Trigger.NEAR.name())) {
            reaction.put("trigger", Trigger.NEAR.name());
            if (config.isSet(ANIMATION + "near-radius")) reaction.put("range", config.getDouble(ANIMATION + "near-radius"));
        } else {
            String button = config.getString(ANIMATION + "click-button", "ANY").trim().toUpperCase(Locale.ROOT);
            reaction.put("trigger", switch (button) {
                case "LEFT" -> Trigger.LEFT_CLICK.name();
                case "RIGHT" -> Trigger.RIGHT_CLICK.name();
                default -> Trigger.CLICK.name();
            });
        }
        reaction.put("effect", Effect.ANIMATION.name());
        reaction.put("value", config.getString(ANIMATION + "clip", ""));
        added.add(reaction);
        config.set(ANIMATION + "trigger", "NONE");
        config.set(ANIMATION + "click-button", null);
        config.set(ANIMATION + "near-radius", null);
        config.set(ANIMATION + "repeat", null);
        return true;
    }

    private static boolean frames(YamlConfiguration config) {
        if (!config.contains(FRAME_LIST) && !config.contains(FRAME_MILLIS)) return false;
        if (!"HOLOGRAM".equalsIgnoreCase(config.getString("type", "HOLOGRAM"))
                || !"TEXT".equalsIgnoreCase(config.getString("content", "TEXT"))
                || !(config.getList(FRAME_LIST) instanceof List<?> raw) || raw.isEmpty()
                || config.contains(Pages.KEY)) {
            config.set(FRAME_LIST, null);
            config.set(FRAME_MILLIS, null);
            return true;
        }
        long fallback = config.getLong(FRAME_MILLIS, FRAME_DEFAULT);
        List<Object> pages = new ArrayList<>();
        for (Object frame : raw) {
            List<String> lines = new ArrayList<>();
            Object text = frame instanceof Map<?, ?> map ? map.get("text") : frame;
            if (text instanceof List<?> list) list.forEach(line -> lines.add(String.valueOf(line)));
            else if (text != null) lines.add(String.valueOf(text));
            if (!(frame instanceof Map<?, ?> map)) {
                pages.add(lines);
                continue;
            }
            Map<String, Object> page = new LinkedHashMap<>();
            page.put("text", lines);
            if (map.get("duration-millis") instanceof Number millis && millis.longValue() != fallback) {
                page.put(Pages.SECONDS, seconds(millis.longValue()));
            }
            if (map.get(Pages.CLICK_COMMAND) != null) page.put(Pages.CLICK_COMMAND, String.valueOf(map.get(Pages.CLICK_COMMAND)));
            pages.add(page.size() == 1 ? lines : page);
        }
        config.set(Pages.KEY, pages);
        config.set(Pages.EVERY, seconds(fallback));
        config.set(Pages.CLICK, false);
        config.set(FRAME_LIST, null);
        config.set(FRAME_MILLIS, null);
        return true;
    }

    private static Object seconds(long millis) {
        double seconds = millis / MILLIS;
        return seconds == Math.rint(seconds) ? (Object) (long) seconds : (Object) seconds;
    }

    private static boolean hint(YamlConfiguration config, List<Map<String, Object>> added) {
        Object raw = config.get(HINT);
        if (raw == null) return false;
        boolean on = true;
        String text;
        if (raw instanceof ConfigurationSection section) {
            on = section.getBoolean("enabled", true);
            text = section.getString("text", "").trim();
        } else {
            text = String.valueOf(raw).trim();
        }
        config.set(HINT, null);
        if (on && text.isEmpty()) return true;
        Map<String, Object> reaction = new LinkedHashMap<>();
        reaction.put("trigger", Trigger.LOOK.name());
        reaction.put("effect", Effect.ACTIONBAR.name());
        reaction.put("value", on ? text : "");
        added.add(reaction);
        return true;
    }

    private static List<String> lines(ConfigurationSection section, String key) {
        Object value = section.get(key);
        if (value instanceof List<?> list) return list.stream().map(String::valueOf).toList();
        return value == null || String.valueOf(value).isBlank() ? List.of() : List.of(String.valueOf(value));
    }
}
