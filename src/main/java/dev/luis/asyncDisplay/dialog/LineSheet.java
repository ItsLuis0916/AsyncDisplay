package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.store.YamlPaths;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class LineSheet {

    private static final String NEWLINE = "\n";

    private LineSheet() {
    }

    public static List<String> read(Object value, String split) {
        List<String> lines = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object line : list) lines.add(line == null ? "" : String.valueOf(line));
            return lines;
        }
        if (value == null || String.valueOf(value).isEmpty()) return lines;
        String token = split == null || split.isEmpty() ? NEWLINE : split;
        for (String line : String.valueOf(value).split(Pattern.quote(token), -1)) lines.add(line);
        return lines;
    }

    public static boolean changed(Object stored, String split, Object opened) {
        return !read(stored, split).equals(opened);
    }

    public static int clamp(List<String> lines, int index) {
        return lines.isEmpty() ? 0 : Math.max(0, Math.min(lines.size() - 1, index));
    }

    public static void put(List<String> lines, int index, String text) {
        if (text == null) return;
        if (lines.isEmpty()) {
            if (!text.isEmpty()) lines.add(text);
            return;
        }
        lines.set(clamp(lines, index), text);
    }

    public static int add(List<String> lines, int index) {
        if (lines.isEmpty()) {
            lines.add("");
            return 0;
        }
        int at = clamp(lines, index) + 1;
        lines.add(at, "");
        return at;
    }

    public static int remove(List<String> lines, int index) {
        if (lines.isEmpty()) return 0;
        lines.remove(clamp(lines, index));
        return clamp(lines, index);
    }

    public static int move(List<String> lines, int index, int by) {
        if (lines.isEmpty()) return 0;
        int from = clamp(lines, index);
        int to = clamp(lines, from + by);
        if (to == from) return from;
        lines.add(to, lines.remove(from));
        return to;
    }

    public static String title(String label) {
        int end = label.indexOf(". ");
        return end < 0 ? label : label.substring(0, end);
    }

    public static int seed(ConfigurationSection target, String path, String from) {
        if (from.isEmpty() || !(target.getList(from) instanceof List<?> current) || current.isEmpty()) return 0;
        YamlPaths.set(target, path + ".0", new ArrayList<>(current));
        return 1;
    }
}
