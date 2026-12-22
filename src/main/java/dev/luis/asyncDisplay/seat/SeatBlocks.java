package dev.luis.asyncDisplay.seat;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

public final class SeatBlocks {

    public record Entry(String world, int x, int y, int z, float yaw) {

        public String key() {
            return Seats.blockKey(world, x, y, z);
        }
    }

    private static final String ROOT = "blocks";

    private final Path file;
    private final Map<String, Entry> blocks = new ConcurrentHashMap<>();

    private volatile boolean broken;

    public SeatBlocks(Path file) {
        this.file = file;
    }

    public synchronized boolean load() {
        Map<String, Entry> next = new LinkedHashMap<>();
        if (Files.isRegularFile(file)) {
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.load(file.toFile());
            } catch (IOException | InvalidConfigurationException exception) {
                broken = true;
                return false;
            }
            for (Map<?, ?> map : yaml.getMapList(ROOT)) {
                if (!(map.get("world") instanceof String world) || !(map.get("x") instanceof Number x)
                        || !(map.get("y") instanceof Number y) || !(map.get("z") instanceof Number z)) continue;
                float yaw = map.get("yaw") instanceof Number number ? number.floatValue() : Float.NaN;
                Entry entry = new Entry(world, x.intValue(), y.intValue(), z.intValue(), yaw);
                next.put(entry.key(), entry);
            }
        }
        blocks.keySet().retainAll(next.keySet());
        blocks.putAll(next);
        broken = false;
        return true;
    }

    public boolean broken() {
        return broken;
    }

    public synchronized void save() throws IOException {
        if (broken) throw new IOException(file.getFileName() + " is not readable");
        List<Map<String, Object>> list = new ArrayList<>(blocks.size());
        for (Entry entry : new TreeMap<>(blocks).values()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("world", entry.world());
            map.put("x", entry.x());
            map.put("y", entry.y());
            map.put("z", entry.z());
            if (!Float.isNaN(entry.yaw())) map.put("yaw", (double) entry.yaw());
            list.add(map);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set(ROOT, list);
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, yaml.saveToString());
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public void put(Entry entry) {
        blocks.put(entry.key(), entry);
    }

    public Entry remove(String key) {
        return blocks.remove(key);
    }

    public Entry get(String key) {
        return blocks.get(key);
    }
}
