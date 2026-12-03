package dev.luis.asyncDisplay.life;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SpatialIndex<T> {

    public record Cells(Object world, int minX, int minZ, int maxX, int maxZ) {
    }

    private final Map<Object, Map<Long, List<T>>> worlds = new HashMap<>();
    private final int size;
    private int version;

    public SpatialIndex(int size) {
        this.size = size;
    }

    public int cell(double coordinate) {
        return Math.floorDiv((int) Math.floor(coordinate), size);
    }

    public Cells cells(Object world, double minX, double minZ, double maxX, double maxZ) {
        return new Cells(world, cell(minX), cell(minZ), cell(maxX), cell(maxZ));
    }

    public void clear() {
        worlds.clear();
        version++;
    }

    public void add(T value, Cells cells) {
        Map<Long, List<T>> map = worlds.computeIfAbsent(cells.world(), ignored -> new HashMap<>());
        for (int x = cells.minX(); x <= cells.maxX(); x++) {
            for (int z = cells.minZ(); z <= cells.maxZ(); z++) {
                map.computeIfAbsent(key(x, z), ignored -> new ArrayList<>()).add(value);
            }
        }
    }

    public List<T> at(Object world, int x, int z) {
        Map<Long, List<T>> map = worlds.get(world);
        if (map == null) return List.of();
        return map.getOrDefault(key(x, z), List.of());
    }

    public int version() {
        return version;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }
}
