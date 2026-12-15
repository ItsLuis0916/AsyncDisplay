package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.ConfigurationSection;

public record Tuning(int hintTicks, double fastFactor, long exitHoldMillis, int exitFlyMillis,
                     double lookReturnMillis, double startForward, long typeStepMillis, long pageGapMillis,
                     double bubbleHeight, float bubbleScale, double bubblePerBlock, int bubbleWidth, int bubbleBackground,
                     String npcSkin, String wordSound, int exitBarLength, double lookAheadMillis, int titleInTicks,
                     int titleStayTicks, int titleOutTicks, double bubbleCharWidth, int bubbleMaxWidth, boolean cameraView,
                     double bubbleLingerMillis, double talkStart, double maxFlyDistance,
                     double lookBreakDegrees, double bubbleTail, String bubbleTailText) {

    public static Tuning read(ConfigurationSection root) {
        ConfigurationSection tour = root == null ? null : root.getConfigurationSection("tour");
        if (tour == null) tour = new org.bukkit.configuration.file.YamlConfiguration();
        return new Tuning(Math.max(5, tour.getInt("hint-interval-ticks", 30)),
                Math.max(1.0D, tour.getDouble("fast-factor", 3.0D)),
                Math.max(50L, tour.getLong("exit-hold-millis", 600L)),
                Math.max(100, tour.getInt("exit-fly-millis", 900)),
                Math.max(1.0D, tour.getDouble("look-return-millis", 450.0D)),
                tour.getDouble("start-forward", 0.0D),
                Math.max(5L, tour.getLong("type-step-millis", 45L)),
                Math.max(0L, tour.getLong("page-gap-millis", 900L)),
                tour.getDouble("bubble.height", 3.0D),
                (float) Math.max(0.1D, tour.getDouble("bubble.scale", 2.0D)),
                Math.max(0.0D, tour.getDouble("bubble.scale-per-block", 0.2D)),
                Math.max(20, tour.getInt("bubble.line-width", 160)),
                argb(tour.getString("bubble.background", "FF16212B")),
                tour.getString("npc.skin", ""), tour.getString("sounds.word", ""),
                Math.max(3, tour.getInt("exit-bar-length", 8)),
                Math.max(0.0D, tour.getDouble("look-ahead-millis", 700.0D)),
                Math.max(0, tour.getInt("title.fade-in-ticks", 8)),
                Math.max(1, tour.getInt("title.stay-ticks", 100)),
                Math.max(0, tour.getInt("title.fade-out-ticks", 12)),
                Math.max(1.0D, tour.getDouble("bubble.char-width", 5.6D)),
                Math.max(40, tour.getInt("bubble.max-width", 420)),
                tour.getBoolean("camera-view", true),
                Math.max(0.0D, tour.getDouble("bubble.linger-millis", 3000.0D)),
                Math.max(0.0D, Math.min(1.0D, tour.getDouble("talk-start", 0.6D))),
                Math.max(0.0D, tour.getDouble("max-fly-distance", 80.0D)),
                Math.max(0.5D, tour.getDouble("look-break-degrees", 4.0D)),
                tour.getDouble("bubble.tail-offset", 1.0D),
                tour.getString("bubble.tail-text", "▼"));
    }

    static int argb(String raw) {
        try {
            return (int) Long.parseLong(raw.replace("#", "").trim(), 16);
        } catch (NumberFormatException exception) {
            return 0xFF16212B;
        }
    }
}
