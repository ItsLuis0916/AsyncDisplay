package dev.luis.asyncDisplay.animation;

import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record TextEffect(Type type, long stepMillis, int width, String first, String second, long durationMillis,
                         String charset, String cursor, int gap, long updateMillis, int colorSteps) {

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

    record Glyph(String text, String before) {
    }

    private static final String PREFIX = "<fx:";
    private static final String SPLIT = ":";
    private static final String HEX = "#";
    private static final Pattern NUMBER = Pattern.compile("\\d[\\d.,]*\\d|\\d");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Pattern TOKEN = Pattern.compile("%[^%\\s<>]+%");

    private static final float RAINBOW_SATURATION = 0.75F;
    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

    private static volatile ConfigurationSection defaults;
    private static volatile double animateDistance = 32.0D;
    private static volatile double viewCos = Math.cos(Math.toRadians(75.0D));
    private static volatile double viewNear = 6.0D;

    public static void configure(ConfigurationSection file) {
        defaults = file.getConfigurationSection("text-effects");
        animateDistance = Math.max(0.0D, file.getDouble("text-effects.animate-distance", 32.0D));
        double cone = file.getDouble("text-effects.view-cone-degrees", 75.0D);
        viewCos = cone <= 0.0D || cone >= 180.0D ? -2.0D : Math.cos(Math.toRadians(cone));
        viewNear = Math.max(0.0D, file.getDouble("text-effects.view-always-within", 6.0D));
    }

    public static double animateDistance() {
        return animateDistance;
    }

    public static double viewCos() {
        return viewCos;
    }

    public static double viewNear() {
        return viewNear;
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
                Math.max(0, section.getInt("gap", base.gap())),
                Math.max(0L, section.getLong("update-millis", base.updateMillis())),
                Math.max(0, section.getInt("color-steps", base.colorSteps())));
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
                Math.max(0, root == null ? 4 : root.getInt(path + "gap", 4)),
                Math.max(0L, root == null ? fallbackUpdate(type) : root.getLong(path + "update-millis", fallbackUpdate(type))),
                Math.max(0, root == null ? fallbackSteps(type) : root.getInt(path + "color-steps", fallbackSteps(type))));
    }

    private static int fallbackSteps(Type type) {
        return switch (type) {
            case WAVE -> 12;
            case RAINBOW -> 16;
            case GRADIENT -> 8;
            default -> 0;
        };
    }

    private static long fallbackUpdate(Type type) {
        return switch (type) {
            case WAVE, RAINBOW, GRADIENT -> 200L;
            default -> 0L;
        };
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

    public static boolean inline(String line) {
        return line != null && line.startsWith(PREFIX);
    }

    public static String bodies(String raw) {
        return raw == null || !raw.contains(PREFIX) ? raw : bodies(List.of(raw.split("\n", -1)));
    }

    public static String bodies(List<String> lines) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) out.append('\n');
            String body = split(lines.get(i), null).body();
            if (body != null) out.append(body);
        }
        return out.toString();
    }

    public static boolean moves(String raw, TextEffect fallback) {
        if (raw == null) return false;
        for (String line : raw.split("\n", -1)) {
            if (split(line, fallback).effect() != null) return true;
        }
        return false;
    }

    public static String animate(String raw, TextEffect fallback, long elapsed, boolean live) {
        if (raw == null) return "";
        String[] lines = raw.split("\n", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) out.append('\n');
            Line line = split(lines[i], fallback);
            if (line.body() == null) continue;
            if (line.effect() == null) {
                out.append(line.body());
                continue;
            }
            String body = TextFormat.mini(line.body());
            out.append(!live || line.effect().settled(body, elapsed) ? body : line.effect().apply(body, elapsed));
        }
        return out.toString();
    }

    public static Line split(String line, TextEffect fallback) {
        if (line == null || !line.startsWith(PREFIX)) return new Line(fallback, line);
        int end = line.indexOf('>');
        if (end < 0) return new Line(fallback, line);
        String[] args = line.substring(PREFIX.length(), end).split(SPLIT, -1);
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
                base.gap(), base.updateMillis(), base.colorSteps()), body);
    }

    public long step(long elapsed) {
        return Math.max(0L, elapsed) / stepMillis;
    }

    public long interval() {
        boolean flowing = type == Type.WAVE || type == Type.RAINBOW || type == Type.GRADIENT;
        if (flowing && updateMillis > 0L) return updateMillis;
        return Math.max(stepMillis, updateMillis);
    }

    public long frame(long elapsed) {
        return Math.max(0L, elapsed) / interval();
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
        return apply(glyphs(body), body, elapsed);
    }

    String apply(List<Glyph> glyphs, String body, long elapsed) {
        if (body == null || body.isEmpty()) return body;
        long step = step(elapsed);
        long quantized = step * stepMillis;
        double shift = Math.max(0L, elapsed) / (double) stepMillis;
        return switch (type) {
            case TYPEWRITER -> typewriter(glyphs, (int) Math.min(Integer.MAX_VALUE, step));
            case SCRAMBLE -> scramble(glyphs, step);
            case MARQUEE -> marquee(glyphs, body, step);
            case WAVE -> wave(glyphs, shift);
            case RAINBOW -> rainbow(glyphs, shift);
            case GRADIENT -> gradient(glyphs, Math.max(0L, elapsed));
            case COUNTER -> counter(glyphs, quantized);
            case BLINK -> step % 2L == 0L ? body : tint(glyphs, second);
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
            if (c == '%') {
                Matcher token = TOKEN.matcher(body).region(i, body.length());
                if (token.lookingAt()) {
                    glyphs.add(new Glyph(token.group(), tags.toString()));
                    tags.setLength(0);
                    i = token.end();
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

    static int visible(List<Glyph> glyphs) {
        int count = 0;
        for (Glyph glyph : glyphs) if (!glyph.text().isEmpty()) count++;
        return count;
    }

    private String typewriter(List<Glyph> glyphs, int shown) {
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

    private String scramble(List<Glyph> glyphs, long step) {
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

    private String marquee(List<Glyph> all, String body, long step) {
        List<Glyph> glyphs = new ArrayList<>(all.size());
        for (Glyph glyph : all) if (!glyph.text().isEmpty()) glyphs.add(glyph);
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

    private String wave(List<Glyph> glyphs, double step) {
        int total = Math.max(1, visible(glyphs));
        int from = rgb(first);
        int to = rgb(second);
        StringBuilder out = new StringBuilder(glyphs.size() * 10);
        int index = 0;
        int last = -1;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (glyph.text().isEmpty()) continue;
            double phase = (index - step) / (double) Math.max(width, Math.min(total, width * 2));
            double mix = (1.0D + Math.cos(2.0D * Math.PI * phase)) / 2.0D;
            last = paint(out, glyph, mix(from, to, steps(mix)), last);
            index++;
        }
        return out.toString();
    }

    private String gradient(List<Glyph> glyphs, long elapsed) {
        long period = Math.max(stepMillis * 2L, durationMillis);
        double phase = Math.floorMod(elapsed, period) / (double) period;
        int total = Math.max(1, visible(glyphs));
        int from = rgb(first);
        int to = rgb(second);
        StringBuilder out = new StringBuilder(glyphs.size() * 10);
        int index = 0;
        int last = -1;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (glyph.text().isEmpty()) continue;
            double at = (index / (double) total + phase) % 1.0D;
            double mix = at < 0.5D ? at * 2.0D : (1.0D - at) * 2.0D;
            last = paint(out, glyph, mix(from, to, steps(mix)), last);
            index++;
        }
        return out.toString();
    }

    private String rainbow(List<Glyph> glyphs, double step) {
        int span = Math.max(width, visible(glyphs));
        StringBuilder out = new StringBuilder(glyphs.size() * 10);
        int index = 0;
        int last = -1;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (glyph.text().isEmpty()) continue;
            double turn = ((index - step) / span) % 1.0D;
            float hue = (float) steps(turn < 0.0D ? turn + 1.0D : turn);
            last = paint(out, glyph, java.awt.Color.HSBtoRGB(hue, RAINBOW_SATURATION, 1.0F) & 0xFFFFFF, last);
            index++;
        }
        return out.toString();
    }

    private String tint(List<Glyph> glyphs, String color) {
        int rgb = rgb(color);
        StringBuilder out = new StringBuilder(glyphs.size() * 10);
        int last = -1;
        for (Glyph glyph : glyphs) {
            out.append(glyph.before());
            if (!glyph.text().isEmpty()) last = paint(out, glyph, rgb, last);
        }
        return out.toString();
    }

    private double steps(double value) {
        if (colorSteps <= 1) return value;
        return Math.round(value * colorSteps) / (double) colorSteps;
    }

    private static int paint(StringBuilder out, Glyph glyph, int rgb, int last) {
        if (rgb != last || !glyph.before().isEmpty()) {
            out.append('<');
            hex(out, rgb);
            out.append('>');
        }
        out.append(glyph.text());
        return rgb;
    }

    private String counter(List<Glyph> glyphs, long elapsed) {
        double progress = Math.min(1.0D, Math.max(0.0D, elapsed / (double) durationMillis));
        double eased = Easing.EASE_OUT_CUBIC.clamped(progress);
        StringBuilder out = new StringBuilder();
        for (Glyph glyph : glyphs) {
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
            if (flat.charAt(i) == '%') {
                Matcher token = TOKEN.matcher(flat).region(i, flat.length());
                if (token.lookingAt()) {
                    i = token.end();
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

    private static int rgb(String hex) {
        return Integer.parseInt(hex.substring(1), 16);
    }

    private static int mix(int from, int to, double mix) {
        int r = (int) Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * mix);
        int g = (int) Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * mix);
        int b = (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * mix);
        return r << 16 | g << 8 | b;
    }

    static void hex(StringBuilder out, int rgb) {
        out.append('#');
        for (int shift = 20; shift >= 0; shift -= 4) out.append(HEX_DIGITS[rgb >> shift & 0xF]);
    }
}
