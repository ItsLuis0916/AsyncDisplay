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
}
