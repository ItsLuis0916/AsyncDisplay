package dev.luis.asyncDisplay.interact;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

public final class ClickGate {

    private record Key(UUID player, boolean left) {
    }

    private static final long HELD_MILLIS = 5000L;

    private final Map<Key, Long> seen = new ConcurrentHashMap<>();
    private final Map<Key, Long> held = new ConcurrentHashMap<>();
    private final LongSupplier windowMillis;

    public ClickGate(LongSupplier windowMillis) {
        this.windowMillis = windowMillis;
    }

    public boolean recent(UUID player, boolean left) {
        Long since = held.get(new Key(player, left));
        return repeated(player, left) || since != null && System.currentTimeMillis() - since < HELD_MILLIS;
    }

    public boolean repeated(UUID player, boolean left) {
        Long last = seen.get(new Key(player, left));
        return last != null && System.currentTimeMillis() - last < windowMillis.getAsLong();
    }

    public void mark(UUID player, boolean left) {
        seen.put(new Key(player, left), System.currentTimeMillis());
    }

    public long hold(UUID player, boolean left) {
        long now = System.currentTimeMillis();
        seen.put(new Key(player, left), now);
        held.put(new Key(player, left), now);
        return now;
    }

    public void release(UUID player, boolean left, long since) {
        held.remove(new Key(player, left), since);
    }

    public void forget(UUID player) {
        seen.remove(new Key(player, true));
        seen.remove(new Key(player, false));
        held.remove(new Key(player, true));
        held.remove(new Key(player, false));
    }
}
