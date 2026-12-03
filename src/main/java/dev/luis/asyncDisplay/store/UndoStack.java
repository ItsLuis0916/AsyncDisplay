package dev.luis.asyncDisplay.store;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class UndoStack {

    public record Entry(String name, String before, String after, List<Entry> group) {

        public Entry(String name, String before, String after) {
            this(name, before, after, List.of());
        }

        public static Entry group(List<Entry> changes) {
            return new Entry(null, null, null, List.copyOf(changes));
        }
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
        for (Entry entry : entries) {
            if (entry.group().isEmpty()) {
                list.add(write(entry));
            } else {
                list.add(Map.of("group", entry.group().stream().map(UndoStack::write).toList()));
            }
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
            if (map.get("group") instanceof List<?> group) {
                List<Entry> changes = new ArrayList<>();
                for (Object element : group) {
                    Entry change = element instanceof Map<?, ?> values ? read(values) : null;
                    if (change != null) changes.add(change);
                }
                if (!changes.isEmpty()) push(Entry.group(changes));
                continue;
            }
            Entry entry = read(map);
            if (entry != null) push(entry);
        }
    }

    private static Map<String, Object> write(Entry entry) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", entry.name());
        if (entry.before() != null) map.put("before", entry.before());
        if (entry.after() != null) map.put("after", entry.after());
        return map;
    }

    private static Entry read(Map<?, ?> map) {
        return map.get("name") instanceof String name
                ? new Entry(name, (String) map.get("before"), (String) map.get("after")) : null;
    }
}
