package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public record TourConfig(boolean enabled, boolean onFirstJoin, int joinDelayTicks, String world, double walkSpeed,
                         List<Station> stations, Bubble bubble) {

    public static final int DEFAULT_FLY = 2500;
    public static final int DEFAULT_HOLD = 1500;
    public static final double DEFAULT_WALK = 4.3D;

    public TourConfig {
        stations = List.copyOf(stations);
        bubble = bubble == null ? Bubble.NONE : bubble;
    }

    public static TourConfig empty() {
        return new TourConfig(false, true, 60, "", DEFAULT_WALK, List.of(), Bubble.NONE);
    }

    public static TourConfig parse(ConfigurationSection root, Consumer<String> note) {
        if (root == null) return empty();
        List<Station> stations = new ArrayList<>();
        List<?> raw = root.getList("stations", List.of());
        int index = 0;
        for (Object entry : raw) {
            index++;
            Station station = station(entry, index, note);
            if (station != null) stations.add(station);
        }
        return new TourConfig(root.getBoolean("enabled", false), root.getBoolean("on-first-join", true),
                Math.max(0, root.getInt("join-delay-ticks", 60)), root.getString("world", ""),
                Math.max(0.5D, Math.min(20.0D, root.getDouble("walk-speed", DEFAULT_WALK))), stations,
                Bubble.parse(root.getConfigurationSection("bubble")));
    }

    private static Station station(Object entry, int index, Consumer<String> note) {
        if (!(entry instanceof Map<?, ?> map)) {
            note.accept("station " + index + " is not a map");
            return null;
        }
        String name = map.get("name") == null ? "station-" + index : String.valueOf(map.get("name"));
        Station.Spot camera = Station.Spot.parse(map.get("camera"));
        if (camera == null) {
            note.accept("station " + index + " (" + name + ") has no valid camera point");
            return null;
        }
        Station.Spot npc = Station.Spot.parse(map.get("npc"));
        if (npc == null && map.get("npc") != null) {
            note.accept("station " + index + " (" + name + ") has an invalid npc point, using none");
        }
        return new Station(name, camera, npc, spots(map.get("via"), index, name, note),
                spots(map.get("camera-via"), index, name, note), lines(map.get("text")), lines(map.get("sounds")),
                lines(map.get("chat")),
                map.get("voice") == null ? null : String.valueOf(map.get("voice")),
                millis(map.get("fly-ms"), DEFAULT_FLY, Station.MIN_FLY), millis(map.get("hold-ms"), DEFAULT_HOLD, 0));
    }

    private static List<Station.Spot> spots(Object raw, int index, String name, Consumer<String> note) {
        List<Station.Spot> spots = new ArrayList<>();
        if (!(raw instanceof List<?> list)) return spots;
        for (Object item : list) {
            Station.Spot spot = Station.Spot.parse(item);
            if (spot == null) note.accept("station " + index + " (" + name + ") has an invalid via point, skipped");
            else spots.add(spot);
        }
        return spots;
    }

    private static String text(Object raw) {
        return raw == null ? "" : String.valueOf(raw);
    }

    private static List<String> lines(Object raw) {
        if (raw == null) return List.of();
        if (raw instanceof List<?> list) {
            List<String> lines = new ArrayList<>();
            for (Object item : list) {
                if (item != null && !String.valueOf(item).isBlank()) lines.add(String.valueOf(item));
            }
            return lines;
        }
        String single = String.valueOf(raw);
        return single.isBlank() ? List.of() : List.of(single);
    }

    private static int millis(Object raw, int fallback, int min) {
        if (!(raw instanceof Number number)) return fallback;
        return (int) Math.max(min, Math.min(Station.MAX_MILLIS, number.longValue()));
    }

    public void store(Path file) throws IOException {
        if (Files.isRegularFile(file)) {
            try {
                new YamlConfiguration().load(file.toFile());
            } catch (InvalidConfigurationException exception) {
                throw new IOException(file.getFileName() + " is not readable", exception);
            }
        }
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, write().saveToString());
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public YamlConfiguration write() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("enabled", enabled);
        yaml.set("on-first-join", onFirstJoin);
        yaml.set("join-delay-ticks", joinDelayTicks);
        yaml.set("world", world);
        yaml.set("walk-speed", walkSpeed);
        bubble.write(yaml);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Station station : stations) {
            Map<String, Object> map = new java.util.LinkedHashMap<>();
            map.put("name", station.name());
            map.put("camera", station.camera().write(true));
            if (station.npc() != null) map.put("npc", station.npc().write(false));
            if (!station.via().isEmpty()) map.put("via", station.via().stream().map(spot -> spot.write(false)).toList());
            if (!station.flyVia().isEmpty()) {
                map.put("camera-via", station.flyVia().stream().map(spot -> spot.write(false)).toList());
            }
            map.put("text", station.text());
            if (!station.chat().isEmpty()) map.put("chat", station.chat());
            if (!station.sounds().isEmpty()) map.put("sounds", station.sounds());
            if (station.voice() != null) map.put("voice", station.voice());
            map.put("fly-ms", station.flyMillis());
            map.put("hold-ms", station.holdMillis());
            list.add(map);
        }
        yaml.set("stations", list);
        return yaml;
    }

    public TourConfig with(boolean enabled, boolean onFirstJoin, int joinDelayTicks, String world) {
        return new TourConfig(enabled, onFirstJoin, Math.max(0, joinDelayTicks), world, walkSpeed, stations, bubble);
    }

    public TourConfig withBubble(Bubble next) {
        return new TourConfig(enabled, onFirstJoin, joinDelayTicks, world, walkSpeed, stations, next);
    }

    public TourConfig with(List<Station> next) {
        return new TourConfig(enabled, onFirstJoin, joinDelayTicks, world, walkSpeed, next, bubble);
    }

    public TourConfig add(Station station) {
        List<Station> next = new ArrayList<>(stations);
        next.add(station);
        return with(next);
    }

    public TourConfig replace(int index, Station station) {
        if (index < 0 || index >= stations.size()) return this;
        List<Station> next = new ArrayList<>(stations);
        next.set(index, station);
        return with(next);
    }

    public TourConfig remove(int index) {
        if (index < 0 || index >= stations.size()) return this;
        List<Station> next = new ArrayList<>(stations);
        next.remove(index);
        return with(next);
    }

    public TourConfig move(int index, int direction) {
        int to = index + direction;
        if (index < 0 || index >= stations.size() || to < 0 || to >= stations.size()) return this;
        List<Station> next = new ArrayList<>(stations);
        Collections.swap(next, index, to);
        return with(next);
    }

    public String freshName() {
        for (int number = stations.size() + 1; ; number++) {
            String candidate = "station-" + number;
            boolean taken = false;
            for (Station station : stations) taken |= station.name().equals(candidate);
            if (!taken) return candidate;
        }
    }
}
