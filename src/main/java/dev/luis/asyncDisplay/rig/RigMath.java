package dev.luis.asyncDisplay.rig;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class RigMath {

    public record Head(float size, float centerY, float yaw) {
    }

    public record Placement(Vector3f translation, Quaternionf rotation, Vector3f scale) {

        public boolean near(Placement other, float epsilon) {
            return other != null
                    && translation.distanceSquared(other.translation) <= epsilon * epsilon
                    && scale.distanceSquared(other.scale) <= epsilon * epsilon
                    && Math.abs(Math.abs(rotation.x * other.rotation.x + rotation.y * other.rotation.y
                    + rotation.z * other.rotation.z + rotation.w * other.rotation.w) - 1.0F) <= epsilon;
        }
    }

    public record Anchor(String display, Vector3f offset, Vector3f rotation, float scale) {
    }

    private static final float PIXEL = 16.0F;
    private static final float HEIGHT = 32.0F;

    private RigMath() {
    }

    public static Matrix4f[] bones(RigPose pose, float yaw) {
        Bone[] all = Bone.values();
        Matrix4f[] result = new Matrix4f[all.length];
        for (Bone bone : all) {
            Matrix4f parent = bone.parent() == null
                    ? new Matrix4f().rotateY((float) Math.toRadians(-yaw))
                    .translate(pose.moveX() / PIXEL, pose.moveY() / PIXEL, pose.moveZ() / PIXEL)
                    : result[bone.parent().ordinal()];
            Vector3f pivot = bone.pivot().div(PIXEL);
            result[bone.ordinal()] = new Matrix4f(parent)
                    .translate(pivot)
                    .rotateZYX((float) Math.toRadians(pose.z(bone)), (float) Math.toRadians(pose.y(bone)),
                            (float) Math.toRadians(pose.x(bone)))
                    .translate(-pivot.x, -pivot.y, -pivot.z);
        }
        return result;
    }

    public static float top(float drop) {
        return (HEIGHT + Math.min(0.0F, drop)) / PIXEL;
    }

    public static Placement[] placements(RigPose pose, float yaw, boolean slim, float scale, RigSettings settings) {
        Matrix4f[] bones = bones(pose, yaw);
        Piece[] pieces = Piece.values();
        Gear[] gear = Gear.values();
        Placement[] result = new Placement[pieces.length + gear.length];
        for (Piece piece : pieces) {
            result[piece.ordinal()] = place(piece, slim, bones, scale * settings.scaleBase(), settings.head());
        }
        for (Gear worn : gear) {
            result[slot(worn)] = attach(settings.gear().get(worn), bones[worn.bone().ordinal()],
                    scale * settings.scaleBase());
        }
        return result;
    }

    public static int slot(Gear gear) {
        return Piece.values().length + gear.ordinal();
    }

    private static Placement attach(Anchor anchor, Matrix4f bone, float scale) {
        Vector3f translation = bone.transformPosition(new Vector3f(anchor.offset()).div(PIXEL)).mul(scale);
        Quaternionf rotation = bone.getUnnormalizedRotation(new Quaternionf())
                .rotateZYX((float) Math.toRadians(anchor.rotation().z), (float) Math.toRadians(anchor.rotation().y),
                        (float) Math.toRadians(anchor.rotation().x))
                .normalize();
        return new Placement(translation, rotation, new Vector3f(anchor.scale() * scale));
    }

    public static Placement place(Piece piece, boolean slim, Matrix4f[] bones, float scale, Head head) {
        Vector3f stretch = piece.size(slim).div(PIXEL * head.size());
        Vector3f center = piece.center(slim).div(PIXEL);
        Vector3f anchor = new Vector3f(center.x, center.y - stretch.y * head.centerY(), center.z);
        Matrix4f bone = bones[piece.bone().ordinal()];
        Vector3f translation = bone.transformPosition(anchor).mul(scale);
        Quaternionf rotation = bone.getUnnormalizedRotation(new Quaternionf())
                .rotateY((float) Math.toRadians(head.yaw())).normalize();
        return new Placement(translation, rotation, stretch.mul(scale));
    }
}
