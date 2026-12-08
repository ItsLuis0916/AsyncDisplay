package dev.luis.asyncDisplay.life;

import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.Map;

public record LifeSettings(int lookTicks,
                           int nearTicks,
                           int cellSize,
                           int maxReactions,
                           double lookRange,
                           double holdPadding,
                           double charWidth,
                           double minWidth,
                           double nearRadius,
                           double hysteresis,
                           double idleRadius,
                           long idleEveryMillis,
                           long durationMillis,
                           double popScale,
                           double bobHeight,
                           long bobPeriodMillis,
                           long spinPeriodMillis,
                           int particleCount,
                           int transitionTicks,
                           int motionTicks,
                           int bobSegments,
                           int spinSegments,
                           int attributeScaleTicks,
                           long commandCooldownMillis,
                           String glowColor,
                           int glowTextAlpha,
                           boolean glowTextTint,
                           Map<Integer, Integer> glyphWidths,
                           Motion motion,
                           double idleDistance,
                           double clickRange,
                           long hudMillis,
                           long hudRefreshMillis) {

    public record Motion(double pulseScale, long pulsePeriodMillis, double swayAngle, long swayPeriodMillis,
                         double floatHeight, double floatAngle, long floatPeriodMillis, double shakeAngle,
                         long shakePeriodMillis, long shakeDurationMillis, double bounceHeight,
                         long bouncePeriodMillis, long bounceDurationMillis, int segments) {

        static Motion read(ConfigurationSection file) {
            String root = "life.motion.";
            return new Motion(
                    file.getDouble(root + "pulse.scale", 1.08D),
                    Math.max(200L, file.getLong(root + "pulse.period-millis", 1800L)),
                    file.getDouble(root + "sway.angle", 6.0D),
                    Math.max(200L, file.getLong(root + "sway.period-millis", 3600L)),
                    file.getDouble(root + "float.height", 0.12D),
                    file.getDouble(root + "float.angle", 3.0D),
                    Math.max(200L, file.getLong(root + "float.period-millis", 4400L)),
                    file.getDouble(root + "shake.angle", 9.0D),
                    Math.max(100L, file.getLong(root + "shake.period-millis", 300L)),
                    Math.max(100L, file.getLong(root + "shake.duration-millis", 600L)),
                    file.getDouble(root + "bounce.height", 0.25D),
                    Math.max(100L, file.getLong(root + "bounce.period-millis", 450L)),
                    Math.max(100L, file.getLong(root + "bounce.duration-millis", 1350L)),
                    Math.max(4, file.getInt(root + "segments", 16)));
        }
    }

    public static LifeSettings read(ConfigurationSection file) {
        return new LifeSettings(
                Math.max(1, file.getInt("life.look-ticks", 2)),
                Math.max(1, file.getInt("life.near-ticks", 5)),
                Math.max(4, file.getInt("life.cell-size", 16)),
                Math.max(1, Math.min(Long.SIZE, file.getInt("life.max-reactions-per-object", 32))),
                Math.max(0.5D, file.getDouble("life.look.range", 4.5D)),
                Math.max(0.0D, file.getDouble("life.look.hold-padding", 0.15D)),
                Math.max(0.01D, file.getDouble("life.look.char-width", 0.15D)),
                Math.max(0.1D, file.getDouble("life.look.min-width", 0.5D)),
                Math.max(0.5D, file.getDouble("life.near.radius", 3.5D)),
                Math.max(0.0D, file.getDouble("life.near.hysteresis", 1.0D)),
                Math.max(0.5D, file.getDouble("life.idle.radius", 12.0D)),
                Math.max(50L, file.getLong("life.idle.every-millis", 10000L)),
                Math.max(50L, file.getLong("life.defaults.duration-millis", 1000L)),
                file.getDouble("life.defaults.pop-scale", 1.2D),
                file.getDouble("life.defaults.bob-height", 0.15D),
                Math.max(200L, file.getLong("life.defaults.bob-period-millis", 4000L)),
                Math.max(200L, file.getLong("life.defaults.spin-period-millis", 12000L)),
                Math.max(1, file.getInt("life.defaults.particle-count", 10)),
                Math.max(0, file.getInt("life.defaults.transition-ticks", 4)),
                Math.max(1, file.getInt("life.motion-step-ticks", 3)),
                Math.max(1, file.getInt("life.bob-segments", 12)),
                Math.max(1, file.getInt("life.spin-segments", 24)),

                Math.max(1, file.getInt("life.defaults.attribute-scale-ticks", 8)),
                Math.max(0L, file.getLong("life.command-cooldown-millis", 1000L)),
                file.getString("life.defaults.glow-color", "aqua"),
                Math.max(0, Math.min(255, file.getInt("life.glow-text.background-alpha", 48))),
                file.getBoolean("life.glow-text.tint-text", false),
                glyphs(file.getConfigurationSection("life.look.glyph-widths")),
                Motion.read(file),
                Math.max(0.0D, file.getDouble("render.animate-distance", 32.0D)),
                Math.max(0.5D, file.getDouble("life.click.range", 12.0D)),
                Math.max(500L, file.getLong("life.hud.show-millis", 3000L)),
                Math.max(250L, file.getLong("life.hud.refresh-millis", 2000L)));
    }

    private static Map<Integer, Integer> glyphs(ConfigurationSection section) {
        if (section == null) return Map.of();
        Map<Integer, Integer> widths = new HashMap<>();
        for (String width : section.getKeys(false)) {
            if (!width.matches("\\d{1,3}")) continue;
            section.getString(width, "").codePoints().forEach(code -> widths.put(code, Integer.parseInt(width)));
        }
        return Map.copyOf(widths);
    }
}
