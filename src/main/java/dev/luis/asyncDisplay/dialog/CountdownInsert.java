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
