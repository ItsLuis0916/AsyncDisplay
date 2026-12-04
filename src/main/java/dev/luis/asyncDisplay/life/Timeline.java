package dev.luis.asyncDisplay.life;

import java.util.List;

public final class Timeline {

    public static final long HELD = -1L;

    private final long[] readyAt;
    private final long[] startAt;
    private final long[] duration;
    private final long[] endAt;
    private final long[] order;
    private long pending;
    private long running;
    private long orders;

    public Timeline(long[] readyAt) {
        this.readyAt = readyAt;
        int slots = readyAt.length;
        this.startAt = new long[slots];
        this.duration = new long[slots];
        this.endAt = new long[slots];
        this.order = new long[slots];
    }

    public boolean start(int slot, long now, long delay, long length, long cooldown) {
        long bit = 1L << slot;
        if ((running & bit) != 0L && endAt[slot] <= now) running &= ~bit;
        if ((pending & bit) != 0L) {
            if (length == HELD) duration[slot] = HELD;
            return false;
        }
        if ((running & bit) != 0L) {
            if (duration[slot] != HELD) endAt[slot] = now + duration[slot];
            return false;
        }
        if (now < readyAt[slot]) return false;
        readyAt[slot] = now + cooldown;
        startAt[slot] = now + delay;
        duration[slot] = length;
        pending |= bit;
        return true;
    }

    public void release(int slot, long now) {
        if (duration[slot] != HELD) return;
        long bit = 1L << slot;
        pending &= ~bit;
        if ((running & bit) != 0L) endAt[slot] = Math.min(endAt[slot], now);
    }

    public void end(int slot, long now, boolean cancel, long fallback, boolean release) {
        long bit = 1L << slot;
        if ((pending & bit) != 0L) {
            if (cancel) {
                pending &= ~bit;
                readyAt[slot] = 0L;
            } else if (release && duration[slot] == HELD) {
                duration[slot] = fallback;
            }
        }
        if (release) release(slot, now);
    }

    public long advance(long now) {
        long begun = 0L;
        for (int slot = 0; slot < readyAt.length; slot++) {
            long bit = 1L << slot;
            if ((pending & bit) != 0L) {
                if (now < startAt[slot]) continue;
                pending &= ~bit;
                running |= bit;
                endAt[slot] = duration[slot] == HELD ? Long.MAX_VALUE : now + duration[slot];
                order[slot] = ++orders;
                begun |= bit;
            } else if ((running & bit) != 0L && now >= endAt[slot]) {
                running &= ~bit;
            }
        }
        return begun;
    }

    public int top(Effect.Channel channel, List<Reaction> reactions) {
        int best = -1;
        for (int slot = 0; slot < readyAt.length; slot++) {
            if ((running & 1L << slot) == 0L || reactions.get(slot).effect().channel() != channel) continue;
            if (best < 0 || order[slot] > order[best]) best = slot;
        }
        return best;
    }

    public long startedAt(int slot) {
        return startAt[slot];
    }

    public boolean idle() {
        return pending == 0L && running == 0L;
    }

    public int active() {
        return Long.bitCount(pending | running);
    }
}
