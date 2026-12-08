package dev.luis.asyncDisplay.config;

import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class Messages {

    private final YamlConfiguration yaml;

    private Messages(YamlConfiguration yaml) {
        this.yaml = yaml;
    }

    static Messages of(YamlConfiguration yaml) {
        return new Messages(yaml);
    }

    public static Messages load(JavaPlugin plugin, String resource) {
        File file = new File(plugin.getDataFolder(), resource);
        if (!file.exists()) plugin.saveResource(resource, false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        try (InputStream stream = plugin.getResource(resource)) {
            if (stream != null) {
                try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    yaml.setDefaults(YamlConfiguration.loadConfiguration(reader));
                }
            }
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
        return new Messages(yaml);
    }

    public YamlConfiguration yaml() {
        return yaml;
    }

    public String raw(String key) {
        String value = yaml.getString(key);
        return value == null ? key : value;
    }

    public Component text(String key, String... replacements) {
        return TextFormat.parse(fill(raw(single(key, replacements)), replacements));
    }

    public void send(CommandSender target, String wanted, String... replacements) {
        String key = single(wanted, replacements);
        List<String> lines = yaml.isList(key) ? yaml.getStringList(key) : List.of(raw(key));
        String prefix = yaml.getString("prefix", "");
        for (String line : lines) {
            if (!line.isEmpty()) target.sendMessage(TextFormat.parse(fill(line.replace("{prefix}", prefix), replacements)));
        }
    }

    String single(String key, String... replacements) {
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            if (replacements[i].equals("count") && replacements[i + 1].equals("1") && yaml.contains(key + "-one")) {
                return key + "-one";
            }
        }
        return key;
    }

    public static String fill(String raw, String... replacements) {
        String result = raw;
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            result = result.replace("{" + replacements[i] + "}", replacements[i + 1]);
        }
        return result;
    }
}
