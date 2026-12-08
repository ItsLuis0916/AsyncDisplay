package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.event.HandlerList;

/**
 * An object changed: by the API, in the editor, by undo or because its file was edited.
 * {@link #getDisplay()} is the new state. Fired asynchronously on AsyncDisplay's file thread, after the change.
 */
public final class ObjectChangeEvent extends DisplayEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    private final Display before;

    public ObjectChangeEvent(Display before, Display after) {
        super(after, true);
        this.before = before;
    }

    public Display getBefore() {
        return before;
    }
}
