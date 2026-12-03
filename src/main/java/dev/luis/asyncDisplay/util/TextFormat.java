package dev.luis.asyncDisplay.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TextFormat {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private static final int PARSED_MAX = 4096;
    private static final Map<String, Component> PARSED = new ConcurrentHashMap<>();

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexCharacter('#')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private TextFormat() {}

    public static Component legacy(String raw) {
        if (raw == null || raw.isEmpty()) return Component.empty();
        return LEGACY.deserialize(raw)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static Component parse(String raw) {
        if (raw == null || raw.isEmpty()) return Component.empty();

        Component cached = PARSED.get(raw);
        if (cached != null) return cached;

        Component component = looksLikeMiniMessage(raw)
                ? MINI.deserialize(raw)
                : LEGACY.deserialize(raw);

        Component parsed = component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        if (PARSED.size() >= PARSED_MAX) PARSED.clear();
        PARSED.put(raw, parsed);
        return parsed;
    }

    private static boolean looksLikeMiniMessage(String raw) {
        int open = raw.indexOf('<');
        return open >= 0 && raw.indexOf('>', open) > open;
    }

    public static String plain(String raw) {
        return PlainTextComponentSerializer.plainText().serialize(parse(raw));
    }

    public static String firstHexColor(String raw) {
        if (raw == null) return null;

        for (int i = 0; i + 6 < raw.length(); i++) {
            char c = raw.charAt(i);
            boolean legacy = (c == '&' || c == '§') && raw.charAt(i + 1) == '#';
            boolean mini = c == '<' && raw.charAt(i + 1) == '#';
            if (!legacy && !mini) continue;

            int start = i + 2;
            if (start + 6 > raw.length()) continue;

            String hex = raw.substring(start, start + 6);
            if (isHex(hex)) return "#" + hex;
        }
        return null;
    }

    public static String recolor(String template, String hexColor) {
        if (template == null || hexColor == null) return template;

        String existing = firstHexColor(template);
        if (existing == null) return template;

        return template.replace(existing.substring(1), hexColor.substring(1));
    }

    private static boolean isHex(String candidate) {
        for (int i = 0; i < candidate.length(); i++) {
            if (Character.digit(candidate.charAt(i), 16) < 0) return false;
        }
        return true;
    }
}
