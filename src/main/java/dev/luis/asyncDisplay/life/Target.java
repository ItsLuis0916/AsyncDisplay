package dev.luis.asyncDisplay.life;

import org.bukkit.World;
import org.bukkit.util.BoundingBox;

public record Target(World world, BoundingBox box, float viewDistance) {
}
