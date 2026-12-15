package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public record TourConfig(boolean enabled, boolean onFirstJoin, int joinDelayTicks, String world,
                         List<Station> stations) {

    public static final int DEFAULT_FLY = 3500;
    public static final int DEFAULT_HOLD = 5000;

    public TourConfig {
        stations = List.copyOf(stations);
    }

    public static TourConfig empty() {
        return new TourConfig(false, true, 60, "", List.of());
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
                Math.max(0, root.getInt("join-delay-ticks", 60)), root.getString("world", ""), stations);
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
        return new Station(name, camera, npc, lines(map.get("text")), lines(map.get("sounds")),
                millis(map.get("fly-ms"), DEFAULT_FLY, Station.MIN_FLY), millis(map.get("hold-ms"), DEFAULT_HOLD, 0));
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

    public YamlConfiguration write() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("enabled", enabled);
        yaml.set("on-first-join", onFirstJoin);
        yaml.set("join-delay-ticks", joinDelayTicks);
        yaml.set("world", world);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Station station : stations) {
            Map<String, Object> map = new java.util.LinkedHashMap<>();
            map.put("name", station.name());
            map.put("camera", station.camera().write(true));
            if (station.npc() != null) map.put("npc", station.npc().write(false));
            map.put("text", station.text());
            if (!station.sounds().isEmpty()) map.put("sounds", station.sounds());
            map.put("fly-ms", station.flyMillis());
            map.put("hold-ms", station.holdMillis());
            list.add(map);
        }
        yaml.set("stations", list);
        return yaml;
    }

    public TourConfig with(boolean enabled, boolean onFirstJoin, int joinDelayTicks, String world) {
        return new TourConfig(enabled, onFirstJoin, Math.max(0, joinDelayTicks), world, stations);
    }

    public TourConfig with(List<Station> next) {
        return new TourConfig(enabled, onFirstJoin, joinDelayTicks, world, next);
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
