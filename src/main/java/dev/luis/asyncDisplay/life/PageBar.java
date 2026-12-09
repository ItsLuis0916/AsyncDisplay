package dev.luis.asyncDisplay.life;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class PageBar {

    public static final String TOKEN = "{page-bar}";
    public static final String KEY = "page-bar";
    public static final String SYMBOLS = "page-bar-symbols";
    public static final String ICON = "icon";
    public static final String COLOR = "color";

    public enum Zone {
        NONE,
        PREVIOUS,
        NEXT
    }

    public record Style(String previous, String next, String icon, String idle, String color, String arrows,
                        int symbols, double dead, String bedrockPrevious, String bedrockNext) {

        static final Style DEFAULT = new Style("◀", "▶", "●", "#808080", "#FFFFFF", "#C8C8C8", 5, 0.25D, "<", ">");

        static Style read(ConfigurationSection file) {
            String root = "life.page-bar.";
            return new Style(
                    text(file, root + "previous", DEFAULT.previous),
                    text(file, root + "next", DEFAULT.next),
                    text(file, root + "icon", DEFAULT.icon),
                    PageBar.color(file.getString(root + "idle-color"), DEFAULT.idle),
                    PageBar.color(file.getString(root + "color"), DEFAULT.color),
                    PageBar.color(file.getString(root + "arrow-color"), DEFAULT.arrows),
                    Math.max(1, Math.min(MAX_SYMBOLS, file.getInt(root + "symbols", DEFAULT.symbols))),
                    Math.max(0.0D, Math.min(0.9D, file.getDouble(root + "dead-zone", DEFAULT.dead))),
                    text(file, root + "bedrock.previous", DEFAULT.bedrockPrevious),
                    text(file, root + "bedrock.next", DEFAULT.bedrockNext));
        }

        private static String text(ConfigurationSection file, String path, String fallback) {
            String value = file.getString(path);
            return value == null || value.isBlank() ? fallback : value.trim();
        }
    }

    private static final int MAX_SYMBOLS = 15;
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final int VARIATION_FIRST = 0xFE00;
    private static final int VARIATION_LAST = 0xFE0F;
    private static volatile Style style = Style.DEFAULT;

    public static final long MIN_FLIP_MILLIS = 100L;
    private static final float QUARTER = 90.0F;
    private static final long TICK_MILLIS = 50L;

    private PageBar() {
    }

    public static void configure(ConfigurationSection file) {
        style = file == null ? Style.DEFAULT : Style.read(file);
    }

    public static Style style() {
        return style;
    }

    public static int symbols(Object raw) {
        if (raw instanceof Number number) return Math.max(1, Math.min(MAX_SYMBOLS, number.intValue()));
        return style.symbols();
    }

    public static String color(String raw, String fallback) {
        if (raw == null) return fallback;
        String trimmed = raw.trim();
        if (HEX.matcher(trimmed).matches()) return trimmed.toUpperCase(Locale.ROOT);
        NamedTextColor named = NamedTextColor.NAMES.value(trimmed.toLowerCase(Locale.ROOT));
        return named == null ? fallback : named.asHexString().toUpperCase(Locale.ROOT);
    }

    public static String symbol(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String trimmed = raw.trim();
        int end = Character.charCount(trimmed.codePointAt(0));
        while (end < trimmed.length()) {
            int next = trimmed.codePointAt(end);
            if (next < VARIATION_FIRST || next > VARIATION_LAST) break;
            end += Character.charCount(next);
        }
        return trimmed.substring(0, end);
    }

    public static int[] window(int current, int total, int symbols) {
        int count = Math.max(0, Math.min(symbols, total));
        int[] out = new int[count];
        int before = (count - 1) / 2;
        for (int i = 0; i < count; i++) out[i] = Math.floorMod(current - before + i, total);
        return out;
    }

    public static String render(int current, List<String> icons, List<String> colors, int symbols, boolean bedrock) {
        int total = icons.size();
        if (total == 0) return "";
        Style s = style;
        StringBuilder out = new StringBuilder();
        String previous = bedrock ? s.bedrockPrevious() : s.previous();
        String next = bedrock ? s.bedrockNext() : s.next();
        out.append(paint(s.arrows(), escape(previous))).append("  ");
        int[] shown = window(current, total, symbols);
        for (int i = 0; i < shown.length; i++) {
            if (i > 0) out.append(' ');
            int page = shown[i];
            boolean here = page == Math.floorMod(current, total);
            String glyph = bedrock ? String.valueOf(page + 1) : escape(icons.get(page));
            out.append(paint(here ? colors.get(page) : s.idle(), glyph));
        }
        out.append("  ").append(paint(s.arrows(), escape(next)));
        return out.toString();
    }

    public static Zone zone(double across, double fromTop, int barRow, int rows, double dead) {
        if (Double.isNaN(across) || Double.isNaN(fromTop) || barRow < 0 || rows <= 0 || barRow >= rows) return Zone.NONE;
        double height = 1.0D / rows;
        if (fromTop < barRow * height || fromTop > (barRow + 1) * height) return Zone.NONE;
        if (Math.abs(across) <= dead) return Zone.NONE;
        return across < 0.0D ? Zone.PREVIOUS : Zone.NEXT;
    }

    public static float flipSpin(int sign, boolean entering) {
        return (entering ? sign : -sign) * QUARTER;
    }

    public static int legTicks(long totalMillis) {
        return (int) Math.max(1L, Math.round(totalMillis / 2.0D / TICK_MILLIS));
    }

    public static int row(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(TOKEN)) return i;
        }
        return -1;
    }

    private static String paint(String color, String text) {
        return "<" + color + ">" + text + "</" + color + ">";
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("<", "\\<");
    }
}
