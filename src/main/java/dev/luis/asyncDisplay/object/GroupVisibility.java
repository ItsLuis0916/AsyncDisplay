package dev.luis.asyncDisplay.object;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class GroupVisibility {

    public record Rule(boolean visible, GroupSchedule schedule) {

        public static final Rule DEFAULT = new Rule(true, GroupSchedule.NONE);

        public boolean shown(LocalDateTime now) {
            return visible && (schedule.empty() || schedule.matches(now));
        }

        public boolean plain() {
            return visible && schedule.empty();
        }
    }

    private final Path file;
    private final Clock clock;
    private final Consumer<String> warn;
    private final Consumer<Predicate<DisplayObject>> apply;
    private volatile Map<String, Rule> rules = Map.of();
    private volatile Set<String> hidden = Set.of();
    private final Map<DisplayObject, String> groups = new ConcurrentHashMap<>();
    private long modified = Long.MIN_VALUE;

    public GroupVisibility(Path file, Clock clock, Consumer<String> warn, Consumer<Predicate<DisplayObject>> apply) {
        this.file = file;
        this.clock = clock;
        this.warn = warn;
        this.apply = apply;
    }

    public Rule rule(String group) {
        return rules.getOrDefault(group, Rule.DEFAULT);
    }

    public Map<String, Rule> rules() {
        return rules;
    }

    public boolean hidden(String group) {
        return !group.isEmpty() && hidden.contains(group);
    }

    public boolean shown(DisplayObject object) {
        Set<String> current = hidden;
        return current.isEmpty() || !current.contains(groups.computeIfAbsent(object, key -> Groups.of(key.config())));
    }

    public boolean anyHidden() {
        return !hidden.isEmpty();
    }

    public synchronized void load() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            modified = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : Long.MIN_VALUE;
            if (Files.exists(file)) yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException exception) {
            warn.accept(String.valueOf(exception.getMessage()));
            return;
        }
        Map<String, Rule> read = new TreeMap<>();
        for (String group : yaml.getKeys(false)) {
            ConfigurationSection section = yaml.getConfigurationSection(group);
            String name = Groups.clean(group);
            if (section == null || name.isEmpty()) continue;
            Rule rule = new Rule(section.getBoolean("visible", true),
                    GroupSchedule.read(section.getConfigurationSection("schedule")));
            if (!rule.plain()) read.put(name, rule);
        }
        rules = Map.copyOf(read);
    }

    public synchronized boolean reloadIfChanged() {
        try {
            long now = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : Long.MIN_VALUE;
            if (now == modified) return false;
        } catch (IOException exception) {
            return false;
        }
        load();
        return true;
    }

    public synchronized void set(String group, Rule rule) {
        Map<String, Rule> next = new TreeMap<>(rules);
        if (rule.plain()) next.remove(group);
        else next.put(group, rule);
        rules = Map.copyOf(next);
        refresh();
    }

    public synchronized boolean refresh() {
        LocalDateTime now = LocalDateTime.now(clock);
        groups.clear();
        Set<String> next = new HashSet<>();
        for (Map.Entry<String, Rule> entry : rules.entrySet()) {
            if (!entry.getValue().shown(now)) next.add(entry.getKey());
        }
        boolean changed = !next.equals(hidden);
        hidden = Set.copyOf(next);
        apply.accept(hidden.isEmpty() ? null : this::shown);
        return changed;
    }

    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, Rule> entry : new TreeMap<>(rules).entrySet()) {
            ConfigurationSection section = yaml.createSection(entry.getKey());
            section.set("visible", entry.getValue().visible());
            GroupSchedule schedule = entry.getValue().schedule();
            if (!schedule.empty()) schedule.write(section.createSection("schedule"));
        }
        try {
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            modified = Files.getLastModifiedTime(file).toMillis();
        } catch (IOException exception) {
            warn.accept(String.valueOf(exception.getMessage()));
        }
    }
}
