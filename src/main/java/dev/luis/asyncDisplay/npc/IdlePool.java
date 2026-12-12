package dev.luis.asyncDisplay.npc;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record IdlePool(List<Entry> entries, long minMillis, long maxMillis) {

    public record Entry(Emote emote, double weight) {
    }

    private static final String PATH = "emote.idle-pool";
    private static final String SPLIT = ":";
    private static final long SECOND = 1000L;

    public static IdlePool read(ConfigurationSection root) {
        ConfigurationSection section = root.getConfigurationSection(PATH);
        if (section == null) return null;
        IdlePool picks = of(section.getList("emotes", List.of()));
        if (picks == null) return null;
        List<Double> gap = section.getDoubleList("gap-seconds");
        double min = gap.isEmpty() ? section.getDouble("gap-seconds", 8.0D) : gap.get(0);
        double max = gap.size() > 1 ? gap.get(1) : min;
        long low = Math.max(SECOND, Math.round(Math.min(min, max) * SECOND));
        long high = Math.max(low, Math.round(Math.max(min, max) * SECOND));
        return new IdlePool(picks.entries, low, high);
    }

    public static IdlePool of(List<?> raw) {
        List<Entry> entries = new ArrayList<>();
        for (Object item : raw) {
            Entry entry = entry(item);
            if (entry != null) entries.add(entry);
        }
        return entries.isEmpty() ? null : new IdlePool(List.copyOf(entries), 0L, 0L);
    }

    private static Entry entry(Object raw) {
        String name;
        double weight = 1.0D;
        if (raw instanceof Map<?, ?> map) {
            Object emote = map.get("emote");
            name = emote == null ? null : emote.toString();
            if (map.get("weight") instanceof Number number) weight = number.doubleValue();
        } else if (raw != null) {
            String[] parts = raw.toString().split(SPLIT, 2);
            name = parts[0];
            if (parts.length > 1) {
                try {
                    weight = Double.parseDouble(parts[1].trim());
                } catch (NumberFormatException exception) {
                    return null;
                }
            }
        } else {
            return null;
        }
        Emote emote = Emote.parse(name);
        if (emote == null || !Double.isFinite(weight) || weight <= 0.0D) return null;
        return new Entry(emote, weight);
    }

    public Emote pick(double roll) {
        double total = 0.0D;
        for (Entry entry : entries) total += entry.weight();
        double target = Math.max(0.0D, Math.min(1.0D, roll)) * total;
        for (Entry entry : entries) {
            target -= entry.weight();
            if (target < 0.0D) return entry.emote();
        }
        return entries.get(entries.size() - 1).emote();
    }

    public long gap(double roll) {
        return minMillis + Math.round((maxMillis - minMillis) * Math.max(0.0D, Math.min(1.0D, roll)));
    }
}
