package dev.luis.asyncDisplay.render;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextPacketsTest {

    private static TextPackets.Key key(int id, String text, Object version) {
        return new TextPackets.Key(id, Component.text(text), false, version);
    }

    @Test
    void sameLineForAnotherViewerIsEncodedOnce() {
        TextPackets cache = new TextPackets(8);
        AtomicInteger encoded = new AtomicInteger();
        byte[] first = cache.get(key(1, "hello", "v1"), () -> new byte[]{(byte) encoded.incrementAndGet()});
        byte[] second = cache.get(key(1, "hello", "v1"), () -> new byte[]{(byte) encoded.incrementAndGet()});
        assertArrayEquals(first, second);
        assertEquals(1, encoded.get());
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
    }

    @Test
    void changedTextEntityOrVersionIsEncodedAgain() {
        TextPackets cache = new TextPackets(8);
        AtomicInteger encoded = new AtomicInteger();
        cache.get(key(1, "hello", "v1"), () -> new byte[]{(byte) encoded.incrementAndGet()});
        cache.get(key(1, "hello!", "v1"), () -> new byte[]{(byte) encoded.incrementAndGet()});
        cache.get(key(2, "hello", "v1"), () -> new byte[]{(byte) encoded.incrementAndGet()});
        cache.get(key(1, "hello", "v2"), () -> new byte[]{(byte) encoded.incrementAndGet()});
        cache.get(new TextPackets.Key(1, Component.text("hello"), true, "v1"),
                () -> new byte[]{(byte) encoded.incrementAndGet()});
        assertEquals(5, encoded.get());
        assertEquals(5, cache.size());
    }

    @Test
    void boundedAndCanBeSwitchedOff() {
        TextPackets cache = new TextPackets(2);
        cache.get(key(1, "a", "v"), () -> new byte[]{1});
        cache.get(key(1, "b", "v"), () -> new byte[]{2});
        cache.get(key(1, "a", "v"), () -> new byte[]{9});
        cache.get(key(1, "c", "v"), () -> new byte[]{3});
        assertEquals(2, cache.size());
        assertArrayEquals(new byte[]{1}, cache.get(key(1, "a", "v"), () -> new byte[]{7}));
        assertArrayEquals(new byte[]{8}, cache.get(key(1, "b", "v"), () -> new byte[]{8}));
        assertTrue(cache.on());
        cache.limit(0);
        assertFalse(cache.on());
        assertEquals(0, cache.size());
        assertArrayEquals(new byte[]{4}, cache.get(key(1, "a", "v"), () -> new byte[]{4}));
        assertEquals(0, cache.size());
    }
}
