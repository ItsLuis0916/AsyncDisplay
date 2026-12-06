package dev.luis.asyncDisplay.render;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class TextPackets {

    public record Key(int entityId, Object content, boolean bedrock, Object version) {
    }

    private final Map<Key, byte[]> encoded;
    private volatile int limit;
    private long hits;
    private long misses;

    public TextPackets(int limit) {
        this.limit = Math.max(0, limit);
        this.encoded = new LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Key, byte[]> eldest) {
                return size() > TextPackets.this.limit;
            }
        };
    }

    public boolean on() {
        return limit > 0;
    }

    public void limit(int limit) {
        synchronized (encoded) {
            this.limit = Math.max(0, limit);
            if (this.limit == 0) encoded.clear();
        }
    }

    public byte[] get(Key key, Supplier<byte[]> encode) {
        synchronized (encoded) {
            byte[] bytes = encoded.get(key);
            if (bytes != null) {
                hits++;
                return bytes;
            }
        }
        byte[] bytes = encode.get();
        synchronized (encoded) {
            misses++;
            if (bytes != null && limit > 0) encoded.put(key, bytes);
        }
        return bytes;
    }

    public int size() {
        synchronized (encoded) {
            return encoded.size();
        }
    }

    public long hits() {
        synchronized (encoded) {
            return hits;
        }
    }

    public long misses() {
        synchronized (encoded) {
            return misses;
        }
    }
}
