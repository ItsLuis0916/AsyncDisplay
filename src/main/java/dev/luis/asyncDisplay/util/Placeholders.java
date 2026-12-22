package dev.luis.asyncDisplay.util;

import dev.luis.asyncDisplay.render.Perf;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.UnaryOperator;

public final class Placeholders {

    private static final String PLAYER = "%player%";
    private static final Pattern TOKEN = Pattern.compile("%([^%\\s]+)%");
    private static final Pattern PAPI = Pattern.compile("%[^%\\s_]+_[^%]*%");
    private static volatile boolean available;
    private static volatile Pattern shared;
    private static volatile String standIn = "xxxxxxxx";

    private Placeholders() {
    }

    public static void detect() {
        available = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    public static void shared(List<String> globs) {
        List<String> alternatives = new ArrayList<>();
        for (String glob : globs) {
            if (glob == null || glob.isBlank()) continue;
            String[] parts = glob.trim().toLowerCase(Locale.ROOT).split("\\*", -1);
            StringBuilder one = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) one.append(".*");
                one.append(Pattern.quote(parts[i]));
            }
            alternatives.add(one.toString());
        }
        shared = alternatives.isEmpty() ? null : Pattern.compile(String.join("|", alternatives));
    }

    public static void measureAs(int glyphs) {
        standIn = Matcher.quoteReplacement("x".repeat(Math.max(0, glyphs)));
    }

    public static String measured(String raw) {
        return raw == null || raw.indexOf('%') < 0 ? raw : TOKEN.matcher(raw).replaceAll(standIn);
    }

    public static boolean shares(String raw) {
        return available && !Conditions.marked(raw) && sharesToken(raw);
    }

    public static boolean sharesToken(String raw) {
        Pattern pattern = shared;
        if (pattern == null || raw == null) return false;
        Matcher token = TOKEN.matcher(raw);
        while (token.find()) {
            if (pattern.matcher(token.group(1).toLowerCase(Locale.ROOT)).matches()) return true;
        }
        return false;
    }

    public static String applyShared(Player viewer, String raw) {
        return available ? substitute(raw, token -> TextFormat.placed(raw, resolve(viewer, token))) : raw;
    }

    public static String substitute(String raw, UnaryOperator<String> resolver) {
        Pattern pattern = shared;
        if (pattern == null || raw == null) return raw;
        Matcher token = TOKEN.matcher(raw);
        StringBuilder out = new StringBuilder(raw.length());
        while (token.find()) {
            String value = pattern.matcher(token.group(1).toLowerCase(Locale.ROOT)).matches()
                    ? resolver.apply(token.group()) : token.group();
            token.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        token.appendTail(out);
        return out.toString();
    }

    private static String resolve(Player viewer, String token) {
        Perf.placeholder();
        return set(viewer, token);
    }

    public static String offline(OfflinePlayer owner, String token) {
        if (!available) return null;
        try {
            return PlaceholderAPI.setPlaceholders(owner, token);
        } catch (RuntimeException | LinkageError exception) {
            return null;
        }
    }

    private static String set(Player viewer, String text) {
        try {
            return PlaceholderAPI.setPlaceholders(viewer, text);
        } catch (RuntimeException | LinkageError exception) {
            return text;
        }
    }

    public static boolean has(String raw) {
        if (raw == null) return false;
        if (raw.contains(PLAYER) || Conditions.marked(raw) || Countdowns.marked(raw)) return true;
        if (!available) return false;
        int first = raw.indexOf('%');
        return first >= 0 && raw.indexOf('%', first + 1) > first;
    }

    public static String apply(Player viewer, String raw) {
        if (raw == null || raw.isEmpty()) return "";
        Perf.placeholder();
        String value = Countdowns.fill(Conditions.filter(viewer, raw).replace(PLAYER, viewer.getName()),
                token -> available ? set(viewer, token) : null);
        if (!available) return value;
        return TextFormat.looksLikeMiniMessage(value)
                ? inMiniMessage(value, token -> set(viewer, token))
                : set(viewer, value);
    }

    static String inMiniMessage(String row, UnaryOperator<String> resolver) {
        return PAPI.matcher(row).replaceAll(token ->
                Matcher.quoteReplacement(TextFormat.placed(row, resolver.apply(token.group()))));
    }
}
