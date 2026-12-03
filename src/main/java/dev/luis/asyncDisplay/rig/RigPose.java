package dev.luis.asyncDisplay.rig;

public final class RigPose {

    private static final int AXES = 3;

    private final float[] rotation = new float[Bone.values().length * AXES];
    private final float[] move = new float[AXES];

    public RigPose rotate(Bone bone, float x, float y, float z) {
        int at = bone.ordinal() * AXES;
        rotation[at] += x;
        rotation[at + 1] += y;
        rotation[at + 2] += z;
        return this;
    }

    public RigPose move(float x, float y, float z) {
        move[0] += x;
        move[1] += y;
        move[2] += z;
        return this;
    }

    public float x(Bone bone) {
        return rotation[bone.ordinal() * AXES];
    }

    public float y(Bone bone) {
        return rotation[bone.ordinal() * AXES + 1];
    }

    public float z(Bone bone) {
        return rotation[bone.ordinal() * AXES + 2];
    }

    public float moveX() {
        return move[0];
    }

    public float moveY() {
        return move[1];
    }

    public float moveZ() {
        return move[2];
    }

    public boolean rest() {
        for (float value : rotation) if (value != 0.0F) return false;
        for (float value : move) if (value != 0.0F) return false;
        return true;
    }
}
