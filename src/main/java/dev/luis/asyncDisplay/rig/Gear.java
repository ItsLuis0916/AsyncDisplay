package dev.luis.asyncDisplay.rig;

import java.util.Locale;

public enum Gear {

    HELMET(Bone.HEAD, "fixed", 0.0F, 29.5F, 4.7F, 0.0F, 0.55F),
    HEADWEAR(Bone.HEAD, "head", 0.0F, 28.0F, 0.0F, 0.0F, 0.625F),
    CHESTPLATE(Bone.BODY, "fixed", 0.0F, 18.0F, 2.8F, 0.0F, 0.72F),
    MAIN_HAND(Bone.RIGHT_FOREARM, "thirdperson_righthand", -6.0F, 12.0F, 2.0F, 90.0F, 1.0F),
    OFF_HAND(Bone.LEFT_FOREARM, "thirdperson_lefthand", 6.0F, 12.0F, 2.0F, 90.0F, 1.0F);

    private final Bone bone;
    private final String display;
    private final float x;
    private final float y;
    private final float z;
    private final float pitch;
    private final float scale;

    Gear(Bone bone, String display, float x, float y, float z, float pitch, float scale) {
        this.bone = bone;
        this.display = display;
        this.x = x;
        this.y = y;
        this.z = z;
        this.pitch = pitch;
        this.scale = scale;
    }

    public static Gear of(String slot, boolean block) {
        return switch (slot) {
            case "helmet" -> block ? HEADWEAR : HELMET;
            case "chestplate" -> CHESTPLATE;
            case "main-hand" -> MAIN_HAND;
            case "off-hand" -> OFF_HAND;
            default -> null;
        };
    }

    public Bone bone() {
        return bone;
    }

    public boolean hand() {
        return bone == Bone.RIGHT_FOREARM || bone == Bone.LEFT_FOREARM;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    RigMath.Anchor fallback() {
        return new RigMath.Anchor(display, new org.joml.Vector3f(x, y, z), new org.joml.Vector3f(pitch, 0.0F, 0.0F),
                scale);
    }
}
