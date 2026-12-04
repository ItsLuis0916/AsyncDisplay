package dev.luis.asyncDisplay.npc;

import dev.luis.asyncDisplay.interact.ClickCommand;
import dev.luis.asyncDisplay.render.DisplayStyle;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public record NpcSpec(String entity,
                      SkinSource skin,
                      List<String> name,
                      DisplayStyle style,
                      Map<String, String> equipment,
                      NpcPose pose,
                      boolean glowing,
                      String glowColor,
                      boolean look,
                      double lookRadius,
                      boolean lookBody,
                      List<ClickCommand> left,
                      List<ClickCommand> right,
                      long cooldownMillis,
                      List<WalkPath.Point> points,
                      double speed,
                      WalkPath.Mode mode,
                      Emote idle,
                      long idleMillis,
                      double width,
                      double height,
                      boolean bedrockVisible,
                      List<String> bedrockText,
                      IdlePool pool) {

    public static final List<String> SLOTS =
            List.of("main-hand", "off-hand", "helmet", "chestplate", "leggings", "boots");

    public static NpcSpec read(ConfigurationSection root, float defaultViewDistance, double defaultSpeed,
                               long defaultCooldown) {
        Map<String, String> equipment = new LinkedHashMap<>();
        for (String slot : SLOTS) {
            String item = root.getString("equipment." + slot, "");
            if (!item.isBlank()) equipment.put(slot, item);
        }
        SkinSource skin = SkinSource.parse(root.getString("skin", ""));
        return new NpcSpec(
                root.getString("entity", "minecraft:player"),
                skin == null ? SkinSource.NONE : skin,
                lines(root, "name"),
                DisplayStyle.read(root, defaultViewDistance),
                equipment,
                parse(NpcPose.class, root.getString("pose"), NpcPose.STANDING),
                root.getBoolean("glow.enabled", false),
                root.getString("glow.color", "white").toLowerCase(Locale.ROOT),
                root.getBoolean("look.enabled", false),
                Math.max(0.5D, root.getDouble("look.radius", 6.0D)),
                root.getString("look.mode", "HEAD").equalsIgnoreCase("BODY"),
                commands(root, "actions.left"),
                commands(root, "actions.right"),
                Math.max(0L, root.getLong("actions.cooldown-millis", defaultCooldown)),
                lines(root, "path.points").stream().map(WalkPath::parse).filter(Objects::nonNull).toList(),
                Math.max(0.05D, root.getDouble("path.speed", defaultSpeed)),
                parse(WalkPath.Mode.class, root.getString("path.mode"), WalkPath.Mode.LOOP),
                Emote.parse(root.getString("emote.idle")),
                Math.max(1L, root.getLong("emote.idle-seconds", 10L)) * 1000L,
                root.getDouble("hitbox.width", 0.0D),
                root.getDouble("hitbox.height", 0.0D),
                root.getBoolean("bedrock.visible", true),
                lines(root, "bedrock.text"),
                IdlePool.read(root));
    }

    public double bodyHeight(double typeHeight, double poseFactor) {
        return height > 0.0D ? height : typeHeight * poseFactor;
    }

    public static double nameLift(double height, double seatedHeight, double scale, boolean seated) {
        return seated ? (seatedHeight - height) * scale : 0.0D;
    }

    public static double nameTop(double height, double gap, int lines, double row, double scale) {
        return lines == 0 ? 0.0D : (height + lines * row) * scale + gap;
    }

    public static float grow(float from, float to, int tick, int ticks) {
        if (tick >= ticks) return to;
        double t = Math.max(0, tick) / (double) ticks;
        return (float) (from + (to - from) * (1.0D - Math.cos(Math.PI * t)) / 2.0D);
    }

    public static int followTicks(boolean rig, int rigTicks, float factor, float followed, int moveTicks) {
        if (rig) return rigTicks;
        return factor == followed ? moveTicks : 0;
    }

    public boolean clickable() {
        return !left.isEmpty() || !right.isEmpty();
    }

    private static List<String> lines(ConfigurationSection root, String path) {
        if (root.get(path) instanceof String single) return List.of(single);
        return root.getStringList(path);
    }

    private static List<ClickCommand> commands(ConfigurationSection root, String path) {
        return lines(root, path).stream().map(ClickCommand::parse).filter(Objects::nonNull).toList();
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, E fallback) {
        if (raw == null) return fallback;
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
