package dev.luis.asyncDisplay.profile;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

public record ProfileSettings(boolean enabled, double reach, long flipMillis, long cooldownMillis, long timeoutMillis,
                              double leaveDistance, List<String> lines, String empty, List<String> unusable,
                              double textScale, double hoverScale, String hoverColor, boolean hoverBold,
                              String hoverPrefix, String hoverSuffix,
                              String hoverSound, String clickSound, String backText, String backHoverColor,
                              double backHalfWidth, double backScale, int backBackground, double npcScale,
                              double npcLookRadius, double npcGap, String npcPrefix) {

    public static final String ROOT = "profile";

    public static ProfileSettings read(ConfigurationSection file) {
        ConfigurationSection root = file == null ? null : file.getConfigurationSection(ROOT);
        if (root == null) root = new org.bukkit.configuration.MemoryConfiguration();
        List<String> lines = root.getStringList("lines");
        return new ProfileSettings(root.getBoolean("enabled", true),
                Math.max(1.0D, root.getDouble("reach", 8.0D)),
                Math.max(100L, root.getLong("flip-millis", 450L)),
                Math.max(0L, root.getLong("click-cooldown-millis", 300L)),
                Math.max(0L, root.getLong("timeout-seconds", 30L)) * 1000L,
                Math.max(1.0D, root.getDouble("leave-distance", 12.0D)),
                lines.isEmpty() ? List.of("<white>{name}") : List.copyOf(lines),
                root.getString("empty", "<dark_gray>-"),
                List.copyOf(root.getStringList("unusable-names")),
                Math.max(0.2D, root.getDouble("text-scale", 1.0D)),
                Math.max(1.0D, root.getDouble("hover.scale", 1.15D)),
                root.getString("hover.color", "#FFF874"),
                root.getBoolean("hover.bold", false),
                root.getString("hover.prefix", "▶ "),
                root.getString("hover.suffix", " ◀"),
                root.getString("hover.sound", "block.note_block.hat 0.4 1.8"),
                root.getString("click.sound", "ui.button.click 0.5 1.4"),
                root.getString("back.text", "<gray>◀ Back"),
                root.getString("back.hover-color", "#FFF874"),
                Math.max(0.1D, root.getDouble("back.half-width", 0.7D)),
                Math.max(0.2D, root.getDouble("back.scale", 1.0D)),
                argb(root.getString("back.background", "transparent")),
                Math.max(0.1D, root.getDouble("npc.scale", 0.75D)),
                Math.max(1.0D, root.getDouble("npc.look-radius", 12.0D)),
                Math.max(0.0D, root.getDouble("npc.gap", 0.15D)),
                root.getString("npc.prefix", "profile-"));
    }

    public static int argb(String raw) {
        if (raw == null) return 0;
        String text = raw.trim();
        if (text.equalsIgnoreCase("transparent") || text.isEmpty()) return 0;
        if (text.startsWith("#")) text = text.substring(1);
        try {
            long value = Long.parseLong(text, 16);
            if (text.length() <= 6) value |= 0xFF000000L;
            return (int) value;
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}
