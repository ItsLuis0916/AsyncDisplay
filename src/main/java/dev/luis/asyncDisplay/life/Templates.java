package dev.luis.asyncDisplay.life;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class Templates {

    public record Template(String name, String label, List<Map<String, Object>> reactions) {
    }

    public enum Removal {
        DELETED,
        SHIPPED,
        UNKNOWN,
        FAILED
    }

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final String TRASH = "trash";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final String SHIPPED = "templates.yml";
    private static final String FOLDER = "templates";
    private static final String SUFFIX = ".yml";

    private final Path shipped;
    private final Path folder;
    private final Path trash;
    private volatile Map<String, Template> templates = Map.of();
    private String stamp;

    public Templates(Path root) {
        this.shipped = root.resolve(SHIPPED);
        this.folder = root.resolve(FOLDER);
        this.trash = root.resolve(TRASH);
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    public List<Template> all() {
        return List.copyOf(templates.values());
    }

    public Template get(String name) {
        return name == null ? null : templates.get(name);
    }

    public synchronized void reload() {
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(folder)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder, "*" + SUFFIX)) {
                stream.forEach(files::add);
            } catch (IOException exception) {
                return;
            }
            Collections.sort(files);
        }
        StringBuilder now = new StringBuilder(stamp(shipped));
        for (Path file : files) now.append(stamp(file));
        if (now.toString().equals(stamp)) return;
        stamp = now.toString();

        Map<String, Template> found = new LinkedHashMap<>();
        YamlConfiguration bundled = load(shipped);
        ConfigurationSection section = bundled == null ? null : bundled.getConfigurationSection(FOLDER);
        if (section != null) {
            for (String name : section.getKeys(false)) add(found, name, section.getConfigurationSection(name));
        }
        for (Path file : files) {
            String fileName = file.getFileName().toString();
            add(found, fileName.substring(0, fileName.length() - SUFFIX.length()), load(file));
        }
        templates = found;
    }

    private static String stamp(Path file) {
        try {
            return file.getFileName() + ":" + Files.getLastModifiedTime(file).toMillis() + ":" + Files.size(file) + ";";
        } catch (IOException exception) {
            return "";
        }
    }

    public synchronized boolean save(String name, List<? extends Map<?, ?>> reactions) throws IOException {
        if (!validName(name) || reactions.isEmpty()) return false;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("label", name);
        yaml.set(Reaction.KEY, copy(reactions));
        Files.createDirectories(folder);
        Path file = folder.resolve(name + SUFFIX);
        if (Files.isRegularFile(file) && load(file) == null) return false;
        Path temp = folder.resolve(name + SUFFIX + ".tmp");
        Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        reload();
        return true;
    }

    public boolean removable(String name) {
        return validName(name) && Files.isRegularFile(folder.resolve(name + SUFFIX));
    }

    public synchronized Removal delete(String name) {
        reload();
        if (!removable(name)) return get(name) == null ? Removal.UNKNOWN : Removal.SHIPPED;
        try {
            Path target = trash.resolve(LocalDateTime.now().format(STAMP)).resolve(FOLDER);
            Files.createDirectories(target);
            Files.move(folder.resolve(name + SUFFIX), target.resolve(name + SUFFIX),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            return Removal.FAILED;
        }
        reload();
        return Removal.DELETED;
    }

    public static void apply(ConfigurationSection object, Template template) {
        List<Map<String, Object>> merged = copy(object.getMapList(Reaction.KEY));
        for (Map<String, Object> reaction : copy(template.reactions())) {
            if (!merged.contains(reaction)) merged.add(reaction);
        }
        object.set(Reaction.KEY, merged);
    }

    private static void add(Map<String, Template> found, String name, ConfigurationSection source) {
        if (source == null || !validName(name)) return;
        List<Map<String, Object>> reactions = copy(source.getMapList(Reaction.KEY));
        if (!reactions.isEmpty()) found.put(name, new Template(name, source.getString("label", name), reactions));
    }

    private static List<Map<String, Object>> copy(List<? extends Map<?, ?>> source) {
        List<Map<String, Object>> result = new ArrayList<>(source.size());
        for (Map<?, ?> map : source) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, value) -> copy.put(String.valueOf(key),
                    value instanceof List<?> list ? new ArrayList<>(list) : value));
            result.add(copy);
        }
        return result;
    }

    private static YamlConfiguration load(Path file) {
        if (!Files.isRegularFile(file)) return null;
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException exception) {
            return null;
        }
        return yaml;
    }
}
