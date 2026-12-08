package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.entity.Player;

/**
 * Fired synchronously on the player's own region thread (the main thread on Paper).
 */
public abstract class DisplayPlayerEvent extends DisplayEvent {

    private final Player player;

    protected DisplayPlayerEvent(Player player, Display display) {
        super(display, false);
        this.player = player;
    }

    public Player getPlayer() {
        return player;
    }
}
