package dev.luis.asyncDisplay.editor;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

public final class InventoryVault<T> {

    public interface Carrier<T> {
        List<T> slots();

        void slots(List<T> slots);

        List<T> takeLoose();

        void give(T item);

        boolean tool(T item);

        void persist();
    }

    public record Backup<T>(List<T> slots, List<T> loose, boolean flight, boolean flying, int held) {
    }

    private final Path folder;
    private final Function<T, byte[]> writer;
    private final Function<byte[], T> reader;

    public InventoryVault(Path folder, Function<T, byte[]> writer, Function<byte[], T> reader) {
        this.folder = folder;
        this.writer = writer;
        this.reader = reader;
    }

    public boolean has(UUID uuid) {
        return Files.exists(file(uuid));
    }

    public void stash(UUID uuid, Carrier<T> carrier, boolean flight, boolean flying, int held) throws IOException {
        if (has(uuid)) throw new FileAlreadyExistsException(file(uuid).toString());
        List<T> loose = carrier.takeLoose();
        int size;
        try {
            List<T> slots = carrier.slots();
            size = slots.size();
            write(file(uuid), new Backup<>(slots, loose, flight, flying, held));
        } catch (IOException | RuntimeException exception) {
            loose.forEach(carrier::give);
            throw exception;
        }
        carrier.slots(new ArrayList<>(Collections.nCopies(size, null)));
    }

    public Backup<T> restore(UUID uuid, Carrier<T> carrier, boolean live) throws IOException {
        if (!has(uuid)) return null;
        Backup<T> backup = read(uuid);
        List<T> current = new ArrayList<>(carrier.takeLoose());
        List<T> now = carrier.slots();
        current.addAll(now);
        boolean keep = live || current.stream().anyMatch(item -> item != null && carrier.tool(item));

        List<T> slots = new ArrayList<>(Collections.nCopies(now.size(), null));
        List<T> extra = new ArrayList<>(backup.loose());
        for (int i = 0; i < backup.slots().size(); i++) {
            T item = backup.slots().get(i);
            if (i < slots.size()) slots.set(i, item);
            else if (item != null) extra.add(item);
        }
        if (keep) current.stream().filter(item -> item != null && !carrier.tool(item)).forEach(extra::add);
        carrier.slots(slots);
        extra.forEach(carrier::give);
        carrier.persist();
        Files.delete(file(uuid));
        return backup;
    }

    public Backup<T> read(UUID uuid) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file(uuid), StandardCharsets.UTF_8));
            int size = yaml.getInt("size", -1);
            if (size < 0) throw new IOException("size missing in " + file(uuid));
            List<T> slots = new ArrayList<>(Collections.nCopies(size, null));
            for (int i = 0; i < size; i++) {
                String data = yaml.getString("slots." + i);
                if (data != null) slots.set(i, decode(data));
            }
            List<T> loose = new ArrayList<>();
            for (String data : yaml.getStringList("loose")) loose.add(decode(data));
            return new Backup<>(slots, loose, yaml.getBoolean("flight"), yaml.getBoolean("flying"),
                    yaml.getInt("held"));
        } catch (InvalidConfigurationException | RuntimeException exception) {
            throw new IOException(exception);
        }
    }

    private Path file(UUID uuid) {
        return folder.resolve(uuid + ".yml");
    }

    private T decode(String data) {
        return reader.apply(Base64.getDecoder().decode(data));
    }

    private String encode(T item) {
        return Base64.getEncoder().encodeToString(writer.apply(item));
    }

    private void write(Path file, Backup<T> backup) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("size", backup.slots().size());
        yaml.set("flight", backup.flight());
        yaml.set("flying", backup.flying());
        yaml.set("held", backup.held());
        for (int i = 0; i < backup.slots().size(); i++) {
            T item = backup.slots().get(i);
            if (item != null) yaml.set("slots." + i, encode(item));
        }
        yaml.set("loose", backup.loose().stream().map(this::encode).toList());

        Files.createDirectories(folder);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        ByteBuffer bytes = ByteBuffer.wrap(yaml.saveToString().getBytes(StandardCharsets.UTF_8));
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            while (bytes.hasRemaining()) channel.write(bytes);
            channel.force(true);
        }
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
