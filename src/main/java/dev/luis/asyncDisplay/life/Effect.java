package dev.luis.asyncDisplay.life;

public enum Effect {
    POP(Channel.SCALE),
    GLOW(Channel.GLOW),
    TEXT(Channel.TEXT),
    BOB(Channel.LIFT),
    SPIN(Channel.SPIN),
    EMOTE(Channel.ONCE),
    ANIMATION(Channel.ONCE),
    SOUND(Channel.ONCE),
    PARTICLE(Channel.ONCE),
    COMMAND(Channel.ONCE),
    CONSOLE(Channel.ONCE),
    MESSAGE(Channel.ONCE),
    DIALOG(Channel.ONCE);

    public enum Channel {
        SCALE,
        GLOW,
        TEXT,
        LIFT,
        SPIN,
        ONCE
    }

    private final Channel channel;

    Effect(Channel channel) {
        this.channel = channel;
    }

    public Channel channel() {
        return channel;
    }
}
