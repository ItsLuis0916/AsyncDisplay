package dev.luis.asyncDisplay.sound;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SoundGate {

    private static final long WINDOW_MILLIS = 1000L;

    private static final class Budget {
        private long last = Long.MIN_VALUE / 2;
        private long windowStart;
        private int used;
    }

    private final Map<UUID, Budget> budgets = new ConcurrentHashMap<>();
    private volatile long minGapMillis;
    private volatile int maxPerSecond;

    public SoundGate(long minGapMillis, int maxPerSecond) {
        limits(minGapMillis, maxPerSecond);
    }

    public void limits(long minGapMillis, int maxPerSecond) {
        this.minGapMillis = Math.max(0L, minGapMillis);
        this.maxPerSecond = Math.max(1, maxPerSecond);
    }

    public boolean allow(UUID player, long now) {
        Budget budget = budgets.computeIfAbsent(player, uuid -> new Budget());
        synchronized (budget) {
            if (now - budget.last < minGapMillis) return false;
            if (now - budget.windowStart >= WINDOW_MILLIS) {
                budget.windowStart = now;
                budget.used = 0;
            }
            if (budget.used >= maxPerSecond) return false;
            budget.used++;
            budget.last = now;
            return true;
        }
    }

    public void forget(UUID player) {
        budgets.remove(player);
    }
}
