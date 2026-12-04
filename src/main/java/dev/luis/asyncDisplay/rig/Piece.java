package dev.luis.asyncDisplay.rig;

import org.joml.Vector3f;

public enum Piece {

    HEAD(Bone.HEAD, Limb.HEAD, 0, 8, 24.0F, true),
    BODY_UPPER(Bone.BODY, Limb.BODY, 0, 6, 18.0F, true),
    BODY_LOWER(Bone.BODY, Limb.BODY, 6, 12, 12.0F, true),
    RIGHT_ARM_UPPER(Bone.RIGHT_ARM, Limb.RIGHT_ARM, 0, 6, 18.0F, false),
    RIGHT_ARM_LOWER(Bone.RIGHT_FOREARM, Limb.RIGHT_ARM, 6, 12, 12.0F, false),
    LEFT_ARM_UPPER(Bone.LEFT_ARM, Limb.LEFT_ARM, 0, 6, 18.0F, false),
    LEFT_ARM_LOWER(Bone.LEFT_FOREARM, Limb.LEFT_ARM, 6, 12, 12.0F, false),
    RIGHT_LEG_UPPER(Bone.RIGHT_LEG, Limb.RIGHT_LEG, 0, 6, 6.0F, false),
    RIGHT_LEG_LOWER(Bone.RIGHT_SHIN, Limb.RIGHT_LEG, 6, 12, 0.0F, false),
    LEFT_LEG_UPPER(Bone.LEFT_LEG, Limb.LEFT_LEG, 0, 6, 6.0F, false),
    LEFT_LEG_LOWER(Bone.LEFT_SHIN, Limb.LEFT_LEG, 6, 12, 0.0F, false);

    private static final float SHOULDER = 4.0F;

    private final Bone bone;
    private final Limb limb;
    private final int from;
    private final int to;
    private final float bottom;
    private final boolean core;

    Piece(Bone bone, Limb limb, int from, int to, float bottom, boolean core) {
        this.bone = bone;
        this.limb = limb;
        this.from = from;
        this.to = to;
        this.bottom = bottom;
        this.core = core;
    }

    public static int coreCount() {
        int count = 0;
        for (Piece piece : values()) if (piece.core) count++;
        return count;
    }

    public Bone bone() {
        return bone;
    }

    public Limb limb() {
        return limb;
    }

    public int from() {
        return from;
    }

    public int to() {
        return to;
    }

    public boolean first() {
        return from == 0;
    }

    public boolean last() {
        return to == limb.height();
    }

    public Vector3f size(boolean slim) {
        return new Vector3f(limb.width(slim), to - from, limb.depth());
    }

    public Vector3f center(boolean slim) {
        float width = limb.width(slim);
        float min = switch (limb) {
            case HEAD, BODY -> -width / 2.0F;
            case RIGHT_ARM -> -SHOULDER - width;
            case LEFT_ARM -> SHOULDER;
            case RIGHT_LEG -> -width;
            case LEFT_LEG -> 0.0F;
        };
        return new Vector3f(min + width / 2.0F, bottom + (to - from) / 2.0F, 0.0F);
    }
}
