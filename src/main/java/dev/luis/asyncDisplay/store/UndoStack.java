package dev.luis.asyncDisplay.store;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class UndoStack {

    public record Entry(String name, String before, String after) {
    }

    private final int limit;
    private final Deque<Entry> entries = new ArrayDeque<>();

    public UndoStack(int limit) {
        this.limit = Math.max(1, limit);
    }

    public void push(Entry entry) {
        entries.addLast(entry);
        while (entries.size() > limit) entries.removeFirst();
    }

    public Entry pop() {
        return entries.pollLast();
    }

    public int size() {
        return entries.size();
    }

    public String serialize() {
        List<Map<String, Object>> list = new ArrayList<>(entries.size());
        for (Iterator<Entry> iterator = entries.iterator(); iterator.hasNext(); ) {
            Entry entry = iterator.next();
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("name", entry.name());
            if (entry.before() != null) map.put("before", entry.before());
            if (entry.after() != null) map.put("after", entry.after());
            list.add(map);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("entries", list);
        return yaml.saveToString();
    }

    public void load(String text) {
        entries.clear();
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException exception) {
            return;
        }
        for (Map<?, ?> map : yaml.getMapList("entries")) {
            if (!(map.get("name") instanceof String name)) continue;
            push(new Entry(name, (String) map.get("before"), (String) map.get("after")));
        }
    }
}
