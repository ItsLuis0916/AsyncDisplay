package dev.luis.asyncDisplay.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.NoSuchFileException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

public final class ModelLibrary {

    private record Cached(long modified, long size, ModelData data) {
    }

    private static final String SUFFIX = ".json";
    private static final String LOCAL_TAG = "ad";
    private static final int STEM_MAX = 56;

    private final Path directory;
    private final IntSupplier defaultStep;
    private final IntSupplier maxParts;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public ModelLibrary(Path root, IntSupplier defaultStep, IntSupplier maxParts) throws IOException {
        this.directory = root.resolve("models");
        this.defaultStep = defaultStep;
        this.maxParts = maxParts;
        Files.createDirectories(directory);
    }

    public boolean exists(String name) {
        return ModelSpec.validFile(name) && Files.isRegularFile(file(name));
    }

    public ModelData get(String name) {
        if (!ModelSpec.validFile(name)) return null;
        Cached known = cache.get(name);
        return known != null ? known.data() : load(name).data();
    }

    public void refresh() {
        for (Map.Entry<String, Cached> entry : cache.entrySet()) {
            Cached known = entry.getValue();
            Path file = file(entry.getKey());
            try {
                BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
                if (attributes.isRegularFile()
                        ? attributes.lastModifiedTime().toMillis() == known.modified() && attributes.size() == known.size()
                        : known.modified() < 0L) continue;
            } catch (NoSuchFileException missing) {
                if (known.modified() < 0L) continue;
            } catch (IOException exception) {
                continue;
            }
            load(entry.getKey());
        }
    }

    public void clear() {
        cache.clear();
    }

    public ModelData parse(String json, String tag) {
        return ModelReader.read(json, tag, defaultStep.getAsInt(), maxParts.getAsInt());
    }

    public String save(String base, String json) throws IOException {
        String stem = base.length() > STEM_MAX ? base.substring(0, STEM_MAX) : base;
        String name = stem;
        for (int number = 2; ; number++) {
            try {
                Files.writeString(file(name), json, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                cache.remove(name);
                return name;
            } catch (FileAlreadyExistsException exception) {
                name = stem + "-" + number;
            }
        }
    }

    private Cached load(String name) {
        Path file = file(name);
        Cached loaded = new Cached(-1L, -1L, null);
        try {
            if (Files.isRegularFile(file)) {
                long modified = Files.getLastModifiedTime(file).toMillis();
                long size = Files.size(file);
                ModelData data;
                try {
                    data = parse(Files.readString(file, StandardCharsets.UTF_8), LOCAL_TAG);
                } catch (RuntimeException exception) {
                    data = null;
                }
                loaded = new Cached(modified, size, data);
            }
        } catch (IOException exception) {
            loaded = new Cached(-1L, -1L, null);
        }
        cache.put(name, loaded);
        return loaded;
    }

    private Path file(String name) {
        return directory.resolve(name + SUFFIX);
    }
}
