package dev.luis.asyncDisplay.object;

import org.bukkit.configuration.ConfigurationSection;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record GroupSchedule(LocalDate from, LocalDate to, boolean yearly, Set<DayOfWeek> days, LocalTime start,
                            LocalTime end) {

    public static final GroupSchedule NONE = new GroupSchedule(null, null, true, Set.of(), null, null);

    private static final Pattern DATES = Pattern.compile(
            "\\s*(\\d{1,2})\\.(\\d{1,2})\\.?(\\d{4})?\\s*(?:-\\s*(\\d{1,2})\\.(\\d{1,2})\\.?(\\d{4})?)?\\s*");
    private static final Pattern TIMES = Pattern.compile("\\s*(\\d{1,2})(?::(\\d{2}))?\\s*-\\s*(\\d{1,2})(?::(\\d{2}))?\\s*");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.", Locale.ROOT);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    public GroupSchedule {
        days = days == null || days.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(days));
    }

    public boolean empty() {
        return from == null && days.isEmpty() && start == null;
    }

    public boolean matches(LocalDateTime now) {
        return dateMatches(now.toLocalDate()) && (days.isEmpty() || days.contains(now.getDayOfWeek()))
                && timeMatches(now.toLocalTime());
    }

    private boolean dateMatches(LocalDate date) {
        if (from == null) return true;
        if (!yearly) return !date.isBefore(from) && !date.isAfter(to);
        MonthDay day = MonthDay.from(date);
        MonthDay first = MonthDay.from(from);
        MonthDay last = MonthDay.from(to);
        return first.isAfter(last) ? !day.isBefore(first) || !day.isAfter(last)
                : !day.isBefore(first) && !day.isAfter(last);
    }

    private boolean timeMatches(LocalTime time) {
        if (start == null || start.equals(end)) return true;
        return start.isBefore(end) ? !time.isBefore(start) && time.isBefore(end)
                : !time.isBefore(start) || time.isBefore(end);
    }

    public GroupSchedule dates(LocalDate[] range, boolean yearly) {
        return new GroupSchedule(range == null ? null : range[0], range == null ? null : range[1], yearly, days, start,
                end);
    }

    public GroupSchedule days(Set<DayOfWeek> days) {
        return new GroupSchedule(from, to, yearly, days, start, end);
    }

    public GroupSchedule times(LocalTime[] range) {
        return new GroupSchedule(from, to, yearly, days, range == null ? null : range[0],
                range == null ? null : range[1]);
    }

    public static LocalDate[] parseDates(String raw, int year) {
        if (raw == null) return null;
        Matcher matcher = DATES.matcher(raw);
        if (!matcher.matches()) return null;
        try {
            boolean ownYear = matcher.group(3) != null;
            LocalDate first = LocalDate.of(ownYear ? Integer.parseInt(matcher.group(3)) : year,
                    Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(1)));
            if (matcher.group(4) == null) return new LocalDate[]{first, first};
            boolean lastYear = matcher.group(6) != null;
            LocalDate last = LocalDate.of(lastYear ? Integer.parseInt(matcher.group(6)) : first.getYear(),
                    Integer.parseInt(matcher.group(5)), Integer.parseInt(matcher.group(4)));
            if (last.isBefore(first)) {
                if (lastYear) return null;
                last = last.plusYears(1);
            }
            return new LocalDate[]{first, last};
        } catch (DateTimeException | NumberFormatException exception) {
            return null;
        }
    }

    public static boolean hasYear(String raw) {
        return raw != null && raw.matches(".*\\d{4}.*");
    }

    public static LocalTime[] parseTimes(String raw) {
        if (raw == null) return null;
        Matcher matcher = TIMES.matcher(raw);
        if (!matcher.matches()) return null;
        LocalTime first = time(matcher.group(1), matcher.group(2));
        LocalTime last = time(matcher.group(3), matcher.group(4));
        return first == null || last == null ? null : new LocalTime[]{first, last};
    }

    private static LocalTime time(String hours, String minutes) {
        int hour = Integer.parseInt(hours);
        int minute = minutes == null ? 0 : Integer.parseInt(minutes);
        if (hour == 24 && minute == 0) return LocalTime.MIDNIGHT;
        return hour > 23 || minute > 59 ? null : LocalTime.of(hour, minute);
    }

    public static Set<DayOfWeek> parseDays(List<String> raw) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String entry : raw) {
            String name = entry.trim().toUpperCase(Locale.ROOT);
            if (name.length() < 2) continue;
            for (DayOfWeek day : DayOfWeek.values()) {
                if (day.name().startsWith(name)) days.add(day);
            }
        }
        return days;
    }

    public String datesText() {
        if (from == null) return "";
        DateTimeFormatter format = yearly ? DAY : FULL;
        return from.equals(to) ? from.format(format) : from.format(format) + "-" + to.format(format);
    }

    public String timesText() {
        return start == null ? "" : start.format(CLOCK) + "-" + end.format(CLOCK);
    }

    public static GroupSchedule read(ConfigurationSection section) {
        if (section == null) return NONE;
        LocalDate[] range = parseDates(section.getString("dates"), LocalDate.now().getYear());
        return new GroupSchedule(range == null ? null : range[0], range == null ? null : range[1],
                section.getBoolean("yearly", true), parseDays(section.getStringList("days")), null, null)
                .times(parseTimes(section.getString("time")));
    }

    public void write(ConfigurationSection section) {
        section.set("dates", from == null ? null : datesText());
        section.set("yearly", from == null ? null : yearly);
        List<String> names = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            if (days.contains(day)) names.add(day.name());
        }
        section.set("days", names.isEmpty() ? null : names);
        section.set("time", start == null ? null : timesText());
    }
}
