package dev.luis.asyncDisplay.rig;

import org.bukkit.configuration.ConfigurationSection;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.regex.Pattern;

public final class MineSkinKey {

    public static final String KEY = "npc.rig.mineskin-key";
    public static final String FILE = "npc.rig.mineskin-key-file";

    private static final String DEFAULT_FILE = "mineskin.key";
    private static final String CONFIG = "config.yml";
    private static final Pattern LINE = Pattern.compile("(?m)^[ \\t]*mineskin-key[ \\t]*:[^\\r\\n]*(\\r?\\n)?");

    private MineSkinKey() {
    }

    public static Path file(Path folder, ConfigurationSection config) {
        String raw = config.getString(FILE, DEFAULT_FILE);
        Path path = Path.of(raw == null || raw.isBlank() ? DEFAULT_FILE : raw.trim());
        return path.isAbsolute() ? path : folder.resolve(path);
    }

    public static String load(Path folder, ConfigurationSection config) throws IOException {
        Path file = file(folder, config);
        String stored = read(file);
        if (config.contains(KEY, true)) {
            String old = config.getString(KEY, "").trim();
            if (stored.isEmpty() && !old.isEmpty()) {
                write(file, old);
                stored = old;
            }
            strip(folder.resolve(CONFIG));
        }
        return stored;
    }

    static String read(Path file) throws IOException {
        return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8).trim() : "";
    }

    private static void write(Path file, String key) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, key + "\n", StandardCharsets.UTF_8);
        if (Files.getFileStore(temp).supportsFileAttributeView("posix")) {
            Files.setPosixFilePermissions(temp, PosixFilePermissions.fromString("rw-------"));
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void strip(Path config) throws IOException {
        if (!Files.isRegularFile(config)) return;
        String text = Files.readString(config, StandardCharsets.UTF_8);
        String stripped = LINE.matcher(text).replaceAll("");
        if (stripped.equals(text)) return;
        Path temp = config.resolveSibling(config.getFileName() + ".tmp");
        Files.writeString(temp, stripped, StandardCharsets.UTF_8);
        Files.move(temp, config, StandardCopyOption.REPLACE_EXISTING);
    }
}
