package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SeenStore {

    private static final String KEY = "seen";

    private final Path file;
    private final Set<UUID> seen = ConcurrentHashMap.newKeySet();

    public SeenStore(Path file) {
        this.file = file;
    }

    public void load() {
        seen.clear();
        if (!Files.exists(file)) return;
        for (String raw : YamlConfiguration.loadConfiguration(file.toFile()).getStringList(KEY)) {
            try {
                seen.add(UUID.fromString(raw));
            } catch (IllegalArgumentException exception) {
                continue;
            }
        }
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
        YamlConfiguration yaml = new YamlConfiguration();
        List<String> ids = new ArrayList<>();
        for (UUID id : seen) ids.add(id.toString());
        ids.sort(null);
        yaml.set(KEY, ids);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, yaml.saveToString());
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}
