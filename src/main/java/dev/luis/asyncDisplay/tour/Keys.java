package dev.luis.asyncDisplay.tour;

public final class Keys {

    public static final int NEXT = 1;
    public static final int PREVIOUS = 2;
    public static final int PAUSE = 4;
    public static final int EXIT = 8;

    private final long debounce;
    private final long exitHold;
    private boolean left;
    private boolean right;
    private boolean jump;
    private boolean forward;
    private long sneakSince = -1L;
    private boolean exited;
    private long lastNext = Long.MIN_VALUE / 2;
    private long lastPrevious = Long.MIN_VALUE / 2;
    private long lastPause = Long.MIN_VALUE / 2;

    public Keys(long debounce, long exitHold) {
        this.debounce = Math.max(0L, debounce);
        this.exitHold = Math.max(1L, exitHold);
    }

    public int update(boolean forward, boolean left, boolean right, boolean jump, boolean sneak, long now) {
        int pressed = 0;
        if (right && !this.right && now - lastNext >= debounce) {
            lastNext = now;
            pressed |= NEXT;
        }
        if (left && !this.left && now - lastPrevious >= debounce) {
            lastPrevious = now;
            pressed |= PREVIOUS;
        }
        if (jump && !this.jump && now - lastPause >= debounce) {
            lastPause = now;
            pressed |= PAUSE;
        }
        this.forward = forward;
        this.left = left;
        this.right = right;
        this.jump = jump;
        if (!sneak) {
            sneakSince = -1L;
            exited = false;
        } else if (sneakSince < 0L) {
            sneakSince = now;
        } else if (!exited && now - sneakSince >= exitHold) {
            exited = true;
            pressed |= EXIT;
        }
        return pressed;
    }

    public boolean fast() {
        return forward;
    }

    public double exitProgress(long now) {
        if (sneakSince < 0L) return 0.0D;
        return Math.min(1.0D, (now - sneakSince) / (double) exitHold);
    }
}
