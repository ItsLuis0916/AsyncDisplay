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
import static org.junit.jupiter.api.Assertions.assertTrue;

class CountdownInsertTest {

    private static final YamlConfiguration GUI = YamlConfiguration.loadConfiguration(new InputStreamReader(
            CountdownInsertTest.class.getClassLoader().getResourceAsStream("gui/hologram.yml"), StandardCharsets.UTF_8));
    private static final ConfigurationSection LAYOUT = GUI.getConfigurationSection("countdown-insert");

    private static CountdownInsert.Values typed(String date, String time, String day, String end, float minutes) {
        return new CountdownInsert.Values(date, time, day, end, minutes);
    }

    @Test
    void onceDailyAndWeeklyAreBuiltFromTheirOwnFields() {
        Map<String, Object> once = CountdownInsert.build(Map.of(), 0, typed("2026-12-24", "18:00", "", "Merry", 5), LAYOUT);
        assertEquals("DATE", once.get("target"));
        assertEquals("2026-12-24 18:00", once.get("date"));
        assertEquals("Merry", once.get("end"));
        assertFalse(once.containsKey("end-seconds"));
        assertEquals("SHORT", once.get("format"));
        Map<String, Object> daily = CountdownInsert.build(Map.of(), 1, typed("", "9:30", "", "", 5), LAYOUT);
        assertEquals("DAILY", daily.get("target"));
        assertEquals("9:30", daily.get("time"));
        assertEquals(300L, daily.get("end-seconds"));
        assertFalse(daily.containsKey("end"));
        Map<String, Object> weekly = CountdownInsert.build(Map.of(), 2, typed("", "20:00", "friday", "Live", 1), LAYOUT);
        assertEquals("WEEKLY", weekly.get("target"));
        assertEquals(Map.of("friday", true), weekly.get("days"));
        assertEquals(60L, weekly.get("end-seconds"));
    }

    @Test
    void unclearInputIsRefused() {
        assertNull(CountdownInsert.build(Map.of(), 0, typed("24.12.2026", "18:00", "", "", 1), LAYOUT));
        assertNull(CountdownInsert.build(Map.of(), 0, typed("2026-13-40", "18:00", "", "", 1), LAYOUT));
        assertNull(CountdownInsert.build(Map.of(), 1, typed("", "evening", "", "", 1), LAYOUT));
        assertNull(CountdownInsert.build(Map.of(), 2, typed("", "18:00", "someday", "", 1), LAYOUT));
    }

    @Test
    void existingCountdownsKeepTheirLookAndReadBack() {
        Map<String, Object> weekly = Map.of("target", "WEEKLY", "time", "20:00", "days", Map.of("friday", true),
                "format", "LONG", "end", "Live", "end-seconds", 120);
        assertEquals(2, CountdownInsert.kind(weekly));
        CountdownInsert.Values values = CountdownInsert.values(weekly, 1);
        assertEquals("friday", values.day());
        assertEquals(2.0F, values.minutes());
        assertEquals("Friday 20:00 every week", CountdownInsert.describe(weekly, "timer1", LAYOUT));
        Map<String, Object> daily = CountdownInsert.build(weekly, 1, typed("", "18:00", "", "Now", 1), LAYOUT);
        assertEquals("LONG", daily.get("format"));
        assertFalse(daily.containsKey("days"));
        Map<String, Object> date = Map.of("target", "DATE", "date", "2026-12-31 23:59");
        assertEquals("2026-12-31", CountdownInsert.values(date, 1).date());
        assertEquals("2026-12-31 23:59 once", CountdownInsert.describe(date, "t", LAYOUT));
        Map<String, Object> hourly = Map.of("target", "HOURLY", "end", "x");
        assertEquals(3, CountdownInsert.kind(hourly));
        assertEquals("t9", CountdownInsert.describe(hourly, "t9", LAYOUT));
        assertEquals(Map.of("target", "HOURLY", "end-seconds", 0L), CountdownInsert.build(hourly, 3,
                typed("", "", "", "", 0), LAYOUT));
    }

    @Test
    void tokensAreRemovedAndOfferedForCopying() {
        List<String> lines = List.of("Event %countdown_hall_timer1%", "%countdown_hall_timer1%", "Other");
        assertEquals(List.of("Event", "Other"), CountdownInsert.strip(lines, "%countdown_hall_timer1%"));
        YamlConfiguration config = new YamlConfiguration();
        config.set("countdowns.timer1.target", "DAILY");
        assertEquals("timer2", CountdownInsert.key(config.getConfigurationSection("countdowns"), "timer"));
        YamlConfiguration messages = YamlConfiguration.loadConfiguration(new InputStreamReader(
                CountdownInsertTest.class.getClassLoader().getResourceAsStream("messages.yml"), StandardCharsets.UTF_8));
        String copy = messages.getString("countdown.copy");
        assertTrue(copy.contains("<click:copy_to_clipboard:'{token}'>"), copy);
        assertTrue(GUI.isString("symbols.button.copyplaceholder"));
    }

    @Test
    void hudReactionsOfferTheCountdownOnTheirText() {
        ConfigurationSection reaction = GUI.getConfigurationSection("screens.reaction");
        assertEquals(List.of("insertcountdown"), reaction.getStringList("actions"));
        assertEquals(List.of("ACTIONBAR", "TITLE", "BOSSBAR"), reaction.getStringList("action-effects.insertcountdown"));
        assertEquals("value", reaction.getString("countdown-key"));
    }
}
