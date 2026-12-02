package dev.luis.asyncDisplay.importer;

import dev.luis.asyncDisplay.store.UndoStack;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class ImportHistory {

    public record Undone(List<String> removed, List<String> kept) {
    }

    private static final String SUFFIX = ".yml";
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS", Locale.ROOT);

    private final Path objects;
    private final Path trash;
    private final Path history;
    private final Path batches;

    public ImportHistory(Path root) {
        this.objects = root.resolve("objects");
        this.trash = root.resolve("trash");
        this.history = root.resolve("history.yml");
        this.batches = root.resolve("imports.yml");
    }

    public void add(Map<String, String> contents) throws IOException {
        List<Map<?, ?>> list = load();
        Map<String, Object> batch = new LinkedHashMap<>();
        batch.put("history", entries());
        batch.put("objects", new LinkedHashMap<>(contents));
        list.add(batch);
        save(list);
        for (Map.Entry<String, String> entry : contents.entrySet()) {
            write(objects.resolve(entry.getKey() + SUFFIX), entry.getValue());
        }
    }

    public Undone undo() throws IOException {
        List<Map<?, ?>> list = load();
        if (list.isEmpty()) return null;
        Map<?, ?> batch = list.getLast();
        List<Integer> now = entries();
        if (!now.isEmpty() && !((List<?>) batch.get("history")).contains(now.getLast())) return null;

        List<String> removed = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        Path target = trash.resolve(LocalDateTime.now().format(STAMP));
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) batch.get("objects")).entrySet()) {
            String name = String.valueOf(entry.getKey());
            Path file = objects.resolve(name + SUFFIX);
            if (!Files.exists(file)) continue;
            if (!Files.readString(file, StandardCharsets.UTF_8).equals(entry.getValue())) {
                kept.add(name);
                continue;
            }
            Files.createDirectories(target);
            Files.move(file, target.resolve(name + SUFFIX), StandardCopyOption.REPLACE_EXISTING);
            removed.add(name);
        }
        list.removeLast();
        save(list);
        return new Undone(removed, kept);
    }

    private List<Integer> entries() throws IOException {
        UndoStack stack = new UndoStack(Integer.MAX_VALUE);
        if (Files.exists(history)) stack.load(Files.readString(history, StandardCharsets.UTF_8));
        List<Integer> result = new ArrayList<>();
        for (UndoStack.Entry entry = stack.pop(); entry != null; entry = stack.pop()) {
            result.addFirst(Objects.hash(entry.name(), entry.before(), entry.after()));
        }
        return result;
    }

    private List<Map<?, ?>> load() {
        return new ArrayList<>(YamlConfiguration.loadConfiguration(batches.toFile()).getMapList("batches"));
    }

    private void save(List<Map<?, ?>> list) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("batches", list);
        write(batches, yaml.saveToString());
    }

    private static void write(Path file, String content) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
