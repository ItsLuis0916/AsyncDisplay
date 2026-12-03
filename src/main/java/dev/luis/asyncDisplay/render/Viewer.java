package dev.luis.asyncDisplay.render;

import org.bukkit.Location;
import org.bukkit.entity.Player;

public record Viewer(Player player, Location eye, boolean bedrock) {
}
