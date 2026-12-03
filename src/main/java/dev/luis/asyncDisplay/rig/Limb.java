package dev.luis.asyncDisplay.rig;

public enum Limb {

    HEAD(0, 0, 32, 0, 8, 8, 8, null),
    BODY(16, 16, 16, 32, 8, 12, 4, null),
    RIGHT_ARM(40, 16, 40, 32, 4, 12, 4, null),
    LEFT_ARM(32, 48, 48, 48, 4, 12, 4, RIGHT_ARM),
    RIGHT_LEG(0, 16, 0, 32, 4, 12, 4, null),
    LEFT_LEG(16, 48, 0, 48, 4, 12, 4, RIGHT_LEG);

    private static final int SLIM_ARM = 3;

    private final int innerU;
    private final int innerV;
    private final int outerU;
    private final int outerV;
    private final int width;
    private final int height;
    private final int depth;
    private final Limb legacy;

    Limb(int innerU, int innerV, int outerU, int outerV, int width, int height, int depth, Limb legacy) {
        this.innerU = innerU;
        this.innerV = innerV;
        this.outerU = outerU;
        this.outerV = outerV;
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.legacy = legacy;
    }

    public int u(boolean outer) {
        return outer ? outerU : innerU;
    }

    public int v(boolean outer) {
        return outer ? outerV : innerV;
    }

    public int width(boolean slim) {
        return slim && arm() ? SLIM_ARM : width;
    }

    public int height() {
        return height;
    }

    public int depth() {
        return depth;
    }

    public Limb legacy() {
        return legacy;
    }

    public boolean arm() {
        return this == RIGHT_ARM || this == LEFT_ARM;
    }
}
