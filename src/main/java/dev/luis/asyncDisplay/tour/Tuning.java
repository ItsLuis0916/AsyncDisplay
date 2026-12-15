package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.ConfigurationSection;

public record Tuning(int hintTicks, double fastFactor, long debounceMillis, long exitHoldMillis, int exitFlyMillis,
                     double lookReturnMillis, double startForward, long typeStepMillis, long pageGapMillis,
                     double bubbleHeight, float bubbleScale, double bubblePerBlock, int bubbleWidth, int bubbleBackground,
                     String npcSkin, String wordSound, int exitBarLength) {

    public static Tuning read(ConfigurationSection root) {
        ConfigurationSection tour = root == null ? null : root.getConfigurationSection("tour");
        if (tour == null) tour = new org.bukkit.configuration.file.YamlConfiguration();
        return new Tuning(Math.max(5, tour.getInt("hint-interval-ticks", 30)),
                Math.max(1.0D, tour.getDouble("fast-factor", 3.0D)),
                Math.max(0L, tour.getLong("debounce-millis", 250L)),
                Math.max(50L, tour.getLong("exit-hold-millis", 600L)),
                Math.max(100, tour.getInt("exit-fly-millis", 900)),
                Math.max(1.0D, tour.getDouble("look-return-millis", 450.0D)),
                tour.getDouble("start-forward", 0.2D),
                Math.max(5L, tour.getLong("type-step-millis", 45L)),
                Math.max(0L, tour.getLong("page-gap-millis", 900L)),
                tour.getDouble("bubble.height", 2.45D),
                (float) Math.max(0.1D, tour.getDouble("bubble.scale", 1.5D)),
                Math.max(0.0D, tour.getDouble("bubble.scale-per-block", 0.15D)),
                Math.max(20, tour.getInt("bubble.line-width", 220)),
                argb(tour.getString("bubble.background", "B0101820")),
                tour.getString("npc.skin", ""), tour.getString("sounds.word", ""),
                Math.max(3, tour.getInt("exit-bar-length", 8)));
    }

    static int argb(String raw) {
        try {
            return (int) Long.parseLong(raw.replace("#", "").trim(), 16);
        } catch (NumberFormatException exception) {
            return 0xB0101820;
        }
    }
}
