package dev.luis.asyncDisplay.editor;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class Selection {

    private final Map<UUID, Set<String>> chosen = new ConcurrentHashMap<>();

    public Set<String> of(UUID uuid, Predicate<String> exists) {
        Set<String> names = chosen.get(uuid);
        if (names == null) return new TreeSet<>();
        names.removeIf(name -> !exists.test(name));
        if (names.isEmpty()) chosen.remove(uuid, names);
        return new TreeSet<>(names);
    }

    public boolean contains(UUID uuid, String name) {
        Set<String> names = chosen.get(uuid);
        return names != null && names.contains(name);
    }

    public boolean toggle(UUID uuid, String name) {
        Set<String> names = chosen.computeIfAbsent(uuid, key -> ConcurrentHashMap.newKeySet());
        if (names.add(name)) return true;
        names.remove(name);
        return false;
    }

    public void add(UUID uuid, Collection<String> names) {
        if (!names.isEmpty()) chosen.computeIfAbsent(uuid, key -> ConcurrentHashMap.newKeySet()).addAll(names);
    }

    public void remove(UUID uuid, Collection<String> names) {
        Set<String> current = chosen.get(uuid);
        if (current != null) current.removeAll(names);
    }

    public void clear(UUID uuid) {
        chosen.remove(uuid);
    }

    public Map<UUID, Set<String>> all() {
        return chosen;
    }
}
