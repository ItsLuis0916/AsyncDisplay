package dev.luis.asyncDisplay.hologram;

import dev.luis.asyncDisplay.image.ImageSpec;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.render.DisplayStyle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.List;
import java.util.Locale;

public record HologramSpec(Content content,
                           List<String> text,
                           String item,
                           String itemTransform,
                           String block,
                           DisplayStyle style,
                           List<String> bedrockText,
                           boolean bedrockVisible,
                           AnimationSettings animation,
                           ImageSpec image) {

    private static final long STILL_MILLIS = 3_600_000L;

    public enum Content {
        TEXT,
        ITEM,
        BLOCK,
        IMAGE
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

        Pages pages = Pages.read(root);
        if (content == Content.TEXT && pages == null) animation = effectFrame(name, animation, root.getStringList("text"));
        if (content == Content.TEXT && pages != null && !pages.click() && pages.turnsByItself()) {
            animation = timed(name, animation, pages);
        }
        return new HologramSpec(content,
                pages == null ? root.getStringList("text") : pages.page(0),
                root.getString("item", ""),
                root.getString("item-transform", "NONE"),
                root.getString("block", ""),
                DisplayStyle.read(root, defaultViewDistance),
                root.getStringList("bedrock.text"),
                root.getBoolean("bedrock.visible", true),
                animation,
                content == Content.IMAGE ? ImageSpec.read(root) : null);
    }

    static AnimationSettings timed(String name, AnimationSettings animation, Pages pages) {
        AnimationSettings timed = animation != null ? animation : AnimationReader.read(name, new MemoryConfiguration());
        timed.frames().clear();
        timed.frames().addAll(pages.frames());
        return timed;
    }

    static AnimationSettings effectFrame(String name, AnimationSettings animation, List<String> text) {
        if (text.isEmpty() || animation != null && (animation.hasFrames() || animation.interactive().hasPages())) {
            return animation;
        }
        boolean inline = text.stream().anyMatch(TextEffect::inline);
        if (!inline && (animation == null || animation.textEffect() == null)) return animation;
        AnimationSettings framed = animation != null ? animation : AnimationReader.read(name, new MemoryConfiguration());
        framed.frames().add(new Frame(List.copyOf(text), STILL_MILLIS));
        return framed;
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

    public boolean singleDisplay() {
        return animated() && animation.block(false);
    }
}
