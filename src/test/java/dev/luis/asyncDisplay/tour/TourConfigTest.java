package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
                    via: ["1 64 0", "bad"]
                    camera-via: ["5 80 5"]
                    text: ["a", "b"]
                    sounds: ["block.bell.use 1 1"]
                    chat: ["one", "two"]
                    voice: ""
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
        assertEquals(List.of(new Station.Spot(1, 64, 0, 0, 0)), hub.via());
        assertEquals(List.of(new Station.Spot(5, 80, 5, 0, 0)), hub.flyVia());
        assertEquals(1, notes.size());
        assertEquals(2000, hub.flyMillis());
        assertEquals(List.of("one", "two"), hub.chat());
        assertEquals("", hub.voice());
        assertEquals(TourConfig.DEFAULT_WALK, config.walkSpeed());
        Station second = config.stations().get(1);
        assertEquals("station-2", second.name());
        assertNull(second.npc());
        assertEquals(List.of("single page"), second.text());
        assertEquals(TourConfig.DEFAULT_FLY, second.flyMillis());
        assertEquals(TourConfig.DEFAULT_HOLD, second.holdMillis());
        assertTrue(second.chat().isEmpty());
        assertNull(second.voice());
        assertEquals(1, notes.size());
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
                walk-speed: 5.5
                stations:
                  - name: A
                    camera: "1.25 2 3 4 5"
                    npc: "1 2 3 4"
                    via: ["1 2 3 0", "4 5 6 0"]
                    camera-via: ["7 8 9 0"]
                    text: ["x"]
                    chat: ["c"]
                    voice: "block.note_block.pling 1 1"
                    sounds: ["block.bell.use 1 1"]
                    fly-ms: 1500
                    hold-ms: 2500
                """, new ArrayList<>());
        TourConfig again = parse(config.write().saveToString(), new ArrayList<>());
        assertEquals(config, again);
        assertEquals(5.5D, again.walkSpeed());
    }

    @Test
    void walkSpeedIsClamped() {
        assertEquals(20.0D, parse("walk-speed: 99", new ArrayList<>()).walkSpeed());
        assertEquals(0.5D, parse("walk-speed: 0", new ArrayList<>()).walkSpeed());
    }

    @Test
    void editsKeepTheOrderAndBounds() {
        TourConfig config = TourConfig.empty();
        Station a = new Station("a", new Station.Spot(0, 0, 0, 0, 0), null, List.of(), List.of(), List.of(), List.of(), List.of(),
                null,
                1000, 1000);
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

    @Test
    void brokenFileIsNeverOverwritten(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("tour.yml");
        String broken = "stations:\n  - name: \"spawn\n";
        Files.writeString(file, broken);
        TourConfig next = parse("enabled: true", new ArrayList<>());
        assertThrows(IOException.class, () -> next.store(file));
        assertEquals(broken, Files.readString(file));
        Files.writeString(file, "enabled: false");
        next.store(file);
        assertTrue(Files.readString(file).contains("enabled: true"));
    }

    @Test
    void aFailedWriteKeepsTheOldFile(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("tour.yml");
        Files.writeString(file, "enabled: false\n");
        Files.createDirectory(folder.resolve("tour.yml.tmp"));
        TourConfig next = parse("enabled: true", new ArrayList<>());
        assertThrows(IOException.class, () -> next.store(file));
        assertEquals("enabled: false\n", Files.readString(file));
    }
}
