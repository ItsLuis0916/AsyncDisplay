package dev.luis.asyncDisplay.rig;

import org.joml.Vector3f;

import java.util.Locale;

public enum Bone {

    ROOT(null, 0.0F, 0.0F, 0.0F),
    BODY(ROOT, 0.0F, 12.0F, 0.0F),
    HEAD(BODY, 0.0F, 24.0F, 0.0F),
    RIGHT_ARM(BODY, -5.0F, 22.0F, 0.0F),
    LEFT_ARM(BODY, 5.0F, 22.0F, 0.0F),
    RIGHT_LEG(ROOT, -1.9F, 12.0F, 0.0F),
    LEFT_LEG(ROOT, 1.9F, 12.0F, 0.0F),
    RIGHT_FOREARM(RIGHT_ARM, -6.0F, 18.0F, 0.0F),
    LEFT_FOREARM(LEFT_ARM, 6.0F, 18.0F, 0.0F),
    RIGHT_SHIN(RIGHT_LEG, -1.9F, 6.0F, 0.0F),
    LEFT_SHIN(LEFT_LEG, 1.9F, 6.0F, 0.0F);

    private final Bone parent;
    private final float x;
    private final float y;
    private final float z;

    Bone(Bone parent, float x, float y, float z) {
        this.parent = parent;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Bone parent() {
        return parent;
    }

    public Vector3f pivot() {
        return new Vector3f(x, y, z);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
