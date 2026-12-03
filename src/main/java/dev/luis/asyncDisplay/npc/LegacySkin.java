package dev.luis.asyncDisplay.npc;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class LegacySkin {

    private static final int WIDTH = 64;
    private static final int HEIGHT = 32;
    private static final int HAT_LEFT = 32;
    private static final int OPAQUE = 128;
    private static final byte ALL_PARTS = 0x7F;
    private static final byte HAT_PART = 0x40;

    private LegacySkin() {
    }

    public static boolean hidesHat(BufferedImage image) {
        if (image == null || image.getWidth() != WIDTH || image.getHeight() != HEIGHT) return false;
        for (int x = HAT_LEFT; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                if (image.getRGB(x, y) >>> 24 < OPAQUE) return false;
            }
        }
        return true;
    }

    public static byte skinParts(boolean bare) {
        return bare ? (byte) (ALL_PARTS & ~HAT_PART) : ALL_PARTS;
    }

    public static URI source(String value, String host) {
        try {
            String json = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
            URI uri = URI.create(JsonParser.parseString(json).getAsJsonObject()
                    .getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString());
            return host.equalsIgnoreCase(uri.getHost()) ? URI.create("https://" + uri.getHost() + uri.getRawPath()) : null;
        } catch (IllegalArgumentException | IllegalStateException | NullPointerException | ClassCastException
                 | UnsupportedOperationException | JsonParseException exception) {
            return null;
        }
    }
}
