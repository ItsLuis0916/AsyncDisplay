package dev.luis.asyncDisplay.store;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class YamlPaths {

    private static final String TEXT = "text";
    private static final java.util.Set<String> KEYED = java.util.Set.of("menu.pages", "animation.interactive.pages");

    public static final class Rejected extends IllegalArgumentException {
        public Rejected(String path) {
            super(path);
        }
    }

    private YamlPaths() {
    }

    public static String join(String base, String key) {
        if (base == null || base.isEmpty()) return key;
        if (key == null || key.isEmpty()) return base;
        return base + "." + key;
    }

    public static String last(String path) {
        return path == null ? "" : path.substring(path.lastIndexOf('.') + 1);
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
            Object current = root.get(prefix.toString());
            boolean indexed = numbered(parts[i + 1]) && !KEYED.contains(prefix.toString());
            if (!(current instanceof List<?>) && !indexed) continue;
            if (current == null && value == null) return true;
            List<Object> list = asList(current);
            if (list == null || !setNested(list, parts, i + 1, value)) return false;
            root.set(prefix.toString(), list);
            return true;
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
            if (index == list.size()) {
                if (value == null) return true;
                list.add(container(parts[at + 1]));
            }
            Object child = list.get(index);
            if (child instanceof String && numbered(parts[at + 1])) {
                child = new ArrayList<Object>(List.of(child));
                list.set(index, child);
            } else if (child instanceof String || child instanceof List<?> && !numbered(parts[at + 1])) {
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
                if (value == null) return true;
                child = container(parts[at + 1]);
                map.put(part, child);
            } else if (child instanceof String && numbered(parts[at + 1])) {
                child = new ArrayList<Object>(List.of(child));
                map.put(part, child);
            }
            return setNested(child, parts, at + 1, value);
        }
        return false;
    }

    private static boolean numbered(String part) {
        return part.matches("-?\\d+");
    }

    private static Object container(String next) {
        return numbered(next) ? new ArrayList<>() : new LinkedHashMap<String, Object>();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object current) {
        if (current == null) return new ArrayList<>();
        if (current instanceof List<?> list) return (List<Object>) plain(list);
        if (!(current instanceof ConfigurationSection section)) return new ArrayList<>(List.of(current));
        List<String> keys = new ArrayList<>(section.getKeys(false));
        if (!keys.stream().allMatch(key -> key.matches("\\d{1,9}"))) return null;
        keys.sort(Comparator.comparingInt(Integer::parseInt));
        List<Object> list = new ArrayList<>(keys.size());
        for (String key : keys) list.add(plain(section.get(key)));
        return list;
    }

    public static Object plain(Object value) {
        if (value instanceof ConfigurationSection section) return plain(section.getValues(false));
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) result.put(String.valueOf(entry.getKey()), plain(entry.getValue()));
            return result;
        }
        if (value instanceof List<?> list) {
            List<Object> result = new ArrayList<>(list.size());
            for (Object entry : list) result.add(plain(entry));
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
