package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.life.Effect;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Trigger;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReactionsPage {

    public record Section(String key, String label, List<String> triggers, String add) {
    }

    public record Item(int index, String name) {
    }

    private static final String NAMESPACE = "minecraft:";
    private static final Pattern COUNTDOWN = Pattern.compile("%countdown_[a-z0-9_-]+%");

    private ReactionsPage() {
    }

    public static List<Section> sections(ConfigurationSection layout) {
        List<Section> sections = new ArrayList<>();
        ConfigurationSection all = layout == null ? null : layout.getConfigurationSection("sections");
        if (all == null) return sections;
        for (String key : all.getKeys(false)) {
            ConfigurationSection section = all.getConfigurationSection(key);
            if (section == null) continue;
            List<String> triggers = section.getStringList("triggers");
            sections.add(new Section(key, section.getString("label", key), triggers,
                    section.getString("add", triggers.isEmpty() ? key : triggers.getFirst())));
        }
        return sections;
    }

    public static Map<Section, List<Item>> group(List<Section> sections, List<Map<?, ?>> reactions, Set<Integer> skip,
                                                 ConfigurationSection layout, Labels labels) {
        Map<Section, List<Item>> grouped = new LinkedHashMap<>();
        for (Section section : sections) grouped.put(section, new ArrayList<>());
        if (sections.isEmpty()) return grouped;
        for (int index = 0; index < reactions.size(); index++) {
            if (skip.contains(index)) continue;
            Map<?, ?> reaction = reactions.get(index);
            String trigger = upper(reaction.get("trigger"));
            Section home = sections.getLast();
            for (Section section : sections) {
                if (section.triggers().contains(trigger)) {
                    home = section;
                    break;
                }
            }
            grouped.get(home).add(new Item(index, name(reaction, layout, labels)));
        }
        return grouped;
    }

    public static boolean automatic(List<Map<?, ?>> reactions, boolean pages) {
        boolean clicks = pages;
        for (Map<?, ?> reaction : reactions) {
            Trigger trigger = Trigger.parse(reaction.get("trigger"));
            if (Effect.ACTIONBAR.name().equals(upper(reaction.get("effect")))) return false;
            if (trigger != null && trigger.click()) clicks = true;
        }
        return clicks;
    }

    public static Map<String, Object> actionbar(String text) {
        Map<String, Object> reaction = new LinkedHashMap<>();
        reaction.put("trigger", Trigger.LOOK.name());
        reaction.put("effect", Effect.ACTIONBAR.name());
        reaction.put("value", text);
        return reaction;
    }

    public static Section of(List<Section> sections, String trigger) {
        for (Section section : sections) {
            if (section.triggers().contains(trigger) || section.add().equals(trigger)) return section;
        }
        return null;
    }

    public static String name(Map<?, ?> reaction, ConfigurationSection layout, Labels labels) {
        String effect = upper(reaction.get("effect"));
        String word = Matcher.quoteReplacement(layout.getString("countdown", "countdown"));
        String value = COUNTDOWN.matcher(Reaction.value(reaction.get("value"))).replaceAll(word);
        int length = layout.getInt("value-length", 24);
        String pattern = layout.getString("names." + effect, effect);
        if (value.isBlank() && layout.contains("names." + effect + "-EMPTY")) {
            pattern = layout.getString("names." + effect + "-EMPTY", pattern);
        }
        String text = Messages.fill(pattern,
                "value", ObjectList.shorten(firstLine(value), length),
                "text", ObjectList.shorten(firstLine(COUNTDOWN.matcher(Reaction.value(reaction.get("text")))
                        .replaceAll(word)), length),
                "color", color(reaction.get("color")),
                "scale", percent(reaction.get("scale"), layout.getString("percent", "{n}%")),
                "sound", sound(value),
                "emote", Emote.parse(value) == null ? Labels.readable(value) : labels.emote(Emote.parse(value)));
        String trimmed = text.replaceAll("[\\s:/]+$", "");
        return layout.getString("prefixes." + upper(reaction.get("trigger")), "") + trimmed;
    }

    static String firstLine(String value) {
        String first = value.split(Reaction.NEWLINE, 2)[0].split("\n", 2)[0];
        return TextFormat.plain(first).trim();
    }

    static String sound(String value) {
        String key = value.trim().split("\\s+", 2)[0];
        if (key.startsWith(NAMESPACE)) key = key.substring(NAMESPACE.length());
        int dot = key.lastIndexOf('.');
        return Labels.readable(dot < 0 ? key : key.substring(dot + 1)).toLowerCase(Locale.ROOT);
    }

    private static String color(Object raw) {
        if (raw == null) return "";
        String color = String.valueOf(raw).trim();
        return color.startsWith("#") ? color.toUpperCase(Locale.ROOT) : Labels.readable(color).toLowerCase(Locale.ROOT);
    }

    private static String percent(Object raw, String pattern) {
        return raw instanceof Number number
                ? Messages.fill(pattern, "n", String.valueOf(Math.round(number.doubleValue() * 100.0D))) : "";
    }

    private static String upper(Object raw) {
        return raw == null ? "" : String.valueOf(raw).trim().toUpperCase(Locale.ROOT).replace('-', '_');
    }
}
