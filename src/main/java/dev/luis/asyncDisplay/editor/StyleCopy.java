package dev.luis.asyncDisplay.editor;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StyleCopy {

    private StyleCopy() {
    }

    public static boolean apply(ConfigurationSection source, ConfigurationSection target, List<String> keys) {
        boolean changed = false;
        for (String key : keys) {
            Object value = plain(source.get(key));
            Object before = plain(target.get(key));
            if (value == null ? before == null : value.equals(before)) continue;
            target.set(key, null);
            if (value instanceof Map<?, ?> map) target.createSection(key, map);
            else if (value != null) target.set(key, value);
            changed = true;
        }
        return changed;
    }

    static Object plain(Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (String key : section.getKeys(false)) map.put(key, plain(section.get(key)));
            return map;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, child) -> copy.put(String.valueOf(key), plain(child)));
            return copy;
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            for (Object child : list) copy.add(plain(child));
            return copy;
        }
        return value;
    }
}
