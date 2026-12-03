package dev.luis.asyncDisplay.animation;

public final class Fade {

    private static final int SIGN_SPLIT = 128;
    private static final int FAINTEST = 26;
    private static final int UNSEEN = 4;

    private Fade() {}

    public static int low(int rest) {
        return rest >= SIGN_SPLIT ? SIGN_SPLIT : Math.min(rest, FAINTEST);
    }

    public static int hidden(int rest) {
        return Math.min(rest, UNSEEN);
    }

    public static int alpha(int rest, double visible) {
        int low = low(rest);
        return (int) Math.round(low + (rest - low) * Math.max(0.0D, Math.min(1.0D, visible)));
    }

    public static int unstream(int alpha, int rest) {
        int low = low(rest);
        if (alpha >= rest || rest <= low) return alpha;
        return (int) Math.round(1.0D + (alpha - low) * (rest - 1.0D) / (rest - low));
    }

    public static int stream(int alpha, int rest) {
        if (alpha >= rest || rest <= 1) return alpha;
        return alpha(rest, (alpha - 1.0D) / (rest - 1.0D));
    }
}
