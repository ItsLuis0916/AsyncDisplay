package dev.luis.asyncDisplay.life;

import org.bukkit.World;
import org.bukkit.util.BoundingBox;

public record Target(World world, BoundingBox box, float viewDistance, Panel panel) {

    public Target(World world, BoundingBox box, float viewDistance) {
        this(world, box, viewDistance, null);
    }
}
