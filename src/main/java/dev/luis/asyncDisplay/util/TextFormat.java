package dev.luis.asyncDisplay.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextFormat {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private static final Pattern SECTION = Pattern.compile(
            "§(?:[xX]((?:§[0-9a-fA-F]){6})|#([0-9a-fA-F]{6})|([0-9a-zA-Z]))?");
    private static final Pattern AMPERSAND = Pattern.compile(
            "&(?=#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR]|[xX](?:&[0-9a-fA-F]){6})");
    private static final List<String> COLORS = List.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
            "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow",
            "white");
    private static final String DECORATIONS = "klmno";
    private static final int PARSED_MAX = 4096;
    private static final Map<String, Component> PARSED = new ConcurrentHashMap<>();
    private static final Map<Component, Component> BEDROCK = new ConcurrentHashMap<>();
    private static final Map<String, Component> FLAT = new ConcurrentHashMap<>();

    private static volatile Component objectSymbol = Component.empty();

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

        Component parsed = read(raw);
        if (PARSED.size() >= PARSED_MAX) PARSED.clear();
        PARSED.put(raw, parsed);
        return parsed;
    }

    private static Component read(String raw) {
        Component component = looksLikeMiniMessage(raw)
                ? MINI.deserialize(tags(raw))
                : LEGACY.deserialize(raw);
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static String tags(String raw) {
        if (raw.indexOf('§') < 0) return raw;
        Matcher code = SECTION.matcher(raw);
        StringBuilder out = new StringBuilder(raw.length());
        Set<TextDecoration> active = EnumSet.noneOf(TextDecoration.class);
        while (code.find()) {
            String hex = code.group(1) != null ? code.group(1).replace("§", "") : code.group(2);
            char key = code.group(3) == null ? ' ' : Character.toLowerCase(code.group(3).charAt(0));
            int decoration = DECORATIONS.indexOf(key);
            int color = Character.digit(key, 16);
            StringBuilder tag = new StringBuilder();
            if (decoration >= 0) {
                TextDecoration added = TextDecoration.values()[decoration];
                active.add(added);
                tag.append('<').append(added).append('>');
            } else if (hex != null || color >= 0 || key == 'r') {
                for (TextDecoration old : active) tag.append("<!").append(old).append('>');
                active.clear();
                tag.append('<').append(hex != null ? "#" + hex : COLORS.get(color >= 0 ? color : COLORS.size() - 1))
                        .append('>');
            }
            code.appendReplacement(out, Matcher.quoteReplacement(tag.toString()));
        }
        code.appendTail(out);
        return out.toString();
    }

    public static Component parseFlat(String raw) {
        if (raw == null || raw.isEmpty()) return Component.empty();
        Component cached = FLAT.get(raw);
        if (cached != null) return cached;
        Component flat = flat(read(raw));
        if (FLAT.size() >= PARSED_MAX) FLAT.clear();
        FLAT.put(raw, flat);
        return flat;
    }

    static Component flat(Component root) {
        if (!(root instanceof TextComponent text)) return root;
        List<Component> runs = new ArrayList<>();
        StringBuilder pending = new StringBuilder();
        Style[] current = new Style[1];
        for (Component child : root.children()) {
            if (!runs(child, Style.empty(), runs, pending, current)) return root;
        }
        if (!pending.isEmpty()) runs.add(Component.text(pending.toString(), current[0]));
        return Component.text(text.content(), root.style()).children(runs);
    }

    private static boolean runs(Component node, Style inherited, List<Component> runs, StringBuilder pending,
                                Style[] current) {
        if (!(node instanceof TextComponent part)) return false;
        Style style = node.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (!part.content().isEmpty()) {
            if (!style.equals(current[0])) {
                if (!pending.isEmpty()) runs.add(Component.text(pending.toString(), current[0]));
                pending.setLength(0);
                current[0] = style;
            }
            pending.append(part.content());
        }
        for (Component child : node.children()) {
            if (!runs(child, style, runs, pending, current)) return false;
        }
        return true;
    }

    public static String mini(String raw) {
        if (raw == null || raw.isEmpty() || looksLikeMiniMessage(raw)) return raw;
        if (raw.indexOf('&') < 0 && raw.indexOf('§') < 0) return raw;
        return MINI.serialize(LEGACY.deserialize(raw));
    }

    public static String placed(String row, String value) {
        if (value == null || value.indexOf('&') < 0 || !looksLikeMiniMessage(row)) return value;
        return AMPERSAND.matcher(value).replaceAll("§");
    }

    static boolean looksLikeMiniMessage(String raw) {
        int open = raw.indexOf('<');
        return open >= 0 && raw.indexOf('>', open) > open;
    }

    public static void objectSymbol(String raw) {
        objectSymbol = parse(raw);
        BEDROCK.clear();
    }

    public static Component bedrock(Component component) {
        if (component == null) return Component.empty();
        Component cached = BEDROCK.get(component);
        if (cached != null) return cached;
        Component bare = strip(component);
        List<Component> runs = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        Style[] current = new Style[1];
        Component flat = bare;
        if (flatten(bare, Style.empty(), runs, text, current)) {
            close(runs, text, current[0]);
            flat = runs.size() == 1 ? runs.getFirst() : Component.text().append(runs).build();
        }
        if (blank(flat)) flat = Component.empty();
        if (BEDROCK.size() >= PARSED_MAX) BEDROCK.clear();
        BEDROCK.put(component, flat);
        return flat;
    }

    public static Component withoutObjects(Component component) {
        return component == null ? null : strip(component);
    }

    private static Component strip(Component node) {
        List<Component> children = node.children().stream().map(TextFormat::strip).toList();
        if (!(node instanceof ObjectComponent)) return node.children(children);
        return Component.text().style(node.style()).append(objectSymbol).append(children).build();
    }

    private static boolean blank(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component).codePoints()
                .allMatch(code -> Character.isWhitespace(code) || Character.isSpaceChar(code));
    }

    private static boolean flatten(Component node, Style inherited, List<Component> runs, StringBuilder text,
                                   Style[] current) {
        if (!(node instanceof TextComponent part)) return false;
        Style style = node.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (!part.content().isEmpty()) {
            Style named = named(style);
            if (!named.equals(current[0])) {
                close(runs, text, current[0]);
                current[0] = named;
            }
            text.append(part.content());
        }
        for (Component child : node.children()) {
            if (!flatten(child, style, runs, text, current)) return false;
        }
        return true;
    }

    private static Style named(Style style) {
        TextColor color = style.color();
        Map<TextDecoration, TextDecoration.State> decorations = new EnumMap<>(TextDecoration.class);
        for (TextDecoration decoration : TextDecoration.values()) {
            TextDecoration.State state = style.decoration(decoration);
            if (state != TextDecoration.State.NOT_SET) decorations.put(decoration, state);
        }
        return Style.style().color(color == null ? null : NamedTextColor.nearestTo(color))
                .decorations(decorations).build();
    }

    private static void close(List<Component> runs, StringBuilder text, Style style) {
        if (text.isEmpty()) return;
        runs.add(Component.text(text.toString(), style == null ? Style.empty() : style));
        text.setLength(0);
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
