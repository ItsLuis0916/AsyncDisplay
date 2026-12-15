package dev.luis.asyncDisplay.tour;

public final class Keys {

    public static final int EXIT = 1;

    private final long exitHold;
    private boolean forward;
    private long sneakSince = -1L;
    private boolean exited;

    public Keys(long exitHold) {
        this.exitHold = Math.max(1L, exitHold);
    }

    public int update(boolean forward, boolean sneak, long now) {
        this.forward = forward;
        if (!sneak) {
            sneakSince = -1L;
            exited = false;
            return 0;
        }
        if (sneakSince < 0L) {
            sneakSince = now;
        } else if (!exited && now - sneakSince >= exitHold) {
            exited = true;
            return EXIT;
        }
        return 0;
    }

    public boolean fast() {
        return forward;
    }

    public double exitProgress(long now) {
        if (sneakSince < 0L) return 0.0D;
        return Math.min(1.0D, (now - sneakSince) / (double) exitHold);
    }
}
