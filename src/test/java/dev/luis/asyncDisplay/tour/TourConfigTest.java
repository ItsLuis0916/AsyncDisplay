package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TourConfigTest {

    private static TourConfig parse(String yaml, List<String> notes) {
        YamlConfiguration file = new YamlConfiguration();
        try {
            file.loadFromString(yaml);
        } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
            throw new IllegalStateException(exception);
        }
        return TourConfig.parse(file, notes::add);
    }

    @Test
    void readsStationsAndDefaults() {
        List<String> notes = new ArrayList<>();
        TourConfig config = parse("""
                enabled: true
                world: spawn
                stations:
                  - name: Hub
                    camera: "1.5 70 -3 90 15"
                    npc: "2 64 -1 180"
                    text: ["a", "b"]
                    sounds: ["block.bell.use 1 1"]
                    fly-ms: 2000
                    hold-ms: 4000
                  - camera: "0 0 0"
                    text: "single page"
                """, notes);
        assertTrue(config.enabled());
        assertTrue(config.onFirstJoin());
        assertEquals(60, config.joinDelayTicks());
        assertEquals("spawn", config.world());
        assertEquals(2, config.stations().size());
        Station hub = config.stations().get(0);
        assertEquals(new Station.Spot(1.5, 70, -3, 90, 15), hub.camera());
        assertEquals(new Station.Spot(2, 64, -1, 180, 0), hub.npc());
        assertEquals(List.of("a", "b"), hub.text());
        assertEquals(2000, hub.flyMillis());
        Station second = config.stations().get(1);
        assertEquals("station-2", second.name());
        assertNull(second.npc());
        assertEquals(List.of("single page"), second.text());
        assertEquals(TourConfig.DEFAULT_FLY, second.flyMillis());
        assertTrue(notes.isEmpty());
    }

    @Test
    void brokenEntriesAreSkippedWithANote() {
        List<String> notes = new ArrayList<>();
        TourConfig config = parse("""
                stations:
                  - name: ok
                    camera: "0 0 0 0 0"
                  - name: nocamera
                  - name: badcamera
                    camera: "1 two 3"
                  - just a string
                  - name: toomany
                    camera: "1 2 3 4 5 6"
                  - name: badnpc
                    camera: "1 2 3"
                    npc: "x"
                """, notes);
        assertEquals(List.of("ok", "badnpc"), config.stations().stream().map(Station::name).toList());
        assertEquals(5, notes.size());
        assertNull(config.stations().get(1).npc());
    }

    @Test
    void missingFileGivesAnOffTour() {
        TourConfig config = TourConfig.parse(null, note -> { });
        assertFalse(config.enabled());
        assertTrue(config.stations().isEmpty());
    }

    @Test
    void timesAreClamped() {
        TourConfig config = parse("""
                stations:
                  - camera: "0 0 0"
                    fly-ms: 5
                    hold-ms: -4
                """, new ArrayList<>());
        assertEquals(Station.MIN_FLY, config.stations().get(0).flyMillis());
        assertEquals(0, config.stations().get(0).holdMillis());
    }

    @Test
    void writesWhatItReads() {
        TourConfig config = parse("""
                enabled: true
                stations:
                  - name: A
                    camera: "1.25 2 3 4 5"
                    npc: "1 2 3 4"
                    text: ["x"]
                    sounds: ["block.bell.use 1 1"]
                    fly-ms: 1500
                    hold-ms: 2500
                """, new ArrayList<>());
        TourConfig again = parse(config.write().saveToString(), new ArrayList<>());
        assertEquals(config, again);
    }

    @Test
    void editsKeepTheOrderAndBounds() {
        TourConfig config = TourConfig.empty();
        Station a = new Station("a", new Station.Spot(0, 0, 0, 0, 0), null, List.of(), List.of(), 1000, 1000);
        config = config.add(a).add(a.named("b")).add(a.named("c"));
        config = config.move(0, 1);
        assertEquals(List.of("b", "a", "c"), config.stations().stream().map(Station::name).toList());
        assertEquals(config, config.move(0, -1));
        assertEquals(config, config.move(2, 1));
        config = config.remove(1).remove(9);
        assertEquals(List.of("b", "c"), config.stations().stream().map(Station::name).toList());
        assertEquals("station-3", config.freshName());
        assertEquals(config, config.replace(7, a));
    }
}
