package dev.luis.asyncDisplay.npc;

public final class LookTurn {

    private static final float HALF_TURN = 180.0F;
    private static final float FULL_TURN = 360.0F;

    private LookTurn() {
    }

    public static float wrap(float degrees) {
        float value = degrees % FULL_TURN;
        if (value > HALF_TURN) value -= FULL_TURN;
        if (value < -HALF_TURN) value += FULL_TURN;
        return value;
    }

    public static float clamp(float value, float limit) {
        return Math.max(-limit, Math.min(limit, value));
    }

    public static float body(float body, float target, boolean looking, float limit, float step) {
        float wanted = 0.0F;
        if (looking) {
            float gap = wrap(target - body);
            wanted = Math.abs(gap) > limit ? target - Math.copySign(limit, gap) : body;
        }
        return wrap(body + clamp(wrap(wanted - body), step));
    }

    public static float head(float body, float target, float limit) {
        return body + clamp(wrap(target - body), limit);
    }
}
