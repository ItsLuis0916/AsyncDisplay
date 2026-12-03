package dev.luis.asyncDisplay.life;

public final class IdleClock {

    private final long every;
    private long next;

    public IdleClock(long every, long now) {
        this.every = Math.max(1L, every);
        this.next = now + this.every;
    }

    public boolean due(long now) {
        if (now < next) return false;
        next += every;
        if (next <= now) next = now + every;
        return true;
    }

    public void hold(long now) {
        next = now + every;
    }
}
