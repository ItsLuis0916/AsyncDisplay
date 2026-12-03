package dev.luis.asyncDisplay.object;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.Locale;
import java.util.regex.Pattern;

public record DisplayObject(String name, String id, ObjectType type, Position position, String yaml) {

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,48}");

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    public static DisplayObject parse(String name, String yaml) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        ObjectType type;
        try {
            type = ObjectType.valueOf(config.getString("type", "").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new InvalidConfigurationException("type");
        }
        return new DisplayObject(name, config.getString("id", name), type, Position.read(config), yaml);
    }

    public YamlConfiguration config() {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (InvalidConfigurationException exception) {
            throw new IllegalStateException(exception);
        }
        return config;
    }
}
