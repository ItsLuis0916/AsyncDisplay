package dev.luis.asyncDisplay.animation;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record TextEffect(Type type, long stepMillis, int width, String first, String second, long durationMillis,
                         String charset, String cursor, int gap) {

    public enum Type {
        TYPEWRITER,
        SCRAMBLE,
        MARQUEE,
        WAVE,
        RAINBOW,
        GRADIENT,
        COUNTER,
        BLINK;

        public boolean settles() {
            return this == TYPEWRITER || this == SCRAMBLE || this == COUNTER;
        }
    }

    public record Line(TextEffect effect, String body) {
    }

    private record Glyph(String text, String before) {
    }

    private static final String PREFIX = "<fx:";
    private static final String SPLIT = ":";
    private static final String HEX = "#";
    private static final Pattern NUMBER = Pattern.compile("\\d[\\d.,]*\\d|\\d");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    private static final float RAINBOW_SATURATION = 0.75F;

    private static volatile ConfigurationSection defaults;
    private static volatile double animateDistance = 32.0D;

    public static void configure(ConfigurationSection file) {
        defaults = file.getConfigurationSection("text-effects");
        animateDistance = Math.max(0.0D, file.getDouble("text-effects.animate-distance", 32.0D));
    }

    public static double animateDistance() {
        return animateDistance;
    }

    public static TextEffect read(ConfigurationSection section) {
        if (section == null) return null;
        Type type = type(section.getString("type"));
        if (type == null) return null;
        TextEffect base = defaults(type);
        return new TextEffect(type,
                Math.max(1L, section.getLong("step-millis", base.stepMillis())),
                Math.max(1, section.getInt("width", base.width())),
                color(section.getString("color"), base.first()),
                color(section.getString("second-color"), base.second()),
                Math.max(1L, section.getLong("duration-millis", base.durationMillis())),
                section.getString("charset", base.charset()),
                section.getString("cursor", base.cursor()),
                Math.max(0, section.getInt("gap", base.gap())));
    }

    public static TextEffect defaults(Type type) {
        ConfigurationSection root = defaults;
        String path = type.name().toLowerCase(Locale.ROOT) + ".";
        String first = fallbackFirst(type);
        String second = fallbackSecond(type);
        int width = type == Type.WAVE ? 12 : 24;
        long duration = type == Type.GRADIENT ? 3000L : 1600L;
        String charset = "#$%&*+=?@ABCDEFGHJKLMNPQRSTUVWXYZ0123456789";
        String cursor = type == Type.TYPEWRITER ? "▌" : "";
        return new TextEffect(type,
                Math.max(1L, root == null ? fallbackStep(type) : root.getLong(path + "step-millis", fallbackStep(type))),
                Math.max(1, root == null ? width : root.getInt(path + "width", width)),
                root == null ? first : color(root.getString(path + "color"), first),
                root == null ? second : color(root.getString(path + "second-color"), second),
                Math.max(1L, root == null ? duration : root.getLong(path + "duration-millis", duration)),
                root == null ? charset : root.getString(path + "charset", charset),
                root == null ? cursor : root.getString(path + "cursor", cursor),
                Math.max(0, root == null ? 4 : root.getInt(path + "gap", 4)));
    }

    private static long fallbackStep(Type type) {
        return switch (type) {
            case TYPEWRITER -> 45L;
            case SCRAMBLE -> 40L;
            case COUNTER -> 50L;
            case MARQUEE -> 160L;
            case WAVE, RAINBOW, GRADIENT -> 100L;
            case BLINK -> 500L;
        };
    }

    private static String fallbackFirst(Type type) {
        return switch (type) {
            case TYPEWRITER -> "#FFDF25";
            case GRADIENT -> "#00B0FF";
            default -> "#FFFFFF";
        };
    }

    private static String fallbackSecond(Type type) {
        return switch (type) {
            case GRADIENT -> "#B24BF3";
            case BLINK -> "#3A3A3A";
            default -> "#5A5A5A";
        };
    }

    private static Type type(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Type.valueOf(raw.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String color(String raw, String fallback) {
        return raw != null && COLOR.matcher(raw.trim()).matches() ? raw.trim() : fallback;
    }

    public static Line split(String line, TextEffect fallback) {
        if (line == null || !line.startsWith(PREFIX)) return new Line(fallback, line);
        int end = line.indexOf('>');
        if (end < 0) return new Line(fallback, line);
        String[] args = line.substring(PREFIX.length(), end).split(SPLIT);
        Type type = type(args[0]);
        String body = line.substring(end + 1);
        if (type == null) return new Line(fallback, body);
        TextEffect base = defaults(type);
        long step = base.stepMillis();
        int width = base.width();
        long duration = base.durationMillis();
        String first = base.first();
        String second = base.second();
        List<String> colors = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            String arg = args[i].trim();
            if (arg.startsWith(HEX) && COLOR.matcher(arg).matches()) {
                colors.add(arg);
                continue;
            }
            try {
                long value = Long.parseLong(arg);
                if (value <= 0L) continue;
                switch (type) {
                    case MARQUEE -> width = (int) Math.min(Integer.MAX_VALUE, value);
                    case COUNTER -> duration = value;
                    default -> step = value;
                }
            } catch (NumberFormatException ignored) {
                continue;
            }
        }
        if (!colors.isEmpty()) first = colors.get(0);
        if (colors.size() > 1) second = colors.get(1);
        return new Line(new TextEffect(type, step, width, first, second, duration, base.charset(), base.cursor(),
                base.gap()), body);
    }

    public long step(long elapsed) {
        return Math.max(0L, elapsed) / stepMillis;
    }

    public int length(String body) {
        return body == null ? 0 : glyphs(body).size();
    }

    public boolean settled(String body, long elapsed) {
        return settled(length(body), elapsed);
    }

    public boolean settled(int length, long elapsed) {
        if (!type.settles()) return false;
        if (type == Type.COUNTER) return elapsed >= durationMillis;
        return step(elapsed) >= length;
    }

    public String apply(String body, long elapsed) {
        if (body == null || body.isEmpty()) return body;
        long step = step(elapsed);
        long quantized = step * stepMillis;
        return switch (type) {
            case TYPEWRITER -> typewriter(body, (int) Math.min(Integer.MAX_VALUE, step));
            case SCRAMBLE -> scramble(body, step);
            case MARQUEE -> marquee(body, step);
            case WAVE -> wave(body, step);
            case RAINBOW -> rainbow(body, step);
            case GRADIENT -> gradient(body, quantized);
            case COUNTER -> counter(body, quantized);
            case BLINK -> step % 2L == 0L ? body : tint(body, second);
        };
    }

    static List<Glyph> glyphs(String body) {
        List<Glyph> glyphs = new ArrayList<>();
        StringBuilder tags = new StringBuilder();
        int i = 0;
        while (i < body.length()) {
            char c = body.charAt(i);
            if (c == '<') {
                int close = body.indexOf('>', i);
                int reopen = body.indexOf('<', i + 1);
                if (close > i && (reopen < 0 || reopen > close)) {
                    tags.append(body, i, close + 1);
                    i = close + 1;
                    continue;
                }
            }
            int next = c == '\\' && i + 1 < body.length() ? i + 1 + Character.charCount(body.codePointAt(i + 1))
                    : i + Character.charCount(body.codePointAt(i));
            glyphs.add(new Glyph(body.substring(i, next), tags.toString()));
            tags.setLength(0);
            i = next;
        }
        if (!tags.isEmpty()) glyphs.add(new Glyph("", tags.toString()));
        return glyphs;
    }

    private static int visible(List<Glyph> glyphs) {
        int count = 0;
        for (Glyph glyph : glyphs) if (!glyph.text().isEmpty()) count++;
        return count;
    }

    private String typewriter(String body, int shown) {
        List<Glyph> glyphs = glyphs(body);
        int total = visible(glyphs);
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (glyph.text().isEmpty()) continue;
            if (count++ >= shown) continue;
            out.append(glyph.text());
        }
        if (shown < total && !cursor.isEmpty()) out.append("<reset><").append(first).append('>').append(cursor);
        return out.toString();
    }

    private String scramble(String body, long step) {
        List<Glyph> glyphs = glyphs(body);
        StringBuilder out = new StringBuilder();
        int index = 0;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            String text = glyph.text();
            if (text.isEmpty()) continue;
            if (index >= step && !text.isBlank() && !charset.isEmpty()) {
                int pick = Math.floorMod((int) (step * 31L + index * 17L + (step / 2L) * index), charset.length());
                char glyphChar = charset.charAt(pick);
                text = glyphChar == '<' || glyphChar == '\\' ? "#" : String.valueOf(glyphChar);
            }
            out.append(text);
            index++;
        }
        return out.toString();
    }

    private String marquee(String body, long step) {
        List<Glyph> glyphs = new ArrayList<>();
        for (Glyph glyph : glyphs(body)) if (!glyph.text().isEmpty()) glyphs.add(glyph);
        if (glyphs.size() <= width) return body;
        List<String> history = new ArrayList<>(glyphs.size());
        StringBuilder seen = new StringBuilder();
        for (Glyph glyph : glyphs) {
            seen.append(glyph.before());
            history.add(seen.toString());
        }
        int cycle = glyphs.size() + gap;
        int offset = (int) Math.floorMod(step, (long) cycle);
        StringBuilder out = new StringBuilder();
        boolean fresh = true;
        for (int slot = 0; slot < width; slot++) {
            int at = (offset + slot) % cycle;
            if (at >= glyphs.size()) {
                out.append(' ');
                fresh = true;
                continue;
            }
            if (fresh) out.append("<reset>").append(history.get(at));
            else out.append(glyphs.get(at).before());
            out.append(glyphs.get(at).text());
            fresh = false;
        }
        return out.toString();
    }

    private String wave(String body, long step) {
        List<Glyph> glyphs = glyphs(body);
        int total = Math.max(1, visible(glyphs));
        int[] from = rgb(first);
        int[] to = rgb(second);
        StringBuilder out = new StringBuilder();
        int index = 0;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (glyph.text().isEmpty()) continue;
            double phase = (index - step) / (double) Math.max(width, Math.min(total, width * 2));
            double mix = (1.0D + Math.cos(2.0D * Math.PI * phase)) / 2.0D;
            out.append('<').append(hex(from, to, mix)).append('>').append(glyph.text());
            index++;
        }
        return out.toString();
    }

    private String gradient(String body, long elapsed) {
        long period = Math.max(stepMillis * 2L, durationMillis);
        double phase = Math.floorMod(elapsed, period) / (double) period;
        List<Glyph> glyphs = glyphs(body);
        int total = Math.max(1, visible(glyphs));
        int[] from = rgb(first);
        int[] to = rgb(second);
        StringBuilder out = new StringBuilder();
        int index = 0;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (glyph.text().isEmpty()) continue;
            double at = (index / (double) total + phase) % 1.0D;
            double mix = at < 0.5D ? at * 2.0D : (1.0D - at) * 2.0D;
            out.append('<').append(hex(from, to, mix)).append('>').append(glyph.text());
            index++;
        }
        return out.toString();
    }

    private String rainbow(String body, long step) {
        List<Glyph> glyphs = glyphs(body);
        int span = Math.max(width, visible(glyphs));
        StringBuilder out = new StringBuilder();
        int index = 0;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (glyph.text().isEmpty()) continue;
            float hue = (float) (((index - step) / (double) span) % 1.0D);
            int rgb = java.awt.Color.HSBtoRGB(hue < 0.0F ? hue + 1.0F : hue, RAINBOW_SATURATION, 1.0F);
            out.append(String.format(Locale.ROOT, "<#%06X>", rgb & 0xFFFFFF)).append(glyph.text());
            index++;
        }
        return out.toString();
    }

    private String tint(String body, String color) {
        StringBuilder out = new StringBuilder();
        for (Glyph glyph : glyphs(body)) {
            out.append(glyph.before());
            if (!glyph.text().isEmpty()) out.append('<').append(color).append('>').append(glyph.text());
        }
        return out.toString();
    }

    private String counter(String body, long elapsed) {
        double progress = Math.min(1.0D, Math.max(0.0D, elapsed / (double) durationMillis));
        double eased = Easing.EASE_OUT_CUBIC.clamped(progress);
        StringBuilder out = new StringBuilder();
        for (Glyph glyph : glyphs(body)) {
            out.append(glyph.before());
            out.append(glyph.text());
        }
        String flat = out.toString();
        StringBuilder result = new StringBuilder();
        int last = 0;
        int i = 0;
        while (i < flat.length()) {
            if (flat.charAt(i) == '<') {
                int close = flat.indexOf('>', i);
                if (close > i) {
                    i = close + 1;
                    continue;
                }
            }
            Matcher matcher = NUMBER.matcher(flat);
            matcher.region(i, flat.length());
            if (!matcher.lookingAt()) {
                i++;
                continue;
            }
            result.append(flat, last, i);
            result.append(count(matcher.group(), eased));
            i = matcher.end();
            last = i;
        }
        result.append(flat.substring(last));
        return result.toString();
    }

    static String count(String template, double progress) {
        StringBuilder digits = new StringBuilder();
        Matcher matcher = DIGIT.matcher(template);
        while (matcher.find()) digits.append(matcher.group());
        if (digits.length() > 18) return template;
        long target = Long.parseLong(digits.toString());
        long current = Math.round(target * Math.max(0.0D, Math.min(1.0D, progress)));
        String shown = Long.toString(current);
        int decimals = 0;
        int dot = template.lastIndexOf('.');
        if (dot >= 0 && template.length() - dot - 1 <= 2 && template.indexOf(',') < dot) {
            decimals = template.length() - dot - 1;
        }
        while (shown.length() <= decimals) shown = "0" + shown;
        StringBuilder out = new StringBuilder();
        int from = shown.length() - 1;
        for (int t = template.length() - 1; t >= 0 && from >= 0; t--) {
            char c = template.charAt(t);
            if (Character.isDigit(c)) out.append(shown.charAt(from--));
            else out.append(c);
        }
        while (from >= 0) out.append(shown.charAt(from--));
        String text = out.reverse().toString();
        while (!text.isEmpty() && !Character.isDigit(text.charAt(0))) text = text.substring(1);
        return text;
    }

    private static int[] rgb(String hex) {
        int value = Integer.parseInt(hex.substring(1), 16);
        return new int[]{value >> 16 & 0xFF, value >> 8 & 0xFF, value & 0xFF};
    }

    private static String hex(int[] from, int[] to, double mix) {
        int r = (int) Math.round(from[0] + (to[0] - from[0]) * mix);
        int g = (int) Math.round(from[1] + (to[1] - from[1]) * mix);
        int b = (int) Math.round(from[2] + (to[2] - from[2]) * mix);
        return String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b);
    }
}
