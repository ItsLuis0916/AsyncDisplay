package dev.luis.asyncDisplay.model;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

public final class BedrockView {

    public record Rules(double minSize, double maxSize, double minCoverage, List<String> unseen) {
    }

    public record Standin(int part, boolean block, Vector3f offset) {
    }

    private static final String NAMESPACE = "minecraft:";

    private BedrockView() {
    }

    public static List<Standin> select(List<ModelPart> parts, float yaw, float pitch, float scale, Rules rules,
                                       Predicate<String> isBlock) {
        List<Standin> result = new ArrayList<>();
        double total = 0.0D;
        double covered = 0.0D;
        for (int i = 0; i < parts.size(); i++) {
            ModelPart part = parts.get(i);
            Matrix4f placed = Matrices.placed(yaw, pitch, scale, part.matrix());
            double volume = Matrices.volume(placed);
            total += volume;
            if (part.kind() == ModelPart.Kind.TEXT) {
                result.add(new Standin(i, false, new Vector3f()));
                covered += volume;
                continue;
            }
            String key = key(part.content());
            if (unseen(key, rules.unseen()) || !isBlock.test(key) || !fits(placed, rules)) continue;
            float middle = part.kind() == ModelPart.Kind.BLOCK ? 0.5F : 0.0F;
            Vector3f offset = placed.transformPosition(new Vector3f(middle));
            offset.y -= 0.5F;
            result.add(new Standin(i, true, offset));
            covered += volume;
        }
        return total > 0.0D && covered / total >= rules.minCoverage() ? result : List.of();
    }

    public static Location textAnchor(World world, BoundingBox box, double gap) {
        return new Location(world, box.getCenterX(), box.getMaxY() + gap, box.getCenterZ());
    }

    public static double textTop(int lines, double spacing, float scale) {
        return Math.max(0, lines - 1) * spacing * scale;
    }

    public static String key(String content) {
        int end = 0;
        while (end < content.length() && content.charAt(end) != '[' && content.charAt(end) != '{') end++;
        String key = content.substring(0, end).trim().toLowerCase(Locale.ROOT);
        return key.startsWith(NAMESPACE) ? key.substring(NAMESPACE.length()) : key;
    }

    public static boolean unseen(String key, List<String> unseen) {
        for (String entry : unseen) {
            if (key.equals(entry) || key.endsWith("_" + entry)) return true;
        }
        return false;
    }

    private static boolean fits(Matrix4f placed, Rules rules) {
        Vector3f size = placed.getScale(new Vector3f());
        float smallest = Math.min(size.x, Math.min(size.y, size.z));
        float largest = Math.max(size.x, Math.max(size.y, size.z));
        return smallest >= (float) rules.minSize() && largest <= (float) rules.maxSize();
    }
}
