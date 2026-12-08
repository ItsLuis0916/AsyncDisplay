package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.event.HandlerList;

/**
 * An object was created: by the API, in the editor, by an import or as a new file in {@code objects/}.
 * Fired asynchronously on AsyncDisplay's file thread, after the change.
 */
public final class ObjectCreateEvent extends DisplayEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public ObjectCreateEvent(Display display) {
        super(display, true);
    }
}
