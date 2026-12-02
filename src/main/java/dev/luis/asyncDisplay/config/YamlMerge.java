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

public final class YamlMerge {

    private YamlMerge() {
    }

    public static int apply(Path file, Reader defaults) throws IOException {
        if (!Files.exists(file)) return 0;
        YamlConfiguration live = new YamlConfiguration();
        try {
            live.loadFromString(Files.readString(file));
        } catch (InvalidConfigurationException | CharacterCodingException exception) {
            return 0;
        }
        int added = merge(live, YamlConfiguration.loadConfiguration(defaults));
        if (added == 0) return 0;
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, live.saveToString());
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        return added;
    }

    public static int merge(ConfigurationSection live, ConfigurationSection defaults) {
        int added = 0;
        for (String path : defaults.getKeys(true)) {
            Object value = defaults.get(path);
            if (value instanceof ConfigurationSection || live.contains(path, true) || blocked(live, path)) continue;
            live.set(path, value);
            added++;
        }
        return added;
    }

    private static boolean blocked(ConfigurationSection live, String path) {
        for (int dot = path.indexOf('.'); dot >= 0; dot = path.indexOf('.', dot + 1)) {
            String parent = path.substring(0, dot);
            if (live.contains(parent, true) && !live.isConfigurationSection(parent)) return true;
        }
        return false;
    }
}
