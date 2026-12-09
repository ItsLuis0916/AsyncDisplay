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
    public static final String TITLE = "title";
    public static final String BUTTON = "page-bar-button";

    public record Buttons(double size, double gap, double below, String color, String hover, double hoverScale,
                          long hoverMillis, double pressScale, long pressMillis, long cooldownMillis, double padding,
                          double reach, String hoverSound, String clickSound, String separator,
                          String separatorColor) {

        static final Buttons DEFAULT = new Buttons(2.0D, 0.25D, 0.5D, "#C8C8C8", "#FFF874", 1.15D, 120L, 0.8D, 100L,
                900L, 1.4D, 8.0D, "minecraft:block.note_block.hat 0.3 1.8", "minecraft:ui.button.click 0.4 1.0",
                "|", "#555555");

        static Buttons read(ConfigurationSection file, String root) {
            return read(file, root, DEFAULT);
        }

        public static Buttons read(ConfigurationSection file, String root, Buttons fallback) {
            return new Buttons(
                    range(file, root + "size", fallback.size, 0.2D, 6.0D),
                    range(file, root + "gap", fallback.gap, 0.0D, 4.0D),
                    range(file, root + "below", fallback.below, 0.0D, 4.0D),
                    PageBar.color(file.getString(root + "color"), fallback.color),
                    PageBar.color(file.getString(root + "hover-color"), fallback.hover),
                    range(file, root + "hover-scale", fallback.hoverScale, 0.5D, 3.0D),
                    (long) range(file, root + "hover-millis", fallback.hoverMillis, 0.0D, 2000.0D),
                    range(file, root + "press-scale", fallback.pressScale, 0.3D, 1.0D),
                    (long) range(file, root + "press-millis", fallback.pressMillis, 0.0D, 2000.0D),
                    (long) range(file, root + "cooldown-millis", fallback.cooldownMillis, 0.0D, 10000.0D),
                    range(file, root + "hit-padding", fallback.padding, 1.0D, 4.0D),
                    range(file, root + "reach", fallback.reach, 1.0D, 32.0D),
                    sound(file.getString(root + "sounds.hover", fallback.hoverSound)),
                    sound(file.getString(root + "sounds.click", fallback.clickSound)),
                    file.getString(root + "separator", fallback.separator),
                    PageBar.color(file.getString(root + "separator-color"), fallback.separatorColor));
        }

        private static double range(ConfigurationSection file, String path, double fallback, double min, double max) {
            double value = file.getDouble(path, fallback);
            return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
        }

        private static String sound(String raw) {
            String value = raw == null ? "" : raw.trim();
            return value.equalsIgnoreCase("none") || value.equalsIgnoreCase("off") ? "" : value;
        }
    }

    public record Style(String previous, String next, String icon, String idle, String color, int symbols,
                        String bedrockPrevious, String bedrockNext, Buttons buttons) {

        static final Style DEFAULT = new Style("◀", "▶", "●", "#808080", "#FFFFFF", 5, "<", ">", Buttons.DEFAULT);

        static Style read(ConfigurationSection file) {
            String root = "life.page-bar.";
            return new Style(
                    text(file, root + "previous", DEFAULT.previous),
                    text(file, root + "next", DEFAULT.next),
                    text(file, root + "icon", DEFAULT.icon),
                    PageBar.color(file.getString(root + "idle-color"), DEFAULT.idle),
                    PageBar.color(file.getString(root + "color"), DEFAULT.color),
                    Math.max(1, Math.min(MAX_SYMBOLS, file.getInt(root + "symbols", DEFAULT.symbols))),
                    text(file, root + "bedrock.previous", DEFAULT.bedrockPrevious),
                    text(file, root + "bedrock.next", DEFAULT.bedrockNext),
                    Buttons.read(file, root + "button."));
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
        return render(current, icons, colors, symbols, bedrock, style.buttons().color());
    }

    public static String render(int current, List<String> icons, List<String> colors, int symbols, boolean bedrock,
                                String arrows) {
        int total = icons.size();
        if (total == 0) return "";
        Style s = style;
        StringBuilder out = new StringBuilder();
        if (bedrock) out.append(paint(arrows, escape(s.bedrockPrevious()))).append("  ");
        int[] shown = window(current, total, symbols);
        for (int i = 0; i < shown.length; i++) {
            if (i > 0) out.append(' ');
            int page = shown[i];
            boolean here = page == Math.floorMod(current, total);
            String glyph = bedrock ? String.valueOf(page + 1) : escape(icons.get(page));
            out.append(paint(here ? colors.get(page) : s.idle(), glyph));
        }
        if (bedrock) out.append("  ").append(paint(arrows, escape(s.bedrockNext())));
        return out.toString();
    }

    public static String button(String symbol, String color) {
        return paint(color, escape(symbol));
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
