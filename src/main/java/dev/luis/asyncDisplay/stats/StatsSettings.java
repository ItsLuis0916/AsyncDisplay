package dev.luis.asyncDisplay.stats;

import org.bukkit.configuration.ConfigurationSection;

public record StatsSettings(boolean enabled, int keepDays, double lookRange, double lookPadding, int lookTicks,
                            long saveSeconds, int top) {

    public static final int WEEK = 7;

    public static StatsSettings read(ConfigurationSection config) {
        if (config == null) return new StatsSettings(true, 30, 12.0D, 0.25D, 10, 60L, 10);
        return new StatsSettings(config.getBoolean("enabled", true),
                Math.max(WEEK, config.getInt("keep-days", 30)),
                Math.max(1.0D, config.getDouble("look-range", 12.0D)),
                Math.max(0.0D, config.getDouble("look-padding", 0.25D)),
                Math.max(1, config.getInt("look-ticks", 10)),
                Math.max(5L, config.getLong("save-seconds", 60L)),
                Math.max(1, config.getInt("top", 10)));
    }
}
