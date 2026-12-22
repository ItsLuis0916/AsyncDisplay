package dev.luis.asyncDisplay.render;

import java.util.concurrent.atomic.AtomicInteger;

public final class EntityIds {

    private static final int SPAN = 0x08000000;
    private static final AtomicInteger OFFSET = new AtomicInteger();
    private static volatile int start = 0x60000000;

    private EntityIds() {
    }

    public static void start(int value) {
        long end = (long) value + SPAN;
        boolean reserved = end > 0x70000000L && value <= 0x77FFFFFF;
        boolean fancy = end > 0x40000000L && value < 0x48000000;
        if (value > 0 && !reserved && !fancy && end <= Integer.MAX_VALUE) start = value;
    }

    public static boolean ours(int id) {
        return id >= start && id - start < SPAN;
    }

    public static int next() {
        return start + Math.floorMod(OFFSET.getAndIncrement(), SPAN);
    }
}
