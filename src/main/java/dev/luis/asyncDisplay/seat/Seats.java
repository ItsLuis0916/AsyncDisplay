package dev.luis.asyncDisplay.seat;

import dev.luis.asyncDisplay.object.DisplayObject;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

public final class Seats {

    public record Spot(String key, String world, double x, double y, double z, float yaw) {

        public double distanceSquared(double px, double py, double pz) {
            double dx = px - x;
            double dy = py - y;
            double dz = pz - z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public static final String KEY = "seat";
    public static final String LIST = "seats";
    private static final String SEPARATOR = "#";
    private static final String BLOCK_PREFIX = "block:";
    private static final double[] DEFAULT_OFFSET = {0.0D, 0.5D, 0.0D};

    private Seats() {
    }

    public static boolean declares(String yaml) {
        return yaml != null && yaml.contains(KEY);
    }

    public static boolean present(DisplayObject object) {
        return declares(object.yaml()) && !object.config().getMapList(LIST).isEmpty();
    }

    public static List<Spot> of(String name, ConfigurationSection config, String world, double x, double y, double z,
                                float yaw, int maxCount) {
        List<Map<?, ?>> entries = config.getMapList(LIST);
        double scale = Math.max(0.01D, config.getDouble("style.scale", 1.0D));
        double radians = Math.toRadians(yaw);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        int count = Math.min(entries.size(), Math.max(1, maxCount));
        List<Spot> spots = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Map<?, ?> entry = entries.get(i);
            List<?> offset = entry.get("offset") instanceof List<?> list && list.size() == 3 ? list : List.of();
            double lx = axis(offset, 0) * scale;
            double lz = axis(offset, 2) * scale;
            float turn = entry.get("yaw") instanceof Number number ? number.floatValue() : 0.0F;
            spots.add(new Spot(name + SEPARATOR + i, world,
                    x + lx * cos - lz * sin,
                    y + axis(offset, 1) * scale,
                    z + lx * sin + lz * cos,
                    wrap(yaw + turn)));
        }
        return spots;
    }

    private static double axis(List<?> offset, int index) {
        return index < offset.size() && offset.get(index) instanceof Number number
                && Double.isFinite(number.doubleValue()) ? number.doubleValue() : DEFAULT_OFFSET[index];
    }

    public static Spot pick(List<Spot> spots, Predicate<Spot> free, double ex, double ey, double ez,
                            double dx, double dy, double dz, double fx, double fy, double fz,
                            double radius, double reach) {
        Spot aimed = null;
        Spot near = null;
        Spot any = null;
        double along = Double.MAX_VALUE;
        double distance = Double.MAX_VALUE;
        double fallback = Double.MAX_VALUE;
        for (Spot spot : spots) {
            double away = spot.distanceSquared(fx, fy, fz);
            if (away < fallback) {
                fallback = away;
                any = spot;
            }
            if (!free.test(spot)) continue;
            double hit = hit(spot, ex, ey, ez, dx, dy, dz, radius, reach);
            if (hit >= 0.0D && hit < along) {
                along = hit;
                aimed = spot;
            }
            if (away < distance) {
                distance = away;
                near = spot;
            }
        }
        if (aimed != null) return aimed;
        return near != null ? near : any;
    }

    public static String object(String key) {
        if (key == null || isBlock(key)) return null;
        int at = key.lastIndexOf(SEPARATOR);
        return at < 0 ? key : key.substring(0, at);
    }

    public static int index(String key) {
        int at = key == null ? -1 : key.lastIndexOf(SEPARATOR);
        if (at < 0) return 0;
        try {
            return Math.max(0, Integer.parseInt(key.substring(at + 1)));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    public static String normalize(String target) {
        if (target == null || target.isBlank()) return null;
        String value = target.trim().toLowerCase(Locale.ROOT);
        return value.contains(SEPARATOR) ? value : value + SEPARATOR + "0";
    }

    public static String blockKey(String world, int x, int y, int z) {
        return BLOCK_PREFIX + world + ":" + x + ":" + y + ":" + z;
    }

    public static Spot block(String world, int x, int y, int z, double height, BlockFace facing, float fallbackYaw) {
        float yaw = facing == null ? wrap(fallbackYaw) : switch (facing) {
            case NORTH -> 0.0F;
            case SOUTH -> -180.0F;
            case EAST -> 90.0F;
            case WEST -> -90.0F;
            default -> wrap(fallbackYaw);
        };
        return new Spot(blockKey(world, x, y, z), world, x + 0.5D, y + height, z + 0.5D, yaw);
    }

    public static boolean isBlock(String key) {
        return key != null && key.startsWith(BLOCK_PREFIX);
    }

    public static double hit(Spot spot, double ex, double ey, double ez, double dx, double dy, double dz, double radius,
                             double reach) {
        double tx = spot.x() - ex;
        double ty = spot.y() - ey;
        double tz = spot.z() - ez;
        double along = tx * dx + ty * dy + tz * dz;
        if (along < 0.0D || along > reach) return -1.0D;
        double px = tx - dx * along;
        double py = ty - dy * along;
        double pz = tz - dz * along;
        return px * px + py * py + pz * pz <= radius * radius ? along : -1.0D;
    }

    public static float wrap(float yaw) {
        float value = yaw % 360.0F;
        if (value >= 180.0F) value -= 360.0F;
        if (value < -180.0F) value += 360.0F;
        return value;
    }
}
