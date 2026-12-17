package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public record Bubble(Double height, Double scale, Double perBlock, String background) {

    public static final Bubble NONE = new Bubble(null, null, null, null);

    public static Bubble parse(ConfigurationSection section) {
        if (section == null) return NONE;
        return new Bubble(number(section, "height"), number(section, "scale"), number(section, "scale-per-block"),
                section.get("background") == null ? null : String.valueOf(section.get("background")));
    }

    private static Double number(ConfigurationSection section, String key) {
        return section.get(key) instanceof Number number ? number.doubleValue() : null;
    }

    public void write(YamlConfiguration yaml) {
        if (height != null) yaml.set("bubble.height", height);
        if (scale != null) yaml.set("bubble.scale", scale);
        if (perBlock != null) yaml.set("bubble.scale-per-block", perBlock);
        if (background != null) yaml.set("bubble.background", background);
    }
}
