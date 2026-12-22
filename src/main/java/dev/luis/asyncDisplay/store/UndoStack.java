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
import java.util.Objects;

public final class UndoStack {

    public static final String CONSOLE = "console";
    public static final String API = "api";

    public record Entry(String name, String before, String after, List<Entry> group, long at, String source) {

        public Entry(String name, String before, String after, List<Entry> group, long at) {
            this(name, before, after, group, at, null);
        }

        public Entry(String name, String before, String after) {
            this(name, before, after, List.of(), System.currentTimeMillis(), null);
        }

        public static Entry group(List<Entry> changes) {
            return group(null, changes);
        }

        public static Entry group(String source, List<Entry> changes) {
            return new Entry(null, null, null, List.copyOf(changes), System.currentTimeMillis(), source);
        }

        public Entry by(String who) {
            return new Entry(name, before, after, group, at, who);
        }

        boolean belongs(String who) {
            return source != null && source.equals(who);
        }
    }

    private volatile int limit;
    private final Deque<Entry> entries = new ArrayDeque<>();
    private final Deque<Entry> undone = new ArrayDeque<>();

    public UndoStack(int limit) {
        this.limit = Math.max(1, limit);
    }

    public void limit(int limit) {
        this.limit = Math.max(1, limit);
    }

    public void push(Entry entry) {
        undone.removeIf(old -> Objects.equals(old.source(), entry.source()));
        add(entries, entry);
    }

    public Entry pop() {
        return entries.pollLast();
    }

    public Entry pop(String source) {
        return take(entries, source);
    }

    public void undone(Entry entry) {
        add(undone, entry);
    }

    public Entry popRedo() {
        return undone.pollLast();
    }

    public Entry popRedo(String source) {
        return take(undone, source);
    }

    public void redone(Entry entry) {
        add(entries, entry);
    }

    private static Entry take(Deque<Entry> stack, String source) {
        for (Iterator<Entry> it = stack.descendingIterator(); it.hasNext(); ) {
            Entry entry = it.next();
            if (!entry.belongs(source)) continue;
            it.remove();
            return entry;
        }
        return null;
    }

    private void add(Deque<Entry> stack, Entry entry) {
        stack.addLast(entry);
        int own = 0;
        for (Entry old : stack) if (Objects.equals(old.source(), entry.source())) own++;
        for (Iterator<Entry> it = stack.iterator(); own > limit && it.hasNext(); ) {
            if (Objects.equals(it.next().source(), entry.source())) {
                it.remove();
                own--;
            }
        }
    }

    public int size() {
        return entries.size();
    }

    public int size(String source) {
        int count = 0;
        for (Entry entry : entries) if (entry.belongs(source)) count++;
        return count;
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
            Map<String, Object> map;
            if (entry.group().isEmpty()) {
                map = write(entry);
            } else {
                map = new LinkedHashMap<>();
                map.put("group", entry.group().stream().map(UndoStack::write).toList());
            }
            if (entry.source() != null) map.put("by", entry.source());
            list.add(map);
        }
        return list;
    }

    public boolean load(String text) {
        entries.clear();
        undone.clear();
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
            load(yaml.getMapList("entries"), entries);
            load(yaml.getMapList("redo"), undone);
            return true;
        } catch (InvalidConfigurationException | ClassCastException exception) {
            entries.clear();
            undone.clear();
            return false;
        }
    }

    private void load(List<Map<?, ?>> maps, Deque<Entry> stack) {
        for (Map<?, ?> map : maps) {
            String source = map.get("by") instanceof String by ? by : null;
            if (map.get("group") instanceof List<?> group) {
                List<Entry> changes = new ArrayList<>();
                for (Object element : group) {
                    Entry change = element instanceof Map<?, ?> values ? read(values) : null;
                    if (change != null) changes.add(change);
                }
                if (!changes.isEmpty()) add(stack, Entry.group(source, changes));
                continue;
            }
            Entry entry = read(map);
            if (entry != null) add(stack, entry.by(source));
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
