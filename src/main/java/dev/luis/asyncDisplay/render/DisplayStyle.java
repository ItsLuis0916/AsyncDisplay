package dev.luis.asyncDisplay.render;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

public record DisplayStyle(byte billboard,
                           int backgroundArgb,
                           byte textFlags,
                           int lineWidth,
                           float viewDistance,
                           byte textOpacity,
                           float shadowRadius,
                           float shadowStrength,
                           float scale,
                           boolean doubleSided) {

    public static final DisplayStyle DEFAULT = new DisplayStyle(
            (byte) 3, 0, PacketDisplay.FLAG_SHADOW, 1000, 48.0F, (byte) -1, 0.0F, 1.0F, 1.0F, false);

    private static final byte FIXED = 0;
    private static final byte HORIZONTAL = 2;

    private static final String[] BILLBOARDS = {"FIXED", "VERTICAL", "HORIZONTAL", "CENTER"};

    public static DisplayStyle read(ConfigurationSection root, float defaultViewDistance) {
        byte flags = 0;
        if (root.getBoolean("style.shadow", true)) flags |= PacketDisplay.FLAG_SHADOW;
        if (root.getBoolean("style.see-through", false)) flags |= PacketDisplay.FLAG_SEE_THROUGH;

        String alignment = root.getString("style.alignment", "CENTER").toUpperCase(Locale.ROOT);
        if (alignment.equals("LEFT")) flags |= PacketDisplay.FLAG_ALIGN_LEFT;
        if (alignment.equals("RIGHT")) flags |= PacketDisplay.FLAG_ALIGN_RIGHT;

        String background = root.getString("style.background", "transparent").trim().toLowerCase(Locale.ROOT);
        int argb = 0;
        if (background.equals("default")) flags |= PacketDisplay.FLAG_DEFAULT_BACKGROUND;
        else argb = argb(background);

        return new DisplayStyle(
                billboard(root.getString("style.billboard", "CENTER")),
                argb,
                flags,
                root.getInt("style.line-width", 1000),
                (float) Math.max(1.0D, root.getDouble("style.view-distance", defaultViewDistance)),
                (byte) Math.max(0, Math.min(255, root.getInt("style.opacity", 255))),
                (float) root.getDouble("style.shadow-radius", 0.0D),
                (float) root.getDouble("style.shadow-strength", 1.0D),
                (float) Math.max(0.01D, root.getDouble("style.scale", 1.0D)),
                root.getBoolean("style.double-sided", false));
    }

    public boolean twinned() {
        return doubleSided && (billboard == FIXED || billboard == HORIZONTAL);
    }

    public DisplayStyle backdrop(String raw, boolean shadow) {
        String value = raw.trim().toLowerCase(Locale.ROOT);
        int flags = textFlags & ~(PacketDisplay.FLAG_SHADOW | PacketDisplay.FLAG_DEFAULT_BACKGROUND);
        if (shadow) flags |= PacketDisplay.FLAG_SHADOW;
        if (value.equals("default")) flags |= PacketDisplay.FLAG_DEFAULT_BACKGROUND;
        return new DisplayStyle(billboard, argb(value), (byte) flags, lineWidth, viewDistance, textOpacity,
                shadowRadius, shadowStrength, scale, doubleSided);
    }

    public DisplayStyle with(byte newBillboard, float newScale) {
        return new DisplayStyle(newBillboard, backgroundArgb, textFlags, lineWidth, viewDistance, textOpacity,
                shadowRadius, shadowStrength, newScale, doubleSided);
    }

    public static byte billboard(String name) {
        for (byte i = 0; i < BILLBOARDS.length; i++) {
            if (BILLBOARDS[i].equalsIgnoreCase(name)) return i;
        }
        return 3;
    }

    private static int argb(String value) {
        if (!value.startsWith("#")) return 0;
        try {
            long parsed = Long.parseLong(value.substring(1), 16);
            if (value.length() == 7) return (int) (0xFF000000L | parsed);
            return value.length() == 9 ? (int) parsed : 0;
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    public void applyTo(PacketDisplay display) {
        display.billboard(billboard);
        display.backgroundArgb(backgroundArgb);
        display.textFlags(textFlags);
        display.lineWidth(lineWidth);
        display.textOpacity(textOpacity);
        display.shadow(shadowRadius, shadowStrength);
        display.viewRange(Math.max(4.0F, viewDistance / 32.0F));
        display.twin(twinned());
    }
}
