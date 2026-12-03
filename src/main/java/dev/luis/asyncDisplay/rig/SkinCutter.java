package dev.luis.asyncDisplay.rig;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;

public final class SkinCutter {

    private static final int SIZE = 64;
    private static final int FACE = 8;
    private static final int HAT_U = 32;
    private static final int HASH_BYTES = 16;

    private enum Face {
        TOP,
        BOTTOM,
        RIGHT,
        FRONT,
        LEFT,
        BACK
    }

    private SkinCutter() {
    }

    public static boolean legacy(BufferedImage skin) {
        return skin.getHeight() == SIZE / 2;
    }

    public static boolean valid(BufferedImage skin) {
        return skin != null && skin.getWidth() == SIZE && (skin.getHeight() == SIZE || legacy(skin));
    }

    public static Map<Piece, BufferedImage> cut(BufferedImage skin, boolean slim) {
        Map<Piece, BufferedImage> parts = new EnumMap<>(Piece.class);
        for (Piece piece : Piece.values()) {
            if (piece != Piece.HEAD) parts.put(piece, part(skin, piece, slim));
        }
        return parts;
    }

    public static BufferedImage part(BufferedImage skin, Piece piece, boolean slim) {
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        boolean legacy = legacy(skin);
        Limb limb = piece.limb();
        Limb source = legacy && limb.legacy() != null ? limb.legacy() : limb;
        boolean mirror = source != limb;
        layer(skin, out, source, piece, slim, mirror, false, 0);
        if (!legacy || limb == Limb.HEAD) layer(skin, out, source, piece, slim, mirror, true, HAT_U);
        return out;
    }

    private static void layer(BufferedImage skin, BufferedImage out, Limb limb, Piece piece, boolean slim,
                              boolean mirror, boolean outer, int targetU) {
        for (Face face : Face.values()) {
            if (outer && face == Face.TOP && !piece.first()) continue;
            if (outer && face == Face.BOTTOM && !piece.last()) continue;
            Face from = !mirror ? face : face == Face.RIGHT ? Face.LEFT : face == Face.LEFT ? Face.RIGHT : face;
            int[] rect = source(limb, from, outer, slim, piece);
            int[] target = target(face, targetU);
            copy(skin, rect, out, target[0], target[1], mirror);
        }
    }

    private static int[] source(Limb limb, Face face, boolean outer, boolean slim, Piece piece) {
        int u = limb.u(outer);
        int v = limb.v(outer);
        int w = limb.width(slim);
        int d = limb.depth();
        int rows = piece.to() - piece.from();
        int top = v + d + piece.from();
        return switch (face) {
            case TOP -> new int[]{u + d, v, w, d};
            case BOTTOM -> new int[]{u + d + w, v, w, d};
            case RIGHT -> new int[]{u, top, d, rows};
            case FRONT -> new int[]{u + d, top, w, rows};
            case LEFT -> new int[]{u + d + w, top, d, rows};
            case BACK -> new int[]{u + d + w + d, top, w, rows};
        };
    }

    private static int[] target(Face face, int u) {
        return switch (face) {
            case TOP -> new int[]{u + FACE, 0};
            case BOTTOM -> new int[]{u + 2 * FACE, 0};
            case RIGHT -> new int[]{u, FACE};
            case FRONT -> new int[]{u + FACE, FACE};
            case LEFT -> new int[]{u + 2 * FACE, FACE};
            case BACK -> new int[]{u + 3 * FACE, FACE};
        };
    }

    private static void copy(BufferedImage skin, int[] rect, BufferedImage out, int tx, int ty, boolean flip) {
        int width = rect[2];
        int height = rect[3];
        for (int y = 0; y < FACE; y++) {
            for (int x = 0; x < FACE; x++) {
                int column = x * width / FACE;
                int px = rect[0] + (flip ? width - 1 - column : column);
                int py = rect[1] + y * height / FACE;
                if (px < 0 || py < 0 || px >= skin.getWidth() || py >= skin.getHeight()) continue;
                out.setRGB(tx + x, ty + y, skin.getRGB(px, py));
            }
        }
    }

    public static byte[] png(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public static String hash(BufferedImage image) {
        ByteBuffer buffer = ByteBuffer.allocate(image.getWidth() * image.getHeight() * Integer.BYTES);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) buffer.putInt(image.getRGB(x, y));
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(buffer.array()), 0, HASH_BYTES);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
