package dev.luis.asyncDisplay.render;

import org.bukkit.Location;
import org.bukkit.entity.Player;

public record Viewer(Player player, Location eye, boolean bedrock, double sight, double front) {

    public Viewer(Player player, Location eye, boolean bedrock, double sight) {
        this(player, eye, bedrock, sight, sight);
    }

    public Viewer(Player player, Location eye, boolean bedrock) {
        this(player, eye, bedrock, Double.MAX_VALUE);
    }
}
