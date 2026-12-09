package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record StateLine(String on, String off, String none, int length) {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9._-]+)([#*^~]?)(?:\\|([^}]*))?}");
    private static final String NAMESPACE = "minecraft:";
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_./-]*[./][a-z0-9_./-]*");
    private static final String RENDERED = "*";
    private static final String COUNTED = "#";
    private static final String NAMED = "^";
    private static final String PLURAL = "~";

    public String fill(String raw, Function<String, Object> lookup) {
        return fill(raw, lookup, (key, value) -> value);
    }

    public String fill(String raw, Function<String, Object> lookup, BiFunction<String, String, String> namer) {
        Matcher matcher = PLACEHOLDER.matcher(raw);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            Object value = lookup.apply(matcher.group(1));
            String shown = switch (matcher.group(2)) {
                case COUNTED -> String.valueOf(count(value));
                case RENDERED -> rendered(value, matcher.group(3));
                case NAMED -> named(matcher.group(1), value, matcher.group(3), namer);
                case PLURAL -> plural(value, matcher.group(3));
                default -> show(value, matcher.group(3));
            };
            matcher.appendReplacement(result, Matcher.quoteReplacement(shown));
        }
        return matcher.appendTail(result).toString();
    }

    private String rendered(Object value, String fallback) {
        Object picked = value == null || value.toString().isEmpty() ? fallback : value;
        return picked == null || picked.toString().isEmpty() ? none : picked + "<reset>";
    }

    private String named(String key, Object value, String fallback, BiFunction<String, String, String> namer) {
        Object picked = value == null || value.toString().isEmpty() ? fallback : value;
        if (picked == null || picked.toString().isEmpty()) return none;
        String text = namer.apply(key, Dialogs.option(picked));
        return escape(text.length() > length ? text.substring(0, length) + "\u2026" : text);
    }

    private static String plural(Object value, String words) {
        String[] forms = words == null ? new String[0] : words.split("\\|", 2);
        if (forms.length < 2) return "";
        String text = value == null ? "1" : value.toString();
        boolean one = text.isEmpty() || value instanceof Number number && number.doubleValue() == 1.0D || text.equals("1");
        return one ? forms[0] : forms[1];
    }

    private static int count(Object value) {
        if (value instanceof List<?> list) return list.size();
        if (value instanceof ConfigurationSection section) return section.getKeys(false).size();
        if (value instanceof Map<?, ?> map) return map.size();
        return value == null || value.toString().isEmpty() ? 0 : 1;
    }

    private String show(Object value, String fallback) {
        Object picked = value == null || value.toString().isEmpty() ? fallback : value;
        if (picked == null || picked.toString().isEmpty()) return none;
        String text = picked instanceof List<?> list
                ? String.join(" ", list.stream().map(String::valueOf).toList()) : picked.toString();
        if (text.equals("true")) return on;
        if (text.equals("false")) return off;
        if (picked instanceof Double || picked instanceof Float) {
            text = BigDecimal.valueOf(((Number) picked).doubleValue()).setScale(2, RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
        }
        if (text.startsWith(NAMESPACE)) text = text.substring(NAMESPACE.length());
        if (text.isEmpty()) return none;
        if (text.length() > length) {
            text = IDENTIFIER.matcher(text).matches()
                    ? "…" + text.substring(text.length() - length) : text.substring(0, length) + "…";
        }
        return escape(text);
    }

    public static String escape(String text) {
        return text.replace("<", "\\<");
    }
}
