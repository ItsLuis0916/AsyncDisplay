package dev.luis.asyncDisplay.api.event;

import dev.luis.asyncDisplay.api.Display;
import org.bukkit.event.Event;

public abstract class DisplayEvent extends Event {

    private final Display display;

    protected DisplayEvent(Display display, boolean async) {
        super(async);
        this.display = display;
    }

    public Display getDisplay() {
        return display;
    }
}
