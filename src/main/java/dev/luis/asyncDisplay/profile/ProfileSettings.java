package dev.luis.asyncDisplay.profile;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

public record ProfileSettings(boolean enabled, double reach, long flipMillis, long cooldownMillis, long timeoutMillis,
                              double leaveDistance, List<String> lines, String empty, List<String> unusable,
                              double textScale, double hoverScale, String hoverColor, boolean hoverBold,
                              String hoverPrefix, String hoverSuffix,
                              String hoverSound, String clickSound, String backText, String backHoverColor,
                              double npcScale, double npcLookRadius, double npcGap, String npcPrefix,
                              boolean npcGrow, boolean npcRig, List<?> npcEmotes, String npcFallbackSkin,
                              ProfileLayout.Mode layout, double sideGap, double bottomGap) {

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
                Math.max(0.2D, root.getDouble("text-scale", 1.3D)),
                Math.max(1.0D, root.getDouble("hover.scale", 1.15D)),
                root.getString("hover.color", "#FFF874"),
                root.getBoolean("hover.bold", false),
                root.getString("hover.prefix", "▶ "),
                root.getString("hover.suffix", " ◀"),
                root.getString("hover.sound", "block.note_block.hat 0.4 1.8"),
                root.getString("click.sound", "ui.button.click 0.5 1.4"),
                root.getString("back.text", "<gray>◀ Back"),
                root.getString("back.hover-color", "#FFF874"),
                Math.max(0.1D, root.getDouble("npc.scale", 1.3D)),
                Math.max(1.0D, root.getDouble("npc.look-radius", 12.0D)),
                Math.max(0.0D, root.getDouble("npc.gap", 0.15D)),
                root.getString("npc.prefix", "profile-"),
                root.getBoolean("npc.grow", true),
                root.getBoolean("npc.rig", true),
                root.getList("npc.emotes", List.of("wave", "cheer", "bow", "clap", "flex", "dab", "laugh")),
                root.getString("npc.fallback-skin", "MHF_Steve"),
                "stacked".equalsIgnoreCase(root.getString("layout", "side"))
                        ? ProfileLayout.Mode.STACKED : ProfileLayout.Mode.SIDE,
                Math.max(0.0D, root.getDouble("side-gap", 1.4D)),
                root.getDouble("bottom-gap", 0.15D));
    }
}
