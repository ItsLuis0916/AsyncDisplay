package dev.luis.asyncDisplay.dialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SoundPicker {

    public record Group(String key, String label, String about, List<String> sounds) {
    }

    private SoundPicker() {
    }

    public static List<Group> groups(List<Map<?, ?>> spec) {
        List<Group> groups = new ArrayList<>();
        for (Map<?, ?> group : spec) {
            List<String> sounds = new ArrayList<>();
            if (group.get("sounds") instanceof List<?> keys) {
                for (Object key : keys) sounds.add(String.valueOf(key).toLowerCase(Locale.ROOT));
            }
            if (sounds.isEmpty()) continue;
            groups.add(new Group(String.valueOf(group.get("key")), String.valueOf(group.get("label")),
                    String.valueOf(group.get("about")), List.copyOf(sounds)));
        }
        return groups;
    }

    public static String name(String key) {
        String[] parts = key.substring(key.indexOf(':') + 1).split("\\.");
        StringBuilder text = new StringBuilder();
        for (int i = parts.length > 1 ? 1 : 0; i < parts.length; i++) {
            if (text.length() > 0) text.append(' ');
            text.append(parts[i].replace('_', ' '));
        }
        return text.isEmpty() ? key : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    public static String key(String typed) {
        String first = typed == null ? "" : typed.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        return first.startsWith("minecraft:") ? first.substring("minecraft:".length()) : first;
    }

    public static String with(String typed, String key) {
        String[] parts = typed == null ? new String[0] : typed.trim().split("\\s+");
        boolean silent = parts.length == 0 || parts[0].isEmpty() || parts[0].equalsIgnoreCase("none")
                || parts[0].equalsIgnoreCase("off") || parts[0].equalsIgnoreCase("false");
        if (silent || parts.length == 1) return key;
        return key + " " + String.join(" ", List.of(parts).subList(1, parts.length));
    }
}
