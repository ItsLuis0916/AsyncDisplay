package dev.luis.asyncDisplay.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;

public final class YamlMerge {

    private YamlMerge() {
    }

    public static int apply(Path file, Reader defaults) throws IOException {
        return apply(file, defaults, null);
    }

    public static int apply(Path file, Reader defaults, Path shipped) throws IOException {
        if (!Files.exists(file)) return 0;
        YamlConfiguration live = read(file);
        if (live == null) return 0;
        YamlConfiguration fresh = YamlConfiguration.loadConfiguration(defaults);
        YamlConfiguration before = shipped == null || !Files.exists(shipped) ? null : read(shipped);
        int changed = merge(live, fresh, before);
        if (changed > 0) write(file, live.saveToString());
        if (shipped != null) {
            String text = fresh.saveToString();
            if (!Files.exists(shipped) || !text.equals(Files.readString(shipped))) {
                Files.createDirectories(shipped.getParent());
                write(shipped, text);
            }
        }
        return changed;
    }

    public static int merge(ConfigurationSection live, ConfigurationSection defaults) {
        return merge(live, defaults, null);
    }

    public static int merge(ConfigurationSection live, ConfigurationSection defaults, ConfigurationSection before) {
        int changed = 0;
        for (String path : defaults.getKeys(true)) {
            Object value = defaults.get(path);
            if (value instanceof ConfigurationSection || blocked(live, path)) continue;
            if (!live.contains(path, true)) {
                live.set(path, value);
                changed++;
            } else if (untouched(live, before, path) && !Objects.equals(live.get(path), value)) {
                live.set(path, value);
                changed++;
            }
        }
        if (before == null) return changed;
        for (String path : before.getKeys(true)) {
            if (before.get(path) instanceof ConfigurationSection || defaults.contains(path, true)) continue;
            if (untouched(live, before, path) && live.contains(path, true)) {
                live.set(path, null);
                changed++;
            }
        }
        return changed;
    }

    private static boolean untouched(ConfigurationSection live, ConfigurationSection before, String path) {
        return before != null && before.contains(path, true) && !(before.get(path) instanceof ConfigurationSection)
                && Objects.equals(live.get(path), before.get(path));
    }

    private static YamlConfiguration read(Path file) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file));
            return yaml;
        } catch (InvalidConfigurationException | CharacterCodingException exception) {
            return null;
        }
    }

    private static void write(Path file, String content) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static boolean blocked(ConfigurationSection live, String path) {
        for (int dot = path.indexOf('.'); dot >= 0; dot = path.indexOf('.', dot + 1)) {
            String parent = path.substring(0, dot);
            if (live.contains(parent, true) && !live.isConfigurationSection(parent)) return true;
        }
        return false;
    }
}
