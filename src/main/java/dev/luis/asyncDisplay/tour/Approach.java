package dev.luis.asyncDisplay.tour;

public final class Approach {

    private Approach() {
    }

    public static boolean far(double horizontal, int viewChunks) {
        return horizontal > Math.max(0, viewChunks - 1) * 16.0D;
    }

    public static boolean jump(double distance, double maxDistance, boolean blocked) {
        return blocked || !(distance <= maxDistance);
    }
}
