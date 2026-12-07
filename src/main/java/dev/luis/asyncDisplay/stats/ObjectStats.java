package dev.luis.asyncDisplay.stats;

import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.Consumer;

public final class ObjectStats {

    public record Numbers(long looks, long clicks, long players) {

        public boolean empty() {
            return looks == 0L && clicks == 0L;
        }
    }

    public record Summary(Numbers today, Numbers week, Numbers total) {
    }

    public record Ranked(String name, Summary summary) {
    }

    private static final String TOTAL = "total.yml";
    private static final String SUFFIX = ".yml";

    private static class Count {
        final AtomicLong looks = new AtomicLong();
        final AtomicLong clicks = new AtomicLong();
    }

    private static final class Day extends Count {
        private final Set<Integer> players = ConcurrentHashMap.newKeySet();
    }

    private static final class Total extends Count {
        private final Uniques players;

        private Total(Uniques players) {
            this.players = players;
        }
    }

    private final Path folder;
    private final Supplier<StatsSettings> settings;
    private final Clock clock;
    private final Consumer<String> warn;
    private final Map<Long, Map<String, Day>> days = new ConcurrentHashMap<>();
    private final Map<String, Total> totals = new ConcurrentHashMap<>();
    private final Set<Long> dirtyDays = ConcurrentHashMap.newKeySet();
    private volatile boolean dirtyTotals;
    private long pruned = Long.MIN_VALUE;
    private volatile Predicate<UUID> ignored = player -> false;

    public ObjectStats(Path folder, Supplier<StatsSettings> settings, Clock clock, Consumer<String> warn) {
        this.folder = folder;
        this.settings = settings;
        this.clock = clock;
        this.warn = warn;
    }

    public void ignore(Predicate<UUID> who) {
        ignored = who == null ? player -> false : who;
    }

    public void forget(String root) {
        if (totals.remove(root) != null) dirtyTotals = true;
        for (Map.Entry<Long, Map<String, Day>> day : days.entrySet()) {
            if (day.getValue().remove(root) != null) dirtyDays.add(day.getKey());
        }
    }

    public StatsSettings settings() {
        return settings.get();
    }

    public boolean enabled() {
        return settings.get().enabled();
    }

    public void look(String root, UUID player) {
        count(root, player, true);
    }

    public void click(String root, UUID player) {
        count(root, player, false);
    }

    private void count(String root, UUID player, boolean look) {
        if (root == null || player == null || !enabled() || ignored.test(player)) return;
        long today = today();
        long hash = hash(player);
        Day day = days.computeIfAbsent(today, ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(root, ignored -> new Day());
        Total total = totals.computeIfAbsent(root, ignored -> new Total(new Uniques()));
        (look ? day.looks : day.clicks).incrementAndGet();
        (look ? total.looks : total.clicks).incrementAndGet();
        day.players.add((int) hash);
        total.players.add(hash);
        dirtyDays.add(today);
        dirtyTotals = true;
    }

    public Summary summary(String root) {
        long today = today();
        Numbers now = numbers(today, today, root);
        Numbers week = numbers(today - StatsSettings.WEEK + 1, today, root);
        Total total = totals.get(root);
        Numbers all = total == null ? new Numbers(0L, 0L, 0L)
                : new Numbers(Math.max(total.looks.get(), week.looks()), Math.max(total.clicks.get(), week.clicks()),
                Math.max(total.players.estimate(), week.players()));
        return new Summary(now, week, all);
    }

    private Numbers numbers(long from, long to, String root) {
        long looks = 0L;
        long clicks = 0L;
        Set<Integer> players = new HashSet<>();
        for (long day = from; day <= to; day++) {
            Map<String, Day> objects = days.get(day);
            Day counted = objects == null ? null : objects.get(root);
            if (counted == null) continue;
            looks += counted.looks.get();
            clicks += counted.clicks.get();
            players.addAll(counted.players);
        }
        return new Numbers(looks, clicks, players.size());
    }

    public List<Ranked> top(Collection<String> roots, int limit) {
        List<Ranked> ranked = new ArrayList<>();
        for (String root : roots) {
            Summary summary = summary(root);
            if (!summary.total().empty()) ranked.add(new Ranked(root, summary));
        }
        ranked.sort(Comparator.comparingLong((Ranked entry) -> entry.summary().week().looks()).reversed()
                .thenComparing(Comparator.comparingLong((Ranked entry) -> entry.summary().total().looks()).reversed())
                .thenComparing(Ranked::name));
        return ranked.size() > limit ? List.copyOf(ranked.subList(0, limit)) : ranked;
    }

    public static String root(DisplayObject object, Function<String, DisplayObject> lookup) {
        DisplayObject current = object;
        for (int depth = 0; depth < Attach.DEPTH; depth++) {
            if (current.type() != ObjectType.HOLOGRAM || !current.yaml().contains(Attach.KEY)) return current.name();
            Attach attach = Attach.read(current.config());
            if (attach == null || !Attach.linked(current.config())) return current.name();
            DisplayObject next = lookup.apply(attach.to());
            if (next == null || next.name().equals(object.name())) return current.name();
            current = next;
        }
        return current.name();
    }

    static long hash(UUID player) {
        long value = player.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ player.getLeastSignificantBits();
        value ^= value >>> 33;
        value *= 0xFF51AFD7ED558CCDL;
        value ^= value >>> 33;
        value *= 0xC4CEB9FE1A85EC53L;
        return value ^ value >>> 33;
    }

    private long today() {
        return LocalDate.now(clock).toEpochDay();
    }

    public synchronized void load() {
        days.clear();
        totals.clear();
        dirtyDays.clear();
        dirtyTotals = false;
        YamlConfiguration total = read(folder.resolve(TOTAL));
        for (String root : total.getKeys(false)) {
            ConfigurationSection section = total.getConfigurationSection(root);
            if (section == null) continue;
            Total counted = new Total(Uniques.decode(section.getString("players")));
            counted.looks.set(section.getLong("looks"));
            counted.clicks.set(section.getLong("clicks"));
            totals.put(root, counted);
        }
        long today = today();
        for (long day = today - StatsSettings.WEEK + 1; day <= today; day++) {
            YamlConfiguration file = read(dayFile(day));
            Map<String, Day> objects = new ConcurrentHashMap<>();
            for (String root : file.getKeys(false)) {
                ConfigurationSection section = file.getConfigurationSection(root);
                if (section == null) continue;
                Day counted = new Day();
                counted.looks.set(section.getLong("looks"));
                counted.clicks.set(section.getLong("clicks"));
                for (int player : unpack(section.getString("players"))) counted.players.add(player);
                objects.put(root, counted);
            }
            if (!objects.isEmpty()) days.put(day, objects);
        }
    }

    public synchronized void flush() {
        long today = today();
        try {
            for (Long day : List.copyOf(dirtyDays)) {
                dirtyDays.remove(day);
                Map<String, Day> objects = days.get(day);
                if (objects != null) write(dayFile(day), dayYaml(objects));
            }
            if (dirtyTotals) {
                dirtyTotals = false;
                write(folder.resolve(TOTAL), totalYaml());
            }
            if (pruned != today) {
                prune(today);
                pruned = today;
            }
        } catch (IOException exception) {
            warn.accept(String.valueOf(exception.getMessage()));
        }
    }

    private YamlConfiguration dayYaml(Map<String, Day> objects) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, Day> entry : objects.entrySet()) {
            Day day = entry.getValue();
            yaml.set(entry.getKey() + ".looks", day.looks.get());
            yaml.set(entry.getKey() + ".clicks", day.clicks.get());
            yaml.set(entry.getKey() + ".players", pack(day.players));
        }
        return yaml;
    }

    private YamlConfiguration totalYaml() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, Total> entry : totals.entrySet()) {
            Total total = entry.getValue();
            yaml.set(entry.getKey() + ".looks", total.looks.get());
            yaml.set(entry.getKey() + ".clicks", total.clicks.get());
            yaml.set(entry.getKey() + ".players", total.players.encode());
        }
        return yaml;
    }

    private void prune(long today) throws IOException {
        days.keySet().removeIf(day -> day <= today - StatsSettings.WEEK);
        if (!Files.isDirectory(folder)) return;
        long oldest = today - settings.get().keepDays();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + SUFFIX)) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.equals(TOTAL)) continue;
                try {
                    if (LocalDate.parse(name.substring(0, name.length() - SUFFIX.length())).toEpochDay() <= oldest) {
                        Files.deleteIfExists(file);
                    }
                } catch (DateTimeParseException ignored) {
                }
            }
        }
    }

    private Path dayFile(long day) {
        return folder.resolve(LocalDate.ofEpochDay(day) + SUFFIX);
    }

    private YamlConfiguration read(Path file) {
        YamlConfiguration yaml = new YamlConfiguration();
        if (!Files.isRegularFile(file)) return yaml;
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException exception) {
            warn.accept(file.getFileName() + ": " + exception.getMessage());
        }
        return yaml;
    }

    private void write(Path file, YamlConfiguration yaml) throws IOException {
        Files.createDirectories(folder);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static String pack(Collection<Integer> players) {
        int[] copy = players.stream().mapToInt(Integer::intValue).toArray();
        ByteBuffer buffer = ByteBuffer.allocate(copy.length * Integer.BYTES);
        for (int player : copy) buffer.putInt(player);
        return Base64.getEncoder().encodeToString(buffer.array());
    }

    static int[] unpack(String raw) {
        if (raw == null || raw.isEmpty()) return new int[0];
        try {
            ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(raw));
            int[] players = new int[buffer.remaining() / Integer.BYTES];
            for (int i = 0; i < players.length; i++) players[i] = buffer.getInt();
            return players;
        } catch (IllegalArgumentException exception) {
            return new int[0];
        }
    }
}
