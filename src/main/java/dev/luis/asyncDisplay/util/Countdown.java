package dev.luis.asyncDisplay.util;

import org.bukkit.configuration.ConfigurationSection;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public record Countdown(Target target, LocalDateTime date, LocalTime time, Set<DayOfWeek> days, int everyMinutes,
                        String placeholder, Unit unit, Format format, String own, boolean zeros, String end,
                        long endMillis) {

    public enum Target { DATE, DAILY, WEEKLY, HOURLY, EVERY, PLACEHOLDER }

    public enum Unit { AUTO, UNIX_SECONDS, UNIX_MILLIS, SECONDS_LEFT }

    public enum Format { LONG, SHORT, CLOCK, OWN }

    public record Units(String days, String hours, String minutes, String seconds, String invalid, String waiting) {

        public static final Units DEFAULT = new Units("d", "h", "m", "s", "?", "...");
    }

    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);
    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT);
    private static final long SECOND = 1000L;
    private static final double MILLIS_FROM = 1.0E11D;
    private static final double UNIX_FROM = 1.0E9D;

    public static Countdown read(Map<?, ?> raw) {
        Target target = option(Target.class, raw.get("target"), Target.DAILY);
        EnumSet<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        Object chosen = raw.get("days");
        if (chosen instanceof ConfigurationSection section) chosen = section.getValues(false);
        if (chosen instanceof Map<?, ?> picked) {
            for (DayOfWeek day : DayOfWeek.values()) {
                if (Boolean.TRUE.equals(picked.get(day.name().toLowerCase(Locale.ROOT)))) days.add(day);
            }
        }
        return new Countdown(target, date(text(raw, "date")), time(text(raw, "time")), Set.copyOf(days),
                (int) Math.max(1L, Math.round(number(raw, "every-minutes", 60.0D))), text(raw, "placeholder"),
                option(Unit.class, raw.get("unit"), Unit.AUTO), option(Format.class, raw.get("format"), Format.LONG),
                text(raw, "own-format"), Boolean.TRUE.equals(raw.get("zeros")), text(raw, "end"),
                Math.max(0L, Math.round(number(raw, "end-seconds", 0.0D) * SECOND)));
    }

    public boolean valid() {
        return switch (target) {
            case DATE -> date != null;
            case DAILY -> time != null;
            case WEEKLY -> time != null && !days.isEmpty();
            case HOURLY, EVERY -> true;
            case PLACEHOLDER -> !placeholder.isBlank();
        };
    }

    public boolean needsViewer() {
        return target == Target.PLACEHOLDER;
    }

    public long next(long from, ZoneId zone) {
        ZonedDateTime at = Instant.ofEpochMilli(from).atZone(zone);
        ZonedDateTime found = switch (target) {
            case DATE -> date.atZone(zone);
            case DAILY -> {
                ZonedDateTime today = at.toLocalDate().atTime(time).atZone(zone);
                yield today.isBefore(at) ? at.toLocalDate().plusDays(1).atTime(time).atZone(zone) : today;
            }
            case WEEKLY -> {
                ZonedDateTime pick = null;
                for (int ahead = 0; ahead <= 7 && pick == null; ahead++) {
                    LocalDate day = at.toLocalDate().plusDays(ahead);
                    ZonedDateTime candidate = day.atTime(time).atZone(zone);
                    if (days.contains(day.getDayOfWeek()) && !candidate.isBefore(at)) pick = candidate;
                }
                yield pick;
            }
            case HOURLY -> {
                ZonedDateTime hour = at.truncatedTo(ChronoUnit.HOURS);
                yield hour.isBefore(at) ? hour.plusHours(1) : hour;
            }
            case EVERY -> {
                ZonedDateTime midnight = at.toLocalDate().atStartOfDay(zone);
                long slot = everyMinutes * 60L;
                long passed = ChronoUnit.SECONDS.between(midnight, at) + (at.getNano() > 0 ? 1L : 0L);
                ZonedDateTime candidate = midnight.plusSeconds((passed + slot - 1L) / slot * slot);
                ZonedDateTime tomorrow = at.toLocalDate().plusDays(1).atStartOfDay(zone);
                yield candidate.isBefore(tomorrow) ? candidate : tomorrow;
            }
            case PLACEHOLDER -> null;
        };
        return found == null ? Long.MIN_VALUE : found.toInstant().toEpochMilli();
    }

    public String render(long now, ZoneId zone, String resolved, Units units) {
        if (!valid()) return units.invalid();
        long left;
        if (target == Target.PLACEHOLDER) {
            Long remaining = remaining(resolved, now);
            if (remaining == null) return units.waiting();
            left = remaining;
        } else {
            long at = next(target == Target.DATE ? now : now - endMillis, zone);
            if (at == Long.MIN_VALUE) return units.invalid();
            left = at - now;
        }
        long seconds = left <= 0L ? 0L : (left + SECOND - 1L) / SECOND;
        if (seconds == 0L) return end.isEmpty() ? format(0L, format, own, zeros, units) : end;
        return format(seconds, format, own, zeros, units);
    }

    Long remaining(String resolved, long now) {
        if (resolved == null) return null;
        double value;
        try {
            value = Double.parseDouble(resolved.trim().replace(",", ""));
        } catch (NumberFormatException exception) {
            return null;
        }
        Unit read = unit != Unit.AUTO ? unit
                : value >= MILLIS_FROM ? Unit.UNIX_MILLIS : value >= UNIX_FROM ? Unit.UNIX_SECONDS : Unit.SECONDS_LEFT;
        return switch (read) {
            case UNIX_MILLIS -> Math.round(value) - now;
            case UNIX_SECONDS -> Math.round(value * SECOND) - now;
            case SECONDS_LEFT, AUTO -> Math.round(value * SECOND);
        };
    }

    public static String format(long total, Format format, String own, boolean zeros, Units units) {
        long days = total / 86400L;
        long hours = total % 86400L / 3600L;
        long minutes = total % 3600L / 60L;
        long seconds = total % 60L;
        return switch (format) {
            case CLOCK -> {
                String clock = (hours > 0L || days > 0L || zeros ? pad(hours, zeros || days > 0L) + ":" : "")
                        + pad(minutes, hours > 0L || days > 0L || zeros) + ":" + pad(seconds, true);
                yield days > 0L ? days + units.days() + " " + clock : clock;
            }
            case OWN -> own(total, own, zeros);
            case LONG, SHORT -> {
                long[] values = {days, hours, minutes, seconds};
                String[] names = {units.days(), units.hours(), units.minutes(), units.seconds()};
                int first = 0;
                while (first < 3 && values[first] == 0L) first++;
                int last = format == Format.SHORT ? Math.min(3, first + 1) : 3;
                StringBuilder out = new StringBuilder();
                for (int i = first; i <= last; i++) {
                    if (!out.isEmpty()) out.append(' ');
                    out.append(pad(values[i], zeros && i > first)).append(names[i]);
                }
                yield out.toString();
            }
        };
    }

    private static String own(long total, String pattern, boolean zeros) {
        boolean d = pattern.contains("{d}");
        boolean h = pattern.contains("{h}");
        boolean m = pattern.contains("{m}");
        long rest = total;
        long days = d ? rest / 86400L : 0L;
        rest -= days * 86400L;
        long hours = h ? rest / 3600L : 0L;
        rest -= hours * 3600L;
        long minutes = m ? rest / 60L : 0L;
        rest -= minutes * 60L;
        return pattern.replace("{d}", String.valueOf(days)).replace("{h}", pad(hours, zeros))
                .replace("{m}", pad(minutes, zeros)).replace("{s}", pad(rest, zeros));
    }

    private static String pad(long value, boolean zeros) {
        return zeros && value < 10L ? "0" + value : String.valueOf(value);
    }

    private static LocalDateTime date(String raw) {
        try {
            return raw.isEmpty() ? null : LocalDateTime.parse(raw, DATE);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static LocalTime time(String raw) {
        try {
            return raw.isEmpty() ? null : LocalTime.parse(raw, TIME);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static String text(Map<?, ?> raw, String key) {
        Object value = raw.get(key);
        return value == null ? "" : value.toString().trim();
    }

    private static double number(Map<?, ?> raw, String key, double fallback) {
        Object value = raw.get(key);
        if (value instanceof Number number) return number.doubleValue();
        try {
            return value == null ? fallback : Double.parseDouble(value.toString());
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static <E extends Enum<E>> E option(Class<E> type, Object raw, E fallback) {
        if (raw == null) return fallback;
        try {
            return Enum.valueOf(type, raw.toString().trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
