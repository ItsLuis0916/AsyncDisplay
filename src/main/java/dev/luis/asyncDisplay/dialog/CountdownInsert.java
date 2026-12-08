package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.util.Countdown;
import org.bukkit.configuration.ConfigurationSection;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CountdownInsert {

    public static final String KEY_MARK = "{key}";

    private CountdownInsert() {
    }

    public static Map<String, Object> parse(String when, String end, ConfigurationSection layout) {
        String raw = when == null ? "" : when.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (raw.isEmpty()) return null;
        Map<String, Object> countdown = new LinkedHashMap<>();
        ConfigurationSection fresh = layout.getConfigurationSection("new");
        if (fresh != null) countdown.putAll(fresh.getValues(false));
        if (end != null && !end.isBlank()) countdown.put("end", end.trim());
        try {
            LocalDateTime date = LocalDateTime.parse(raw, Countdown.DATE);
            countdown.put("target", Countdown.Target.DATE.name());
            countdown.put("date", Countdown.DATE.format(date));
            countdown.remove("end-seconds");
            return countdown;
        } catch (DateTimeParseException ignored) {
        }
        int space = raw.lastIndexOf(' ');
        LocalTime time = time(space < 0 ? raw : raw.substring(space + 1));
        if (time == null) return null;
        countdown.put("time", Countdown.TIME.format(time));
        if (space < 0) {
            countdown.put("target", Countdown.Target.DAILY.name());
            return countdown;
        }
        Map<String, Object> days = new LinkedHashMap<>();
        for (String word : raw.substring(0, space).split("[ ,]+")) {
            DayOfWeek day = day(word, layout.getConfigurationSection("days"));
            if (day == null) return null;
            days.put(day.name().toLowerCase(Locale.ROOT), true);
        }
        if (days.isEmpty()) return null;
        countdown.put("target", Countdown.Target.WEEKLY.name());
        countdown.put("days", days);
        return countdown;
    }

    public static String key(ConfigurationSection countdowns, String prefix) {
        int number = 1;
        while (countdowns != null && countdowns.contains(prefix + number)) number++;
        return prefix + number;
    }

    public static List<String> insert(List<String> lines, int line, String token) {
        List<String> out = new ArrayList<>(lines);
        if (line < 0 || line >= out.size()) {
            out.add(token);
        } else {
            String current = out.get(line);
            out.set(line, current.isBlank() ? token : current + " " + token);
        }
        return out;
    }

    private static final List<String> TIMING = List.of("target", "date", "time", "days", "every-minutes", "placeholder",
            "unit");

    public static List<String> keys(List<String> lines, String token) {
        List<String> keys = new ArrayList<>();
        int cut = token.indexOf(KEY_MARK);
        String head = token.substring(0, cut);
        String tail = token.substring(cut + KEY_MARK.length());
        for (String line : lines) {
            for (int at = line.indexOf(head); at >= 0; at = line.indexOf(head, at + 1)) {
                int end = line.indexOf(tail, at + head.length());
                if (end < 0) break;
                String key = line.substring(at + head.length(), end);
                if (!key.isEmpty() && key.matches("[a-z0-9_-]+") && !keys.contains(key)) keys.add(key);
            }
        }
        return keys;
    }

    public static String when(Map<?, ?> countdown) {
        Countdown.Target target = Countdown.Target.DAILY;
        for (Countdown.Target each : Countdown.Target.values()) {
            if (each.name().equalsIgnoreCase(String.valueOf(countdown.get("target")))) target = each;
        }
        String time = countdown.get("time") == null ? "" : String.valueOf(countdown.get("time"));
        return switch (target) {
            case DATE -> countdown.get("date") == null ? "" : String.valueOf(countdown.get("date"));
            case DAILY -> time;
            case WEEKLY -> {
                List<String> days = new ArrayList<>();
                Object picked = countdown.get("days");
                if (picked instanceof ConfigurationSection section) picked = section.getValues(false);
                if (picked instanceof Map<?, ?> map) {
                    for (DayOfWeek day : DayOfWeek.values()) {
                        String name = day.name().toLowerCase(Locale.ROOT);
                        if (Boolean.TRUE.equals(map.get(name))) days.add(name);
                    }
                }
                yield days.isEmpty() || time.isEmpty() ? "" : String.join(", ", days) + " " + time;
            }
            case HOURLY, EVERY, PLACEHOLDER -> "";
        };
    }

    public static Map<String, Object> update(Map<?, ?> old, Map<String, Object> parsed, String end) {
        Map<String, Object> next = new LinkedHashMap<>();
        old.forEach((key, value) -> next.put(String.valueOf(key), value instanceof ConfigurationSection section
                ? section.getValues(false) : value));
        if (parsed != null) {
            TIMING.forEach(next::remove);
            parsed.forEach((key, value) -> {
                if (TIMING.contains(key)) next.put(key, value);
                else next.putIfAbsent(key, value);
            });
        }
        if (end == null || end.isBlank()) next.remove("end");
        else next.put("end", end.trim());
        return next;
    }

    public static Map<String, Object> stay(Map<String, Object> countdown, Float minutes) {
        if (Countdown.Target.DATE.name().equals(String.valueOf(countdown.get("target")))) {
            countdown.remove("end-seconds");
        } else if (minutes != null) {
            countdown.put("end-seconds", Math.max(0L, Math.round(minutes * 60.0D)));
        }
        return countdown;
    }

    public static float minutes(Map<?, ?> countdown, float fallback) {
        return countdown.get("end-seconds") instanceof Number seconds ? seconds.floatValue() / 60.0F : fallback;
    }

    public static List<String> strip(List<String> lines, String token) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            if (!line.contains(token)) {
                out.add(line);
                continue;
            }
            String left = line.replace(" " + token, "").replace(token, "");
            if (!left.isBlank()) out.add(left);
        }
        return out;
    }

    private static LocalTime time(String raw) {
        try {
            return LocalTime.parse(raw, Countdown.TIME);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static DayOfWeek day(String word, ConfigurationSection names) {
        for (DayOfWeek day : DayOfWeek.values()) {
            String key = day.name().toLowerCase(Locale.ROOT);
            if (key.equals(word) || names != null && names.getStringList(key).contains(word)) return day;
        }
        return null;
    }
}
