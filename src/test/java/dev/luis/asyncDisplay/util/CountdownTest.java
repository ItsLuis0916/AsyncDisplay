package dev.luis.asyncDisplay.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CountdownTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final Countdown.Units UNITS = Countdown.Units.DEFAULT;

    private static long at(String when) {
        return LocalDateTime.parse(when.replace(' ', 'T')).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static Countdown of(Object... pairs) {
        Map<String, Object> raw = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) raw.put(String.valueOf(pairs[i]), pairs[i + 1]);
        return Countdown.read(raw);
    }

    private static String show(Countdown countdown, String now) {
        return countdown.render(at(now), ZONE, null, UNITS);
    }

    @Test
    void fixedDateCountsDownThenStaysOnTheEndText() {
        Countdown date = of("target", "DATE", "date", "2026-12-24 18:00", "end", "Live now!");
        assertEquals("2h 14m 5s", show(date, "2026-12-24 15:45:55"));
        assertEquals("1d 0h 0m 0s", show(date, "2026-12-23 18:00"));
        assertEquals("Live now!", show(date, "2026-12-24 18:00"));
        assertEquals("Live now!", show(date, "2026-12-30 09:00"));
    }

    @Test
    void dailyShowsTheEndTextForAWhileThenTheNextDay() {
        Countdown daily = of("target", "DAILY", "time", "18:00", "format", "SHORT", "end", "Open", "end-seconds", 60);
        assertEquals("2h 14m", show(daily, "2026-12-07 15:45:55"));
        assertEquals("Open", show(daily, "2026-12-07 18:00:30"));
        assertEquals("23h 58m", show(daily, "2026-12-07 18:01:30"));
        assertEquals("5s", show(daily, "2026-12-07 17:59:55"));
    }

    @Test
    void weeklyPicksTheNextTickedDay() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("countdowns.raid.target", "WEEKLY");
        yaml.set("countdowns.raid.time", "20:00");
        yaml.set("countdowns.raid.days.friday", true);
        yaml.set("countdowns.raid.format", "CLOCK");
        Countdown weekly = Countdowns.read(yaml).get("raid");
        assertTrue(weekly.valid());
        assertEquals("4d 01:00:00", show(weekly, "2026-12-07 19:00"));
        assertEquals("1:00:00", show(weekly, "2026-12-11 19:00"));
        assertFalse(of("target", "WEEKLY", "time", "20:00").valid());
    }

    @Test
    void hourlyAndEveryFewMinutes() {
        Countdown hourly = of("target", "HOURLY", "format", "CLOCK");
        assertEquals("14:05", show(hourly, "2026-12-07 15:45:55"));
        Countdown every = of("target", "EVERY", "every-minutes", 15, "format", "CLOCK", "zeros", true);
        assertEquals("00:14:05", show(every, "2026-12-07 15:45:55"));
        Countdown odd = of("target", "EVERY", "every-minutes", 25);
        assertEquals("10m 0s", show(odd, "2026-12-07 23:50"));
    }

    @Test
    void placeholderTakesUnixSecondsMillisOrSecondsLeft() {
        Countdown remote = of("target", "PLACEHOLDER", "placeholder", "%event_start%", "end", "Go");
        long now = at("2026-12-07 12:00");
        assertEquals("1m 30s", remote.render(now, ZONE, "90", UNITS));
        assertEquals("1h 0m 0s", remote.render(now, ZONE, String.valueOf((now + 3_600_000L) / 1000L), UNITS));
        assertEquals("1h 0m 0s", remote.render(now, ZONE, String.valueOf(now + 3_600_000L), UNITS));
        assertEquals("Go", remote.render(now, ZONE, "0", UNITS));
        assertEquals(UNITS.waiting(), remote.render(now, ZONE, "%event_start%", UNITS));
        Countdown forced = of("target", "PLACEHOLDER", "placeholder", "%x%", "unit", "SECONDS_LEFT");
        assertEquals("115d 17h 46m 40s", forced.render(now, ZONE, "10000000", UNITS));
    }

    @Test
    void ownLookFoldsMissingUnitsIntoTheNextOne() {
        assertEquals("26:03", Countdown.format(26 * 3600 + 3 * 60 + 9, Countdown.Format.OWN, "{h}:{m}", true, UNITS));
        assertEquals("1d 02h 03m 09s",
                Countdown.format(93789, Countdown.Format.OWN, "{d}d {h}h {m}m {s}s", true, UNITS));
        assertEquals("1d 02h", Countdown.format(93789, Countdown.Format.SHORT, "", true, UNITS));
    }

    @Test
    void invalidSetupsShowTheMarker() {
        assertEquals(UNITS.invalid(), show(of("target", "DATE", "date", "24.12.2026"), "2026-12-07 12:00"));
        assertEquals(UNITS.invalid(), show(of("target", "DAILY", "time", "6pm"), "2026-12-07 12:00"));
    }

    @Test
    void tokensAreFilledFromTheRegistry() {
        Map<String, Countdown> known = Map.of("spawn_timer1", of("target", "HOURLY", "format", "SHORT"));
        String filled = Countdowns.fill("<white>Next: %countdown_spawn_timer1% %countdown_gone%", known,
                at("2026-12-07 15:45:55"), ZONE, UNITS, null);
        assertEquals("<white>Next: 14m 5s ", filled);
        assertEquals("%countdown_spawn_timer1%", Countdowns.token("spawn", "timer1"));
        assertTrue(Countdowns.marked("%countdown_gone%"));
        assertFalse(Countdowns.marked(filled));
        assertFalse(Countdowns.marked("plain"));
    }
}
