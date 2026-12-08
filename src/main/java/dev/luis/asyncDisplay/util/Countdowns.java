package dev.luis.asyncDisplay.util;

import dev.luis.asyncDisplay.object.DisplayObject;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Countdowns {

    public static final String KEY = "countdowns";
    private static final String PREFIX = "%countdown_";
    private static final Pattern TOKEN = Pattern.compile("%countdown_([a-z0-9_-]+)%");

    private record Parsed(DisplayObject source, Map<String, Countdown> countdowns) {
    }

    private static final Map<String, Parsed> CACHE = new HashMap<>();
    private static volatile Map<String, Countdown> all = Map.of();
    private static volatile Countdown.Units units = Countdown.Units.DEFAULT;
    private static volatile ZoneId zone = ZoneId.systemDefault();

    private Countdowns() {
    }

    public static void configure(Countdown.Units configured, ZoneId serverZone) {
        units = configured;
        zone = serverZone;
    }

    public static String token(String object, String key) {
        return PREFIX + object + "_" + key + "%";
    }

    public static boolean marked(String raw) {
        return raw != null && raw.contains(PREFIX);
    }

    public static synchronized void sync(Collection<DisplayObject> objects) {
        Map<String, Countdown> next = new LinkedHashMap<>();
        Map<String, Parsed> seen = new HashMap<>();
        for (DisplayObject object : objects) {
            if (!object.yaml().contains(KEY + ":")) continue;
            Parsed parsed = CACHE.get(object.name());
            if (parsed == null || parsed.source() != object) parsed = new Parsed(object, read(object.config()));
            seen.put(object.name(), parsed);
            parsed.countdowns().forEach((key, countdown) -> next.put(object.name() + "_" + key, countdown));
        }
        CACHE.clear();
        CACHE.putAll(seen);
        all = Map.copyOf(next);
    }

    static Map<String, Countdown> read(YamlConfiguration config) {
        ConfigurationSection section = config.getConfigurationSection(KEY);
        if (section == null) return Map.of();
        Map<String, Countdown> found = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            ConfigurationSection one = section.getConfigurationSection(key);
            if (one != null) found.put(key, Countdown.read(one.getValues(false)));
        }
        return found;
    }

    public static String fill(String raw, UnaryOperator<String> placeholders) {
        return fill(raw, all, System.currentTimeMillis(), zone, units, placeholders);
    }

    static String fill(String raw, Map<String, Countdown> known, long now, ZoneId zone, Countdown.Units units,
                       UnaryOperator<String> placeholders) {
        if (!marked(raw)) return raw;
        Matcher token = TOKEN.matcher(raw);
        StringBuilder out = new StringBuilder(raw.length());
        while (token.find()) {
            Countdown countdown = known.get(token.group(1));
            String value = countdown == null ? token.group()
                    : countdown.render(now, zone, countdown.needsViewer() && placeholders != null
                    ? placeholders.apply(countdown.placeholder()) : null, units);
            token.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        token.appendTail(out);
        return out.toString();
    }

    public static String preview(Map<?, ?> raw) {
        return Countdown.read(raw).render(System.currentTimeMillis(), zone, null, units);
    }
}
