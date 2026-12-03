package dev.luis.asyncDisplay.rig;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

public record RigSpec(boolean enabled, String idle, Model model) {

    public enum Model {
        AUTO,
        WIDE,
        SLIM
    }

    public static RigSpec read(ConfigurationSection root, String defaultIdle) {
        Model model;
        try {
            model = Model.valueOf(root.getString("rig.model", "AUTO").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            model = Model.AUTO;
        }
        return new RigSpec(root.getBoolean("rig.enabled", false),
                root.getString("rig.idle", defaultIdle).trim().toLowerCase(Locale.ROOT), model);
    }
}
