package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.life.GlowColors;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.WalkPath;
import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public final class ValueCheck {

    public record Problem(String message, String key, String value, String allowed) {
    }

    private record Rule(String[] pattern, String type, List<String> options) {
    }

    private static final Pattern COLOR = Pattern.compile("transparent|default|#([0-9a-f]{6}|[0-9a-f]{8})");

    private final List<Rule> rules = new ArrayList<>();
    private final ConfigurationSection limits;
    private final Predicate<String> item;
    private final Predicate<String> block;
    private final Predicate<String> model;

    private final Predicate<String> entity;
    private final Predicate<String> target;
    private final boolean cachedSkins;
    private Function<String, List<String>> similarItems = raw -> List.of();

    public ValueCheck(ConfigurationSection schema, ConfigurationSection limits,
                      Predicate<String> item, Predicate<String> block, Predicate<String> model) {
        this(schema, limits, item, block, model, raw -> true, raw -> true, false);
    }

    public ValueCheck(ConfigurationSection schema, ConfigurationSection limits,
                      Predicate<String> item, Predicate<String> block, Predicate<String> model,
                      Predicate<String> entity, Predicate<String> target, boolean cachedSkins) {
        this.entity = entity;
        this.target = target;
        this.cachedSkins = cachedSkins;
        this.limits = limits;
        this.item = item;
        this.block = block;
        this.model = model;
        ConfigurationSection types = schema.getConfigurationSection("types");
        for (String type : types.getKeys(false)) {
            for (String key : types.getStringList(type)) rules.add(new Rule(key.split("\\."), type, List.of()));
        }
        for (Map<?, ?> group : schema.getMapList("options")) {
            List<String> values = ((List<?>) group.get("values")).stream().map(String::valueOf).toList();
            for (Object key : (List<?>) group.get("keys")) {
                rules.add(new Rule(String.valueOf(key).split("\\."), "option", values));
            }
        }
    }

    public Problem check(ConfigurationSection before, ConfigurationSection after) {
        Map<String, Object> old = leaves(before);
        for (Map.Entry<String, Object> entry : leaves(after).entrySet()) {
            if (Objects.equals(old.get(entry.getKey()), entry.getValue())) continue;
            Problem problem = check(entry.getKey(), entry.getValue());
            if (problem != null) return problem;
        }
        return null;
    }

    private Problem check(String path, Object value) {
        String[] parts = path.split("\\.");
        Rule rule = null;
        for (Rule candidate : rules) {
            if (matches(candidate.pattern(), parts)) {
                rule = candidate;
                break;
            }
        }
        String text = String.valueOf(value);
        if (rule == null) return new Problem("invalid.key", path, text, "");
        return switch (rule.type()) {
            case "number", "int" -> number(rule, path, value);
            case "bool" -> value instanceof Boolean ? null : new Problem("invalid.bool", path, text, "true, false");
            case "item" -> item.test(text) ? null : itemProblem(path, text);
            case "block" -> block.test(text) ? null : new Problem("invalid.block", path, text, "");
            case "model" -> model.test(text) ? null : new Problem("invalid.model", path, text, "");
            case "color" -> COLOR.matcher(text.trim().toLowerCase(Locale.ROOT)).matches()
                    ? null : new Problem("invalid.color", path, text, "");
            case "tint" -> tint(path, text) ? null : new Problem("invalid.tint", path, text, "");
            case "option" -> option(rule, path, text);
            case "emote" -> emote(path, text);
            case "entity" -> entity.test(text) ? null : new Problem("invalid.entity", path, text, "");
            case "target" -> target.test(text.toLowerCase(Locale.ROOT))
                    ? null : new Problem("invalid.target", path, text, "");
            case "waypoint" -> WalkPath.parse(text) != null ? null : new Problem("invalid.waypoint", path, text, "");
            case "skin" -> skin(path, text);
            case "glow" -> GlowColors.valid(text) || GlowColors.bar(text) ? null : new Problem("invalid.glow", path, text, "");
            default -> null;
        };
    }

    public ValueCheck similarItems(Function<String, List<String>> similar) {
        similarItems = similar;
        return this;
    }

    public boolean item(String raw) {
        return item.test(raw);
    }

    private Problem itemProblem(String path, String text) {
        List<String> near = similarItems.apply(text);
        return near.isEmpty() ? new Problem("invalid.item", path, text, "")
                : new Problem("invalid.item-near", path, text, String.join(", ", near));
    }

    private static Problem emote(String path, String text) {
        List<String> allowed = Emote.choices("NONE", List.of(Emote.values()));
        return allowed.get(0).equalsIgnoreCase(text) || !Emote.chain(text).isEmpty()
                ? null : new Problem("invalid.option", path, text, String.join(", ", allowed));
    }

    private static boolean tint(String path, String text) {
        String word = text.trim().toLowerCase(Locale.ROOT);
        if (word.isEmpty() || GlowColors.valid(word)) return true;
        if (!path.startsWith("menu.")) return word.equals("default");
        return word.equals("none") || word.equals("off")
                || path.endsWith(".color") && word.startsWith("<") && word.endsWith(">");
    }

    private Problem skin(String path, String text) {
        SkinSource source = SkinSource.parse(text);
        return source == null || source.needsKey() && !cachedSkins
                ? new Problem("invalid.skin", path, text, "") : null;
    }

    private Problem number(Rule rule, String path, Object value) {
        String text = String.valueOf(value);
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())) {
            return new Problem("invalid.number", path, text, "");
        }
        double exact = number.doubleValue();
        if (rule.type().equals("int") && exact != Math.rint(exact)) return new Problem("invalid.int", path, text, "");
        List<Double> range = limits == null ? List.of() : limits.getDoubleList(String.join(".", rule.pattern()));
        if (range.size() == 2 && (exact < range.get(0) || exact > range.get(1))) {
            return new Problem("invalid.range", path, text, plain(range.get(0)) + " - " + plain(range.get(1)));
        }
        return null;
    }

    private static Problem option(Rule rule, String path, String text) {
        String wanted = path.endsWith("easing") ? text.trim().replace('-', '_').replace(' ', '_') : text;
        for (String option : rule.options()) {
            if (option.equalsIgnoreCase(wanted)) return null;
        }
        return new Problem("invalid.option", path, text, String.join(", ", rule.options()));
    }

    private static String plain(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static boolean matches(String[] pattern, String[] parts) {
        if (pattern.length != parts.length) return false;
        for (int i = 0; i < parts.length; i++) {
            if (!pattern[i].equals("*") && !pattern[i].equals(parts[i])) return false;
        }
        return true;
    }

    private static Map<String, Object> leaves(ConfigurationSection root) {
        Map<String, Object> result = new LinkedHashMap<>();
        collect("", root, result);
        return result;
    }

    private static void collect(String path, Object value, Map<String, Object> result) {
        if (value instanceof ConfigurationSection section) {
            section.getValues(false).forEach((key, child) -> collect(join(path, key), child, result));
        } else if (value instanceof Map<?, ?> map) {
            map.forEach((key, child) -> collect(join(path, String.valueOf(key)), child, result));
        } else if (value instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) collect(join(path, String.valueOf(i)), list.get(i), result);
        } else if (value != null) {
            result.put(path, value);
        }
    }

    private static String join(String path, String key) {
        return path.isEmpty() ? key : path + "." + key;
    }
}
