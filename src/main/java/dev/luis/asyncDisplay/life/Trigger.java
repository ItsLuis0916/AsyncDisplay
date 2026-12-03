package dev.luis.asyncDisplay.life;

public enum Trigger {
    LOOK,
    LOOK_AWAY,
    NEAR,
    LEAVE,
    LEFT_CLICK,
    RIGHT_CLICK,
    IDLE;

    boolean holds() {
        return this == LOOK || this == NEAR || this == IDLE;
    }
}
