package dev.luis.asyncDisplay.model;

import dev.luis.asyncDisplay.interact.ClickButton;
import dev.luis.asyncDisplay.render.DisplayStyle;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record ModelSpec(String model,
                        DisplayStyle style,
                        String clip,
                        String sound,
                        Trigger trigger,
                        boolean repeat,
                        double nearRadius,
                        ClickButton button,
                        BedrockMode bedrock,
                        List<String> bedrockText,
                        boolean bedrockVisible) {

    public enum Trigger {
        NONE,
        LOOP,
        CLICK,
        NEAR
    }

    public enum BedrockMode {
        SIMPLIFIED,
        OFF,
        HOLOGRAM
    }

    private static final Pattern FILE = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    public boolean hiddenOnBedrock() {
        return !bedrockVisible || bedrock == BedrockMode.OFF;
    }

    public static boolean validFile(String name) {
        return name != null && FILE.matcher(name).matches();
    }

    public static ModelSpec read(ConfigurationSection root, float defaultViewDistance) {
        return new ModelSpec(
                root.getString("model", ""),
                DisplayStyle.read(root, defaultViewDistance),
                root.getString("animation.clip", ""),
                root.getString("animation.sound", ""),
                parse(Trigger.class, root.getString("animation.trigger"), Trigger.NONE),
                root.getBoolean("animation.repeat", false),
                Math.max(0.5D, root.getDouble("animation.near-radius", 6.0D)),
                ClickButton.parse(root.getString("animation.click-button"), ClickButton.ANY),
                Boolean.FALSE.equals(root.get("bedrock.mode")) ? BedrockMode.OFF
                        : parse(BedrockMode.class, root.getString("bedrock.mode"), BedrockMode.SIMPLIFIED),
                root.getStringList("bedrock.text"),
                root.getBoolean("bedrock.visible", true));
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, E fallback) {
        if (raw == null) return fallback;
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
