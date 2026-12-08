package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/**
 * A player came within range of an object watched with {@code Display.watch}, or left that range.
 */
public final class ObjectNearEvent extends DisplayPlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    private final boolean entered;

    public ObjectNearEvent(Player player, Display display, boolean entered) {
        super(player, display);
        this.entered = entered;
    }

    /**
     * {@code true} when the player came close, {@code false} when they left.
     */
    public boolean isEntered() {
        return entered;
    }
}
