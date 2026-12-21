package dev.luis.asyncDisplay.tour;

import org.bukkit.configuration.ConfigurationSection;

public record Tuning(int hintTicks, double fastFactor, int exitFlyMillis,
                     double lookReturnMillis, double startForward, long typeStepMillis,
                     double bubbleHeight, float bubbleScale, double bubblePerBlock, int bubbleWidth, int bubbleBackground,
                     String npcSkin, String wordSound, double lookAheadMillis,
                     double bubbleCharWidth, int bubbleMaxWidth, boolean cameraView,
                     double talkStart, double maxFlyDistance,
                     double lookBreakDegrees, int idleSeconds) {

    public static Tuning read(ConfigurationSection root) {
        return read(root, Bubble.NONE);
    }

    public static Tuning read(ConfigurationSection root, Bubble over) {
        ConfigurationSection tour = root == null ? null : root.getConfigurationSection("tour");
        if (tour == null) tour = new org.bukkit.configuration.file.YamlConfiguration();
        return new Tuning(Math.max(5, tour.getInt("hint-interval-ticks", 30)),
                Math.max(1.0D, tour.getDouble("fast-factor", 3.0D)),
                Math.max(100, tour.getInt("exit-fly-millis", 900)),
                Math.max(1.0D, tour.getDouble("look-return-millis", 450.0D)),
                tour.getDouble("start-forward", 0.0D),
                Math.max(5L, tour.getLong("type-step-millis", 45L)),
                pick(over.height(), tour.getDouble("bubble.height", 0.25D)),
                (float) Math.max(0.1D, pick(over.scale(), tour.getDouble("bubble.scale", 1.7D))),
                Math.max(0.0D, pick(over.perBlock(), tour.getDouble("bubble.scale-per-block", 0.2D))),
                Math.max(20, tour.getInt("bubble.line-width", 160)),
                argb(over.background() != null ? over.background() : tour.getString("bubble.background", "55000000")),
                tour.getString("npc.skin", ""), tour.getString("sounds.word", ""),
                Math.max(0.0D, tour.getDouble("look-ahead-millis", 700.0D)),
                Math.max(1.0D, tour.getDouble("bubble.char-width", 5.6D)),
                Math.max(40, tour.getInt("bubble.max-width", 220)),
                tour.getBoolean("camera-view", true),
                Math.max(0.0D, Math.min(1.0D, tour.getDouble("talk-start", 0.6D))),
                Math.max(0.0D, tour.getDouble("max-fly-distance", 80.0D)),
                Math.max(0.5D, tour.getDouble("look-break-degrees", 4.0D)),
                Math.max(10, tour.getInt("idle-seconds", 120)));
    }


    private static double pick(Double over, double base) {
        return over == null ? base : over;
    }

    static int argb(String raw) {
        try {
            return (int) Long.parseLong(raw.replace("#", "").trim(), 16);
        } catch (NumberFormatException exception) {
            return 0x55000000;
        }
    }
}
