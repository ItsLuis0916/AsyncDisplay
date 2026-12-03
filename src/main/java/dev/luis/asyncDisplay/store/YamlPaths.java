package dev.luis.asyncDisplay.store;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class YamlPaths {

    private static final String TEXT = "text";

    private YamlPaths() {
    }

    public static String join(String base, String key) {
        if (base == null || base.isEmpty()) return key;
        if (key == null || key.isEmpty()) return base;
        return base + "." + key;
    }

    public static Object get(ConfigurationSection root, String path) {
        Object current = root;
        for (String part : path.split("\\.")) {
            if (part.equals(TEXT) && (current instanceof String || current instanceof List<?>)) continue;
            if (current instanceof ConfigurationSection section) {
                current = section.get(part);
            } else if (current instanceof Map<?, ?> map) {
                current = map.get(part);
            } else if (current instanceof List<?> list) {
                int index = index(part);
                current = index >= 0 && index < list.size() ? list.get(index) : null;
            } else {
                return null;
            }
        }
        return current;
    }

    public static boolean set(ConfigurationSection root, String path, Object value) {
        String[] parts = path.split("\\.");
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            if (i > 0) prefix.append('.');
            prefix.append(parts[i]);
            if (root.get(prefix.toString()) instanceof List<?> list) {
                Object copy = copy(list);
                if (!setNested(copy, parts, i + 1, value)) return false;
                root.set(prefix.toString(), copy);
                return true;
            }
        }
        root.set(path, value);
        return true;
    }

    @SuppressWarnings("unchecked")
    private static boolean setNested(Object container, String[] parts, int at, Object value) {
        String part = parts[at];
        boolean last = at == parts.length - 1;
        if (container instanceof List<?>) {
            List<Object> list = (List<Object>) container;
            int index = index(part);
            if (index < 0 || index > list.size()) return false;
            if (last) {
                if (value == null) {
                    if (index < list.size()) list.remove(index);
                } else if (index == list.size()) {
                    list.add(value);
                } else {
                    list.set(index, value);
                }
                return true;
            }
            if (index == list.size()) return false;
            Object child = list.get(index);
            if (child instanceof String || child instanceof List<?> && index(parts[at + 1]) < 0) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put(TEXT, child);
                list.set(index, map);
                child = map;
            }
            return setNested(child, parts, at + 1, value);
        }
        if (container instanceof Map<?, ?>) {
            Map<String, Object> map = (Map<String, Object>) container;
            if (last) {
                if (value == null) map.remove(part);
                else map.put(part, value);
                return true;
            }
            Object child = map.get(part);
            if (child == null) {
                child = new LinkedHashMap<String, Object>();
                map.put(part, child);
            }
            return setNested(child, parts, at + 1, value);
        }
        return false;
    }

    private static Object copy(Object value) {
        if (value instanceof ConfigurationSection section) return copy(section.getValues(false));
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) result.put(String.valueOf(entry.getKey()), copy(entry.getValue()));
            return result;
        }
        if (value instanceof List<?> list) {
            List<Object> result = new ArrayList<>(list.size());
            for (Object entry : list) result.add(copy(entry));
            return result;
        }
        return value;
    }

    private static int index(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException exception) {
            return -1;
        }
    }
}
