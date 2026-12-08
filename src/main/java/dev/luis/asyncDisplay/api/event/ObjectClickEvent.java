package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/**
 * A player left- or right-clicked an object. Cancelling stops everything AsyncDisplay would do for the click:
 * click actions, click reactions, page turns and sitting down.
 */
public final class ObjectClickEvent extends DisplayPlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    private final boolean left;
    private boolean cancelled;

    public ObjectClickEvent(Player player, Display display, boolean left) {
        super(player, display);
        this.left = left;
    }

    public boolean isLeftClick() {
        return left;
    }

    public boolean isRightClick() {
        return !left;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }
}
