package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.util.Countdown;
import org.bukkit.configuration.ConfigurationSection;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CountdownInsert {

    public static final String KEY_MARK = "{key}";
    public static final List<Countdown.Target> KINDS =
            List.of(Countdown.Target.DATE, Countdown.Target.DAILY, Countdown.Target.WEEKLY);
    public static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.ROOT);
    private static final List<String> TIMING = List.of("target", "date", "time", "days", "every-minutes", "placeholder",
            "unit");

    public record Values(String date, String time, String day, String end, float minutes) {
    }

    private CountdownInsert() {
    }

    public static Countdown.Target target(Map<?, ?> countdown) {
        for (Countdown.Target target : Countdown.Target.values()) {
            if (target.name().equalsIgnoreCase(String.valueOf(countdown.get("target")))) return target;
        }
        return Countdown.Target.DAILY;
    }

    public static int kind(Map<?, ?> countdown) {
        int kind = KINDS.indexOf(target(countdown));
        return kind < 0 ? KINDS.size() : kind;
    }

    public static Values values(Map<?, ?> countdown, float fallbackMinutes) {
        String date = "";
        String time = text(countdown.get("time"));
        if (target(countdown) == Countdown.Target.DATE) {
            LocalDateTime at = dateTime(text(countdown.get("date")));
            if (at != null) {
                date = DAY.format(at);
                time = Countdown.TIME.format(at);
            }
        }
        String day = "";
        Object picked = countdown.get("days");
        if (picked instanceof ConfigurationSection section) picked = section.getValues(false);
        if (picked instanceof Map<?, ?> map) {
            for (DayOfWeek each : DayOfWeek.values()) {
                if (day.isEmpty() && Boolean.TRUE.equals(map.get(name(each)))) day = name(each);
            }
        }
        float minutes = countdown.get("end-seconds") instanceof Number seconds ? seconds.floatValue() / 60.0F
                : fallbackMinutes;
        return new Values(date, time, day, text(countdown.get("end")), minutes);
    }

    public static Map<String, Object> build(Map<?, ?> old, int kind, Values typed, ConfigurationSection layout) {
        Map<String, Object> next = new LinkedHashMap<>();
        old.forEach((key, value) -> next.put(String.valueOf(key), value instanceof ConfigurationSection section
                ? section.getValues(false) : value));
        if (old.isEmpty()) {
            ConfigurationSection fresh = layout.getConfigurationSection("new");
            if (fresh != null) next.putAll(fresh.getValues(false));
        }
        boolean repeats = true;
        if (kind >= 0 && kind < KINDS.size()) {
            Countdown.Target target = KINDS.get(kind);
            LocalTime time = time(typed.time());
            if (time == null) return null;
            TIMING.forEach(next::remove);
            next.put("target", target.name());
            switch (target) {
                case DATE -> {
                    LocalDate day = date(typed.date());
                    if (day == null) return null;
                    next.put("date", Countdown.DATE.format(day.atTime(time)));
                    repeats = false;
                }
                case WEEKLY -> {
                    DayOfWeek day = weekday(typed.day());
                    if (day == null) return null;
                    next.put("time", Countdown.TIME.format(time));
                    next.put("days", new LinkedHashMap<>(Map.of(name(day), true)));
                }
                default -> next.put("time", Countdown.TIME.format(time));
            }
        } else {
            repeats = target(old) != Countdown.Target.DATE;
        }
        if (typed.end() == null || typed.end().isBlank()) next.remove("end");
        else next.put("end", typed.end().trim());
        if (repeats) next.put("end-seconds", Math.max(0L, Math.round(typed.minutes() * 60.0D)));
        else next.remove("end-seconds");
        return next;
    }

    public static String describe(Map<?, ?> countdown, String key, ConfigurationSection layout) {
        int kind = kind(countdown);
        Values values = values(countdown, 0.0F);
        String pattern = layout.getString("list." + (kind < KINDS.size() ? KINDS.get(kind).name() : "OTHER"), "{key}");
        return Messages.fill(pattern, "date", values.date(), "time", values.time(),
                "day", layout.getString("day-labels." + values.day(), values.day()), "key", key);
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

    public static String name(DayOfWeek day) {
        return day.name().toLowerCase(Locale.ROOT);
    }

    private static DayOfWeek weekday(String raw) {
        for (DayOfWeek day : DayOfWeek.values()) {
            if (name(day).equalsIgnoreCase(raw == null ? "" : raw.trim())) return day;
        }
        return null;
    }

    private static LocalDate date(String raw) {
        try {
            return LocalDate.parse(raw == null ? "" : raw.trim(), DAY);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static LocalDateTime dateTime(String raw) {
        try {
            return LocalDateTime.parse(raw, Countdown.DATE);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static LocalTime time(String raw) {
        try {
            return LocalTime.parse(raw == null ? "" : raw.trim(), Countdown.TIME);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static String text(Object raw) {
        return raw == null ? "" : String.valueOf(raw);
    }
}
