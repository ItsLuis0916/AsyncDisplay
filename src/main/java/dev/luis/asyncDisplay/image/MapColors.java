package dev.luis.asyncDisplay.image;

import org.bukkit.map.MapPalette;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public final class MapColors {

    public static final int SIZE = 128;
    private static final int FIRST = 4;
    private static final int BITS = 6;
    private static final int[] RGB = palette();
    private static final byte[] NEAREST = new byte[1 << BITS * 3];

    private MapColors() {
    }

    @SuppressWarnings("deprecation")
    private static int[] palette() {
        List<Integer> colors = new ArrayList<>();
        for (int index = FIRST; index < 256; index++) {
            Color color;
            try {
                color = MapPalette.getColor((byte) index);
            } catch (IndexOutOfBoundsException end) {
                break;
            }
            colors.add(color.getRGB() & 0xFFFFFF);
        }
        return colors.stream().mapToInt(Integer::intValue).toArray();
    }

    public static int count() {
        return RGB.length;
    }

    public static int rgb(byte index) {
        int at = (index & 0xFF) - FIRST;
        return at < 0 || at >= RGB.length ? 0 : RGB[at];
    }

    public static byte nearest(int r, int g, int b) {
        int key = (clamp(r) >> 8 - BITS) << BITS * 2 | (clamp(g) >> 8 - BITS) << BITS | clamp(b) >> 8 - BITS;
        byte known = NEAREST[key];
        if (known != 0) return known;
        int step = 1 << 8 - BITS;
        int half = step / 2;
        byte found = search((clamp(r) & -step) + half, (clamp(g) & -step) + half, (clamp(b) & -step) + half);
        NEAREST[key] = found;
        return found;
    }

    private static byte search(int r, int g, int b) {
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < RGB.length; i++) {
            double distance = distance(r, g, b, RGB[i]);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return (byte) (best + FIRST);
    }

    static double distance(int r, int g, int b, int rgb) {
        int r2 = rgb >> 16 & 0xFF;
        int g2 = rgb >> 8 & 0xFF;
        int b2 = rgb & 0xFF;
        double mean = (r + r2) / 2.0D;
        double dr = r - r2;
        double dg = g - g2;
        double db = b - b2;
        return (2.0D + mean / 256.0D) * dr * dr + 4.0D * dg * dg + (2.0D + (255.0D - mean) / 256.0D) * db * db;
    }

    private static int clamp(int value) {
        return value < 0 ? 0 : Math.min(255, value);
    }

    public static byte[] convert(int[] argb, int width, int height, boolean dither) {
        byte[] out = new byte[width * height];
        float[] error = dither ? new float[width * height * 3] : null;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int at = y * width + x;
                int pixel = argb[at];
                if ((pixel >>> 24) < 128) continue;
                int r = pixel >> 16 & 0xFF;
                int g = pixel >> 8 & 0xFF;
                int b = pixel & 0xFF;
                if (error != null) {
                    r = clamp(Math.round(r + error[at * 3]));
                    g = clamp(Math.round(g + error[at * 3 + 1]));
                    b = clamp(Math.round(b + error[at * 3 + 2]));
                }
                byte chosen = nearest(r, g, b);
                out[at] = chosen;
                if (error == null) continue;
                int shown = rgb(chosen);
                float er = r - (shown >> 16 & 0xFF);
                float eg = g - (shown >> 8 & 0xFF);
                float eb = b - (shown & 0xFF);
                spread(error, argb, width, height, x + 1, y, er, eg, eb, 7.0F / 16.0F);
                spread(error, argb, width, height, x - 1, y + 1, er, eg, eb, 3.0F / 16.0F);
                spread(error, argb, width, height, x, y + 1, er, eg, eb, 5.0F / 16.0F);
                spread(error, argb, width, height, x + 1, y + 1, er, eg, eb, 1.0F / 16.0F);
            }
        }
        return out;
    }

    private static void spread(float[] error, int[] argb, int width, int height, int x, int y,
                               float er, float eg, float eb, float share) {
        if (x < 0 || x >= width || y >= height) return;
        int at = y * width + x;
        if ((argb[at] >>> 24) < 128) return;
        error[at * 3] += er * share;
        error[at * 3 + 1] += eg * share;
        error[at * 3 + 2] += eb * share;
    }

    public static List<byte[]> tiles(byte[] pixels, int columns, int rows) {
        int width = columns * SIZE;
        List<byte[]> tiles = new ArrayList<>(columns * rows);
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                byte[] tile = new byte[SIZE * SIZE];
                for (int y = 0; y < SIZE; y++) {
                    System.arraycopy(pixels, (row * SIZE + y) * width + column * SIZE, tile, y * SIZE, SIZE);
                }
                tiles.add(tile);
            }
        }
        return tiles;
    }
}
