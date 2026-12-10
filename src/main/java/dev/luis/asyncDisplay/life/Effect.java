package dev.luis.asyncDisplay.life;

public enum Effect {
    POP(Channel.SCALE),
    GLOW(Channel.GLOW),
    TEXT(Channel.TEXT),
    BOB(Channel.LIFT),
    SPIN(Channel.SPIN),
    PULSE(Channel.PULSE),
    SWAY(Channel.SWAY),
    FLOAT(Channel.FLOAT),
    SHAKE(Channel.SHAKE),
    BOUNCE(Channel.BOUNCE),
    EMOTE(Channel.ONCE),
    ANIMATION(Channel.ONCE),
    SOUND(Channel.ONCE),
    PARTICLE(Channel.ONCE),
    COMMAND(Channel.ONCE),
    CONSOLE(Channel.ONCE),
    MESSAGE(Channel.ONCE),
    DIALOG(Channel.ONCE),
    SERVER(Channel.ONCE),
    TELEPORT(Channel.ONCE),
    GIVE(Channel.ONCE),
    ACTIONBAR(Channel.ACTIONBAR),
    BOSSBAR(Channel.BOSSBAR),
    TITLE(Channel.ONCE),
    POPUP(Channel.ONCE),
    PAGE(Channel.ONCE);

    public enum Channel {
        SCALE,
        GLOW,
        TEXT,
        LIFT,
        SPIN,
        PULSE,
        SWAY,
        FLOAT,
        SHAKE,
        BOUNCE,
        ACTIONBAR,
        BOSSBAR,
        ONCE
    }

    private final Channel channel;

    Effect(Channel channel) {
        this.channel = channel;
    }

    public boolean motion() {
        return channel == Channel.PULSE || channel == Channel.SWAY || channel == Channel.FLOAT
                || channel == Channel.SHAKE || channel == Channel.BOUNCE;
    }

    public boolean hud() {
        return channel == Channel.ACTIONBAR || channel == Channel.BOSSBAR;
    }

    public Channel channel() {
        return channel;
    }
}
