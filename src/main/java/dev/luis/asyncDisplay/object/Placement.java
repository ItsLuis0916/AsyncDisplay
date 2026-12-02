package dev.luis.asyncDisplay.object;

import dev.luis.asyncDisplay.npc.WalkPath;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

public final class Placement {

    private Placement() {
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
}
