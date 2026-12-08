package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/**
 * A player started or stopped looking at an object watched with {@code Display.watch}.
 */
public final class ObjectLookEvent extends DisplayPlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    private final boolean looking;

    public ObjectLookEvent(Player player, Display display, boolean looking) {
        super(player, display);
        this.looking = looking;
    }

    /**
     * {@code true} when the player started looking, {@code false} when they looked away.
     */
    public boolean isLooking() {
        return looking;
    }
}
