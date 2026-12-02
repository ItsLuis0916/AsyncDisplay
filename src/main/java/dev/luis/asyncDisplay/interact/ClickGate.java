package dev.luis.asyncDisplay.interact;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

public final class ClickGate {

    private record Key(UUID player, boolean left) {
    }

    private final Map<Key, Long> seen = new ConcurrentHashMap<>();
    private final LongSupplier windowMillis;

    public ClickGate(LongSupplier windowMillis) {
        this.windowMillis = windowMillis;
    }

    public boolean recent(UUID player, boolean left) {
        Long last = seen.get(new Key(player, left));
        return last != null && System.currentTimeMillis() - last < windowMillis.getAsLong();
    }

    public void mark(UUID player, boolean left) {
        seen.put(new Key(player, left), System.currentTimeMillis());
    }

    public void forget(UUID player) {
        seen.remove(new Key(player, true));
        seen.remove(new Key(player, false));
    }
}
