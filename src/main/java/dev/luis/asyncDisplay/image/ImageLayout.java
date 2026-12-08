package dev.luis.asyncDisplay.image;

public record ImageLayout(int x, int y, int z, int facing, int width, int height) {

    public static final int NORTH = 2;
    public static final int SOUTH = 3;
    public static final int WEST = 4;
    public static final int EAST = 5;
    private static final double SWITCH = 1.25D;

    public static ImageLayout of(double x, double y, double z, int facing, int width, int height) {
        return new ImageLayout((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), facing, width, height);
    }

    public static int facing(float yaw) {
        int quarter = Math.floorMod(Math.round(yaw / 90.0F), 4);
        return switch (quarter) {
            case 0 -> SOUTH;
            case 1 -> WEST;
            case 2 -> NORTH;
            default -> EAST;
        };
    }

    public static int toward(double dx, double dz, int current) {
        boolean xAxis = current == EAST || current == WEST;
        double ax = Math.abs(dx);
        double az = Math.abs(dz);
        boolean useX = xAxis ? ax * SWITCH >= az : ax > az * SWITCH;
        if (useX) return dx >= 0.0D ? EAST : WEST;
        return dz >= 0.0D ? SOUTH : NORTH;
    }

    public int normalX() {
        return facing == EAST ? 1 : facing == WEST ? -1 : 0;
    }

    public int normalZ() {
        return facing == SOUTH ? 1 : facing == NORTH ? -1 : 0;
    }

    public int[] block(int column, int row) {
        int offset = column - (width - 1) / 2;
        int rightX = normalZ();
        int rightZ = -normalX();
        return new int[]{x + rightX * offset, y + height - 1 - row, z + rightZ * offset};
    }

    public ImageLayout facing(int other) {
        return other == facing ? this : new ImageLayout(x, y, z, other, width, height);
    }

    public double[] box() {
        int[] first = block(0, height - 1);
        int[] last = block(width - 1, 0);
        double minX = Math.min(first[0], last[0]);
        double minZ = Math.min(first[2], last[2]);
        double maxX = Math.max(first[0], last[0]) + 1.0D;
        double maxZ = Math.max(first[2], last[2]) + 1.0D;
        double back = 0.5D - 0.03125D;
        if (normalX() != 0) {
            double plane = x + 0.5D - normalX() * back;
            minX = plane - 0.03125D;
            maxX = plane + 0.03125D;
        } else {
            double plane = z + 0.5D - normalZ() * back;
            minZ = plane - 0.03125D;
            maxZ = plane + 0.03125D;
        }
        return new double[]{minX, y, minZ, maxX, y + height, maxZ};
    }
}
