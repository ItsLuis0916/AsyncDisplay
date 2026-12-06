package dev.luis.asyncDisplay.util;

import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Conditions {

    private record Cached(boolean value, long at) {
    }

    private static final String MARKER = "[if:";
    private static final Pattern MARK = Pattern.compile("^\\[if:\\s*([^\\]]+)]\\s?");
    private static final Pattern COMPARE = Pattern.compile("^(.*?)\\s*(>=|<=|==|!=|>|<|\\scontains\\s)\\s*(.*)$");
    private static final String PERMISSION = "perm:";
    private static final String NOT = "!";
    private static final String CONTAINS = "contains";
    private static final String NEWLINE = "\n";

    private static final Set<String> KNOWN = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Map<String, Cached>> CACHE = new ConcurrentHashMap<>();
    private static volatile long ttlMillis = 1000L;

    private Conditions() {
    }

    public static void configure(long ttl) {
        ttlMillis = Math.max(0L, ttl);
    }

    public static void register(String condition) {
        if (condition != null && !condition.isBlank()) KNOWN.add(condition.trim());
    }

    public static boolean marked(String raw) {
        return raw != null && raw.contains(MARKER);
    }

    public static String filter(Player viewer, String raw) {
        return filter(raw, condition -> test(viewer, condition));
    }

    public static String filter(String raw, Predicate<String> passes) {
        if (!marked(raw)) return raw;
        List<String> kept = new ArrayList<>();
        for (String line : raw.split(NEWLINE, -1)) {
            Matcher mark = MARK.matcher(line);
            if (!mark.find()) {
                kept.add(line);
            } else if (passes.test(mark.group(1))) {
                kept.add(line.substring(mark.end()));
            }
        }
        return String.join(NEWLINE, kept);
    }

    public static boolean test(Player viewer, String condition) {
        String key = condition.trim();
        Map<String, Cached> known = CACHE.computeIfAbsent(viewer.getUniqueId(), id -> new ConcurrentHashMap<>());
        Cached cached = known.get(key);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.at() < ttlMillis) return cached.value();
        boolean value = evaluate(key, raw -> Placeholders.apply(viewer, raw), viewer::hasPermission);
        known.put(key, new Cached(value, now));
        return value;
    }

    public static boolean cached(Player viewer, String condition) {
        String key = condition.trim();
        String plain = key.startsWith(NOT) ? key.substring(NOT.length()).trim() : key;
        if (plain.startsWith(PERMISSION)) return evaluate(key, raw -> raw, viewer::hasPermission);
        Map<String, Cached> known = CACHE.get(viewer.getUniqueId());
        Cached cached = known == null ? null : known.get(key);
        return cached != null && cached.value();
    }

    public static void refresh(Player viewer) {
        for (String condition : KNOWN) test(viewer, condition);
    }

    public static void forget(UUID viewer) {
        CACHE.remove(viewer);
    }

    public static boolean evaluate(String condition, UnaryOperator<String> resolve, Predicate<String> permission) {
        String text = condition.trim();
        if (text.startsWith(NOT)) return !evaluate(text.substring(NOT.length()), resolve, permission);
        if (text.startsWith(PERMISSION)) return permission.test(text.substring(PERMISSION.length()).trim());
        Matcher compare = COMPARE.matcher(text);
        if (!compare.matches()) return !resolve.apply(text).isBlank();
        String left = resolve.apply(compare.group(1).trim()).trim();
        String right = resolve.apply(compare.group(3).trim()).trim();
        String operator = compare.group(2).trim().toLowerCase(Locale.ROOT);
        if (operator.equals(CONTAINS)) return left.toLowerCase(Locale.ROOT).contains(right.toLowerCase(Locale.ROOT));
        Double a = number(left);
        Double b = number(right);
        if (a != null && b != null) {
            return switch (operator) {
                case ">=" -> a >= b;
                case "<=" -> a <= b;
                case ">" -> a > b;
                case "<" -> a < b;
                case "==" -> a.doubleValue() == b.doubleValue();
                default -> a.doubleValue() != b.doubleValue();
            };
        }
        return switch (operator) {
            case "==" -> left.equalsIgnoreCase(right);
            case "!=" -> !left.equalsIgnoreCase(right);
            default -> false;
        };
    }

    private static Double number(String raw) {
        try {
            double value = Double.parseDouble(raw.replace(",", "").replace("_", ""));
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
