package dev.luis.asyncDisplay.life;

import java.util.UUID;

public interface Stage {

    Target target(String name);

    Object handle(String name, UUID viewer);

    default boolean turns(Object handle) {
        return false;
    }

    default boolean flat(Object handle) {
        return false;
    }

    void show(String name, UUID viewer, Overlay overlay);

    void gesture(String name, UUID viewer, String emote);

    void animate(String name, UUID viewer, String clip);

    void flush();
}
