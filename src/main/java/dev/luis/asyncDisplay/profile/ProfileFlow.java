package dev.luis.asyncDisplay.profile;

public final class ProfileFlow {

    public enum Phase {
        LIST_OUT,
        PROFILE_IN,
        OPEN,
        PROFILE_OUT,
        LIST_IN,
        DONE
    }

    private static final long LOAD_LIMIT_MILLIS = 2500L;

    private final String board;
    private final String name;
    private final int page;
    private final long leg;
    private Phase phase = Phase.LIST_OUT;
    private long phaseAt;
    private long lookedAt;
    private boolean closing;

    public ProfileFlow(String board, String name, int page, long now, long legMillis) {
        this.board = board;
        this.name = name;
        this.page = page;
        this.leg = Math.max(1L, legMillis);
        this.phaseAt = now;
        this.lookedAt = now;
    }

    public String board() {
        return board;
    }

    public String name() {
        return name;
    }

    public int page() {
        return page;
    }

    public Phase phase() {
        return phase;
    }

    public long phaseAt() {
        return phaseAt;
    }

    public boolean hidesList() {
        return phase == Phase.PROFILE_IN || phase == Phase.OPEN || phase == Phase.PROFILE_OUT;
    }

    public boolean back(long now) {
        if (phase == Phase.PROFILE_OUT || phase == Phase.LIST_IN || phase == Phase.DONE) return false;
        if (phase == Phase.OPEN) leave(now);
        else closing = true;
        return true;
    }

    public Phase advance(long now, boolean loaded, boolean looking, boolean near, long timeoutMillis) {
        if (looking) lookedAt = now;
        switch (phase) {
            case LIST_OUT -> {
                if (now - phaseAt >= leg && (loaded || now - phaseAt >= LOAD_LIMIT_MILLIS)) enter(Phase.PROFILE_IN, now);
            }
            case PROFILE_IN -> {
                if (now - phaseAt >= leg) {
                    enter(Phase.OPEN, now);
                    if (closing) leave(now);
                }
            }
            case OPEN -> {
                if (!near || timeoutMillis > 0L && now - lookedAt >= timeoutMillis) leave(now);
            }
            case PROFILE_OUT -> {
                if (now - phaseAt >= leg) enter(Phase.LIST_IN, now);
            }
            case LIST_IN -> {
                if (now - phaseAt >= leg) enter(Phase.DONE, now);
            }
            case DONE -> {
            }
        }
        return phase;
    }

    private void leave(long now) {
        enter(Phase.PROFILE_OUT, now);
    }

    private void enter(Phase next, long now) {
        phase = next;
        phaseAt = now;
    }
}
