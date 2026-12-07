package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SpawnNpc {

    public record Plan(String npc, String hologram, String npcYaml, String hologramYaml) {
    }

    public static final String MESSAGE = "{message}";
    public static final String ACTION = "action";
    public static final String HINT = "hint";
    private static final Pattern TAGS = Pattern.compile("<[^>]*>");
    private static final Pattern KEY = Pattern.compile("\\{([A-Za-z0-9]+)}");

    private SpawnNpc() {
    }

    public static Plan build(ConfigurationSection template, Map<String, String> given, List<String> message,
                             boolean command, Position at) {
        return build(template, given, message, command, at, Set.of());
    }

    public static Plan build(ConfigurationSection template, Map<String, String> given, List<String> message,
                             boolean command, Position at, Set<String> hidden) {
        Map<String, String> values = new LinkedHashMap<>(given);
        String name = values.getOrDefault("name", "");
        values.put("NAME", name.toUpperCase(Locale.ROOT));
        values.replaceAll((key, value) -> fill(value, values));
        values.put("npc", fill(template.getString("names.npc", ""), values));
        values.put("hologram", fill(template.getString("names.hologram", ""), values));
        values.put(ACTION, fill(template.getString(command ? "action.command" : "action.message", ""), values));
        values.put(HINT, fill(template.getString(HINT, ""), values));

        List<Object> reactions = new ArrayList<>(template.getMapList("npc.reactions"));
        reactions.addAll(template.getMapList(command ? "click.command" : "click.message"));
        reactions.addAll(template.getMapList("click.sound"));

        YamlConfiguration npc = section(template.getConfigurationSection("npc"), values, message);
        npc.set("reactions", expand(reactions, values, message));
        npc.set("id", UUID.randomUUID().toString());
        at.write(npc);

        YamlConfiguration hologram = section(template.getConfigurationSection("hologram"), values, message);
        if (template.isList("hologram.text")) {
            hologram.set("text", expand(rows(template.getStringList("hologram.text"), hidden), values, message));
        }
        hologram.set("id", UUID.randomUUID().toString());
        new Position(at.world(), at.x(), at.y() + template.getDouble("hologram-offset", 0.0D), at.z(), at.yaw(),
                0.0F).write(hologram);
        return new Plan(values.get("npc"), values.get("hologram"), npc.saveToString(), hologram.saveToString());
    }

    public static List<String> rows(List<String> rows, Set<String> hidden) {
        List<String> kept = new ArrayList<>();
        for (String row : rows) {
            if (hidden.stream().noneMatch(key -> row.contains("{" + key + "}"))) {
                kept.add(row);
                continue;
            }
            if (!kept.isEmpty() && blank(kept.get(kept.size() - 1))) kept.remove(kept.size() - 1);
        }
        while (!kept.isEmpty() && blank(kept.get(kept.size() - 1))) kept.remove(kept.size() - 1);
        return kept;
    }

    private static boolean blank(String row) {
        return TAGS.matcher(row).replaceAll("").isBlank();
    }

    private static YamlConfiguration section(ConfigurationSection source, Map<String, String> values,
                                             List<String> message) {
        YamlConfiguration out = new YamlConfiguration();
        if (source == null) return out;
        for (String key : source.getKeys(false)) {
            if (key.equals("reactions")) continue;
            out.set(key, expand(plain(source.get(key)), values, message));
        }
        return out;
    }

    private static Object plain(Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (String key : section.getKeys(false)) map.put(key, plain(section.get(key)));
            return map;
        }
        return value;
    }

    static Object expand(Object value, Map<String, String> values, List<String> message) {
        if (value instanceof String text) return fill(text, values);
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            map.forEach((key, child) -> out.put(String.valueOf(key), expand(plain(child), values, message)));
            return out;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object child : list) {
                if (MESSAGE.equals(child)) out.addAll(message);
                else out.add(expand(plain(child), values, message));
            }
            return out;
        }
        return value;
    }

    static String fill(String text, Map<String, String> values) {
        Matcher matcher = KEY.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String replacement = values.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement == null ? matcher.group() : replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
