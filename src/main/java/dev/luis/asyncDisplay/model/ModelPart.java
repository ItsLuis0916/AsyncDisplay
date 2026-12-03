package dev.luis.asyncDisplay.model;

import net.kyori.adventure.text.Component;
import org.joml.Matrix4f;

import java.util.Set;

public record ModelPart(Kind kind,
                        Matrix4f matrix,
                        Set<String> tags,
                        String content,
                        String itemTransform,
                        Component text,
                        int background,
                        byte textFlags,
                        int lineWidth,
                        byte textOpacity,
                        String billboard,
                        int brightness,
                        boolean glowing,
                        int glowColor) {

    public enum Kind {
        BLOCK,
        ITEM,
        TEXT
    }
}
