package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record StateLine(String on, String off, String none, int length) {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9._-]+)(#?)(?:\\|([^}]*))?}");
    private static final String NAMESPACE = "minecraft:";

    public String fill(String raw, Function<String, Object> lookup) {
        Matcher matcher = PLACEHOLDER.matcher(raw);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            Object value = lookup.apply(matcher.group(1));
            String shown = matcher.group(2).isEmpty() ? show(value, matcher.group(3)) : String.valueOf(count(value));
            matcher.appendReplacement(result, Matcher.quoteReplacement(shown));
        }
        return matcher.appendTail(result).toString();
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
        if (text.length() > length) text = text.substring(0, length) + "…";
        return escape(text);
    }

    public static String escape(String text) {
        return text.replace("<", "\\<");
    }
}
