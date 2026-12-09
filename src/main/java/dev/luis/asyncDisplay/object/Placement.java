package dev.luis.asyncDisplay.object;

import dev.luis.asyncDisplay.npc.WalkPath;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Collection;
import java.util.List;
import java.util.function.IntToDoubleFunction;

public final class Placement {

    private Placement() {
    }

    public static Position free(Position wanted, Collection<Position> taken, double radius, double height, double step,
                                int tries) {
        double turn = Math.toRadians(wanted.yaw());
        double sideX = Math.cos(turn);
        double sideZ = Math.sin(turn);
        for (int i = 0; i <= Math.max(0, tries) * 2; i++) {
            int k = (i + 1) / 2 * (i % 2 == 0 ? -1 : 1);
            Position at = new Position(wanted.world(), wanted.x() + sideX * step * k, wanted.y(),
                    wanted.z() + sideZ * step * k, wanted.yaw(), wanted.pitch());
            if (!occupied(at, taken, radius, height)) return at;
        }
        return wanted;
    }

    static boolean occupied(Position at, Collection<Position> taken, double radius, double height) {
        for (Position other : taken) {
            if (other == null || !at.world().equals(other.world()) || Math.abs(other.y() - at.y()) >= height) continue;
            double dx = other.x() - at.x();
            double dz = other.z() - at.z();
            if (dx * dx + dz * dz < radius * radius) return true;
        }
        return false;
    }

    public static double clear(double wanted, Double wall, double gap) {
        if (wall == null || wall >= wanted) return wanted;
        return Math.max(0.0D, wall - gap);
    }

    public static void move(ConfigurationSection config, Position target) {
        List<String> points = config.getStringList("path.points");
        WalkPath.Point first = points.isEmpty() ? null : WalkPath.parse(points.get(0));
        if (first != null) {
            config.set("path.points", WalkPath.shift(points,
                    target.x() - first.x(), target.y() - first.y(), target.z() - first.z()));
        }
        target.write(config);
    }

    public static Position settled(ObjectType type, Position at, int range, IntToDoubleFunction surface) {
        if (type == ObjectType.HOLOGRAM || type == ObjectType.MENU) return at;
        return new Position(at.world(), at.x(), ground(at.y(), range, surface), at.z(), at.yaw(), at.pitch());
    }

    public static double ground(double y, int range, IntToDoubleFunction surface) {
        int at = (int) Math.floor(y);
        double here = surface.applyAsDouble(at);
        if (here >= y) {
            for (int block = at; block <= at + range; block++) {
                if (Double.isNaN(surface.applyAsDouble(block + 1))) return surface.applyAsDouble(block);
            }
            return y;
        }
        for (int block = at; block >= at - range; block--) {
            double top = surface.applyAsDouble(block);
            if (!Double.isNaN(top)) return top;
        }
        return y;
    }
}
