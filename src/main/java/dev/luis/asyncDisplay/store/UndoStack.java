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

    public record Entry(String name, String before, String after, List<Entry> group, long at) {

        public Entry(String name, String before, String after) {
            this(name, before, after, List.of(), System.currentTimeMillis());
        }

        public static Entry group(List<Entry> changes) {
            return new Entry(null, null, null, List.copyOf(changes), System.currentTimeMillis());
        }
    }

    private final int limit;
    private final Deque<Entry> entries = new ArrayDeque<>();
    private final Deque<Entry> undone = new ArrayDeque<>();

    public UndoStack(int limit) {
        this.limit = Math.max(1, limit);
    }

    public void push(Entry entry) {
        undone.clear();
        add(entries, entry);
    }

    public Entry pop() {
        return entries.pollLast();
    }

    public void undone(Entry entry) {
        add(undone, entry);
    }

    public Entry popRedo() {
        return undone.pollLast();
    }

    public void redone(Entry entry) {
        add(entries, entry);
    }

    private void add(Deque<Entry> stack, Entry entry) {
        stack.addLast(entry);
        while (stack.size() > limit) stack.removeFirst();
    }

    public int size() {
        return entries.size();
    }

    public List<Entry> history() {
        return List.copyOf(entries);
    }

    public String serialize() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("entries", list(entries));
        if (!undone.isEmpty()) yaml.set("redo", list(undone));
        return yaml.saveToString();
    }

    private static List<Map<String, Object>> list(Deque<Entry> stack) {
        List<Map<String, Object>> list = new ArrayList<>(stack.size());
        for (Entry entry : stack) {
            if (entry.group().isEmpty()) {
                list.add(write(entry));
            } else {
                list.add(Map.of("group", entry.group().stream().map(UndoStack::write).toList()));
            }
        }
        return list;
    }

    public void load(String text) {
        entries.clear();
        undone.clear();
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException exception) {
            return;
        }
        load(yaml.getMapList("entries"), entries);
        load(yaml.getMapList("redo"), undone);
    }

    private void load(List<Map<?, ?>> maps, Deque<Entry> stack) {
        for (Map<?, ?> map : maps) {
            if (map.get("group") instanceof List<?> group) {
                List<Entry> changes = new ArrayList<>();
                for (Object element : group) {
                    Entry change = element instanceof Map<?, ?> values ? read(values) : null;
                    if (change != null) changes.add(change);
                }
                if (!changes.isEmpty()) add(stack, Entry.group(changes));
                continue;
            }
            Entry entry = read(map);
            if (entry != null) add(stack, entry);
        }
    }

    private static Map<String, Object> write(Entry entry) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", entry.name());
        if (entry.before() != null) map.put("before", entry.before());
        if (entry.after() != null) map.put("after", entry.after());
        if (entry.at() > 0L) map.put("at", entry.at());
        return map;
    }

    private static Entry read(Map<?, ?> map) {
        return map.get("name") instanceof String name
                ? new Entry(name, (String) map.get("before"), (String) map.get("after"), List.of(),
                map.get("at") instanceof Number at ? at.longValue() : 0L) : null;
    }
}
