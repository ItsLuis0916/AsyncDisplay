package dev.luis.asyncDisplay.profile;

public final class RowGeometry {

    private RowGeometry() {
    }

    public static int row(double across, double up, int rows, double lineHeight, double center, double scale,
                          double halfWidth) {
        if (rows <= 0 || scale <= 0.0D || lineHeight <= 0.0D || Math.abs(across) > halfWidth * scale) return -1;
        double above = up / scale - center;
        int fromBottom = (int) Math.round(above / lineHeight);
        int row = rows - 1 - fromBottom;
        if (row < 0 || row >= rows) return -1;
        return Math.abs(above - fromBottom * lineHeight) <= lineHeight / 2.0D ? row : -1;
    }

    public static double centerY(int row, int rows, double lineHeight, double center, double scale) {
        return ((rows - 1 - row) * lineHeight + center) * scale;
    }

    public static double popY(int row, int rows, double lineHeight, double center, double scale, double factor) {
        return centerY(row, rows, lineHeight, center, scale) - center * scale * factor;
    }
}
