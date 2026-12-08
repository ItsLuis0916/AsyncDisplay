package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class CountdownInsertTest {

    private static final ConfigurationSection LAYOUT = YamlConfiguration.loadConfiguration(new InputStreamReader(
                    CountdownInsertTest.class.getClassLoader().getResourceAsStream("gui/hologram.yml"),
                    StandardCharsets.UTF_8))
            .getConfigurationSection("countdown-insert");

    @Test
    void untilWhenUnderstandsDateDayAndWeek() {
        Map<String, Object> date = CountdownInsert.parse(" 2026-12-24  18:00 ", "Merry Christmas", LAYOUT);
        assertEquals("DATE", date.get("target"));
        assertEquals("2026-12-24 18:00", date.get("date"));
        assertEquals("Merry Christmas", date.get("end"));
        assertFalse(date.containsKey("end-seconds"));
        Map<String, Object> daily = CountdownInsert.parse("9:30", "", LAYOUT);
        assertEquals("DAILY", daily.get("target"));
        assertEquals("9:30", daily.get("time"));
        assertEquals(60, daily.get("end-seconds"));
        assertFalse(daily.containsKey("end"));
        Map<String, Object> weekly = CountdownInsert.parse("Friday, sa 20:00", "Live now!", LAYOUT);
        assertEquals("WEEKLY", weekly.get("target"));
        assertEquals(Map.of("friday", true, "saturday", true), weekly.get("days"));
    }

    @Test
    void unclearInputIsRefused() {
        assertNull(CountdownInsert.parse("", "x", LAYOUT));
        assertNull(CountdownInsert.parse("tomorrow", "x", LAYOUT));
        assertNull(CountdownInsert.parse("someday 18:00", "x", LAYOUT));
        assertNull(CountdownInsert.parse("2026-13-40 18:00", "x", LAYOUT));
    }

    @Test
    void tokenLandsInTheChosenLine() {
        List<String> lines = List.of("Event", "");
        assertEquals(List.of("Event %t%", ""), CountdownInsert.insert(lines, 0, "%t%"));
        assertEquals(List.of("Event", "%t%"), CountdownInsert.insert(lines, 1, "%t%"));
        assertEquals(List.of("Event", "", "%t%"), CountdownInsert.insert(lines, -1, "%t%"));
        YamlConfiguration config = new YamlConfiguration();
        config.set("countdowns.timer1.target", "DAILY");
        assertEquals("timer2", CountdownInsert.key(config.getConfigurationSection("countdowns"), "timer"));
        assertEquals("timer1", CountdownInsert.key(null, "timer"));
    }

    @Test
    void existingCountdownsCanBeChangedAndRemoved() {
        List<String> lines = List.of("Event %countdown_hall_timer1%", "%countdown_other_timer9% and %countdown_hall_x-2%",
                "%countdown_hall_timer1%");
        assertEquals(List.of("timer1", "x-2"), CountdownInsert.keys(lines, "%countdown_hall_" + CountdownInsert.KEY_MARK + "%"));
        Map<String, Object> weekly = Map.of("target", "WEEKLY", "time", "20:00", "days", Map.of("friday", true, "monday", true),
                "format", "LONG", "end", "Live");
        assertEquals("monday, friday 20:00", CountdownInsert.when(weekly));
        assertEquals("", CountdownInsert.when(Map.of("target", "HOURLY")));
        Map<String, Object> changed = CountdownInsert.update(weekly, CountdownInsert.parse("18:00", "", LAYOUT), "Now!");
        assertEquals("DAILY", changed.get("target"));
        assertEquals("18:00", changed.get("time"));
        assertFalse(changed.containsKey("days"));
        assertEquals("LONG", changed.get("format"));
        assertEquals("Now!", changed.get("end"));
        Map<String, Object> textOnly = CountdownInsert.update(Map.of("target", "HOURLY", "end", "x"), null, "");
        assertEquals(Map.of("target", "HOURLY"), textOnly);
        assertEquals(List.of("Event", "%countdown_other_timer9% and %countdown_hall_x-2%"),
                CountdownInsert.strip(lines, "%countdown_hall_timer1%"));
    }

    @Test
    void hudReactionsOfferTheCountdownOnTheirText() {
        ConfigurationSection reaction = YamlConfiguration.loadConfiguration(new InputStreamReader(
                        CountdownInsertTest.class.getClassLoader().getResourceAsStream("gui/hologram.yml"),
                        StandardCharsets.UTF_8))
                .getConfigurationSection("screens.reaction");
        assertEquals(List.of("insertcountdown"), reaction.getStringList("actions"));
        assertEquals(List.of("ACTIONBAR", "TITLE", "BOSSBAR"), reaction.getStringList("action-effects.insertcountdown"));
        assertEquals("value", reaction.getString("countdown-key"));
    }

    @Test
    void textAfterItStaysForTheChosenMinutes() {
        Map<String, Object> daily = CountdownInsert.stay(CountdownInsert.parse("18:00", "Live", LAYOUT), 5.0F);
        assertEquals(300L, daily.get("end-seconds"));
        assertEquals(5.0F, CountdownInsert.minutes(daily, 1.0F));
        Map<String, Object> date = CountdownInsert.stay(CountdownInsert.parse("2026-12-31 23:59", "Happy new year", LAYOUT), 5.0F);
        assertFalse(date.containsKey("end-seconds"));
        assertEquals(1.0F, CountdownInsert.minutes(date, 1.0F));
        assertEquals(60, CountdownInsert.stay(CountdownInsert.parse("18:00", "", LAYOUT), null).get("end-seconds"));
    }
}
