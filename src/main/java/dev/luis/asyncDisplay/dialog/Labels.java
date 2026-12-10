package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.npc.Emote;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.ArrayList;
import java.util.Locale;

public record Labels(ConfigurationSection messages) {

    private static final String NAMESPACE = "minecraft:";

    public String option(String field, String value) {
        String id = value.equals("-") ? "keep" : value.toLowerCase(Locale.ROOT).replace('_', '-');
        String own = messages.getString("dialog.option." + field.replace('.', '-') + "." + id);
        if (own != null) return own;
        String common = messages.getString("dialog.option.common." + id);
        return common != null ? common : readable(value);
    }

    public static List<String> kept(List<String> options, String current) {
        List<String> values = new ArrayList<>(options);
        if (current.isEmpty()) return values;
        for (int i = 0; i < values.size(); i++) {
            if (entityId(values.get(i)).equals(entityId(current))) {
                values.set(i, current);
                return values;
            }
        }
        values.add(current);
        return values;
    }

    public String emote(Emote emote) {
        return messages.getString("dialog.emote." + emote.key(), emote.title());
    }

    public String state(String key, String value, String mainWorld, int length) {
        return switch (key) {
            case "world" -> world(value, mainWorld, length);
            case "item", "block", "key" -> readable(value.split("[\\[{]", 2)[0]);
            case "value" -> Emote.parse(value) == null ? value : emote(Emote.parse(value));
            default -> option(key, value);
        };
    }

    public String world(String name, String main, int max) {
        for (String dimension : List.of("nether", "the_end")) {
            String suffix = "_" + dimension;
            if (!name.endsWith(suffix)) continue;
            String label = messages.getString("dialog.world." + dimension, readable(dimension));
            String base = name.substring(0, name.length() - suffix.length());
            return base.equals(main) ? label : cut(base, max - label.length() - 1) + " " + label;
        }
        return cut(name, max);
    }

    private static String cut(String text, int max) {
        int keep = Math.max(3, max);
        return text.length() <= keep ? text : text.substring(0, keep - 1) + "…";
    }

    public static String readable(String id) {
        String words = shortId(id).replace('_', ' ').replace('.', ' ').replace('-', ' ')
                .trim().toLowerCase(Locale.ROOT);
        return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    public static String shortId(String id) {
        return id.startsWith(NAMESPACE) ? id.substring(NAMESPACE.length()) : id;
    }

    public static String fullId(String input) {
        String id = input.trim();
        int cut = id.length();
        for (char mark : new char[]{'[', '{'}) {
            int at = id.indexOf(mark);
            if (at >= 0) cut = Math.min(cut, at);
        }
        String name = id.substring(0, cut).trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        String rest = id.substring(cut);
        return name.isEmpty() || name.contains(":") ? name + rest : NAMESPACE + name + rest;
    }

    public static String entityId(String input) {
        return fullId(input.trim().toLowerCase(Locale.ROOT).replace(' ', '_'));
    }
}
