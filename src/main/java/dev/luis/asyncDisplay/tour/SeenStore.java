package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SeenStore {

    private static final String KEY = "seen";

    private final Path file;
    private final Set<UUID> seen = ConcurrentHashMap.newKeySet();
    private volatile boolean broken;

    public SeenStore(Path file) {
        this.file = file;
    }

    public boolean load() {
        seen.clear();
        broken = false;
        if (!Files.exists(file)) return true;
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (IOException | InvalidConfigurationException exception) {
            broken = true;
            return false;
        }
        for (String raw : yaml.getStringList(KEY)) {
            try {
                seen.add(UUID.fromString(raw));
            } catch (IllegalArgumentException exception) {
                continue;
            }
        }
        return true;
    }

    public boolean has(UUID player) {
        return seen.contains(player);
    }

    public boolean mark(UUID player) {
        boolean added = seen.add(player);
        if (added) save();
        return added;
    }

    public boolean forget(UUID player) {
        boolean removed = seen.remove(player);
        if (removed) save();
        return removed;
    }

    public int size() {
        return seen.size();
    }

    private synchronized void save() {
        if (broken) return;
        YamlConfiguration yaml = new YamlConfiguration();
        List<String> ids = new ArrayList<>();
        for (UUID id : seen) ids.add(id.toString());
        ids.sort(null);
        yaml.set(KEY, ids);
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, yaml.saveToString());
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}
