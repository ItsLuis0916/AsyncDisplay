package dev.luis.asyncDisplay.render;

import java.util.concurrent.atomic.LongAdder;

public final class PacketCounter {

    private final LongAdder pending = new LongAdder();
    private volatile int last;

    public void add(long sent) {
        pending.add(sent);
    }

    public long pending() {
        return pending.sum();
    }

    public void roll() {
        long sent = pending.sumThenReset();
        if (sent > 0L) last = (int) Math.min(Integer.MAX_VALUE, sent);
    }

    public int last() {
        return last;
    }
}
