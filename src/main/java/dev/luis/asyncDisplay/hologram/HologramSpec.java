package dev.luis.asyncDisplay.hologram;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.render.DisplayStyle;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Locale;

public record HologramSpec(Content content,
                           List<String> text,
                           String item,
                           String itemTransform,
                           String block,
                           DisplayStyle style,
                           List<String> bedrockText,
                           AnimationSettings animation) {

    public enum Content {
        TEXT,
        ITEM,
        BLOCK
    }

    public static HologramSpec read(String name, ConfigurationSection root, float defaultViewDistance) {
        Content content;
        try {
            content = Content.valueOf(root.getString("content", "TEXT").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            content = Content.TEXT;
        }

        ConfigurationSection section = root.getConfigurationSection("animation");
        AnimationSettings animation = section == null ? null : AnimationReader.read(name, section);

        return new HologramSpec(content,
                root.getStringList("text"),
                root.getString("item", ""),
                root.getString("item-transform", "NONE"),
                root.getString("block", ""),
                DisplayStyle.read(root, defaultViewDistance),
                root.getStringList("bedrock.text"),
                animation);
    }

    public boolean paged() {
        return content == Content.TEXT && animation != null && animation.isEnabled()
                && animation.interactive().isEnabled() && animation.interactive().hasPages();
    }

    public boolean framed() {
        return content == Content.TEXT && animation != null && animation.isEnabled() && animation.hasFrames();
    }

    public boolean animated() {
        return framed() || paged();
    }
}
