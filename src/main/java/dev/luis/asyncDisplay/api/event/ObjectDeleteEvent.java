package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.event.HandlerList;

/**
 * An object was removed. {@link #getDisplay()} is its last state.
 * Fired asynchronously on AsyncDisplay's file thread, after the change.
 */
public final class ObjectDeleteEvent extends DisplayEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public ObjectDeleteEvent(Display display) {
        super(display, true);
    }
}
