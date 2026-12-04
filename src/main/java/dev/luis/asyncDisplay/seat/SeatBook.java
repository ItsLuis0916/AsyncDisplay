package dev.luis.asyncDisplay.seat;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SeatBook {

    private final Map<String, UUID> taken = new ConcurrentHashMap<>();
    private final Map<UUID, String> sitting = new ConcurrentHashMap<>();

    public synchronized boolean claim(String key, UUID who, Set<String> reserved) {
        if (key == null || who == null || reserved.contains(key) || sitting.containsKey(who)) return false;
        if (taken.putIfAbsent(key, who) != null) return false;
        sitting.put(who, key);
        return true;
    }

    public synchronized String release(UUID who) {
        String key = who == null ? null : sitting.remove(who);
        if (key != null) taken.remove(key, who);
        return key;
    }

    public UUID occupant(String key) {
        return key == null ? null : taken.get(key);
    }

    public String seatOf(UUID who) {
        return who == null ? null : sitting.get(who);
    }

    public boolean free(String key, Set<String> reserved) {
        return key != null && !taken.containsKey(key) && !reserved.contains(key);
    }

    public Set<UUID> sitters() {
        return Set.copyOf(sitting.keySet());
    }
}
