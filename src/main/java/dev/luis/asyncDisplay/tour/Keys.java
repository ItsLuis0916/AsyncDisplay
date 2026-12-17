package dev.luis.asyncDisplay.tour;

public final class Keys {

    public static final int EXIT = 1;

    private boolean forward;
    private boolean jumped;

    public int update(boolean forward, boolean jump, long now) {
        this.forward = forward;
        boolean press = jump && !jumped;
        jumped = jump;
        return press ? EXIT : 0;
    }

    public boolean fast() {
        return forward;
    }
}
