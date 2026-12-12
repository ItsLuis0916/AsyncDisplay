package dev.luis.asyncDisplay.profile;

import java.util.Map;
import java.util.TreeMap;

public record RowTargets(Map<Integer, String> rows) {

    public static final String KEY = "profile";
    public static final RowTargets NONE = new RowTargets(Map.of());

    public static RowTargets read(Object raw) {
        if (raw instanceof org.bukkit.configuration.ConfigurationSection section) raw = section.getValues(false);
        if (!(raw instanceof Map<?, ?> map)) return NONE;
        Map<Integer, String> rows = new TreeMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            int line = line(entry.getKey());
            String target = entry.getValue() == null ? "" : String.valueOf(entry.getValue()).trim();
            if (line >= 1 && !target.isEmpty()) rows.put(line - 1, target);
        }
        return rows.isEmpty() ? NONE : new RowTargets(Map.copyOf(rows));
    }

    public String at(int row) {
        return rows.get(row);
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    private static int line(Object key) {
        if (key instanceof Number number) return number.intValue();
        try {
            return Integer.parseInt(String.valueOf(key).trim());
        } catch (NumberFormatException exception) {
            return -1;
        }
    }
}
