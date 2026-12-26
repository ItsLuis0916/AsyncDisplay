package dev.luis.asyncDisplay.render;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

public record BedrockPop(Mode mode, TextColor color) {

    public enum Mode {
        SCALE,
        TINT,
        BOLD,
        NONE
    }

    public static final BedrockPop OFF = new BedrockPop(Mode.NONE, NamedTextColor.YELLOW);

    public static BedrockPop read(ConfigurationSection file) {
        Mode mode;
        try {
            mode = Mode.valueOf(file.getString("life.bedrock.pop", "scale").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            mode = Mode.SCALE;
        }
        TextColor color = TextColor.fromHexString(file.getString("life.bedrock.pop-color", "#FFFF55"));
        return new BedrockPop(mode, color == null ? NamedTextColor.YELLOW : color);
    }

    public boolean scales() {
        return mode == Mode.SCALE;
    }

    public boolean styles() {
        return mode == Mode.TINT || mode == Mode.BOLD;
    }

    public Component apply(Component text) {
        if (!styles()) return text;
        Component styled = mode == Mode.BOLD ? text.decoration(TextDecoration.BOLD, true) : text.color(color);
        return styled.children(text.children().stream().map(this::apply).toList());
    }
}
