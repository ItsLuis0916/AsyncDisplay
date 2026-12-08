package dev.luis.asyncDisplay.menu;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;

public final class MenuFold {

    public record Pose(Vector3f translation, Vector3f scale) {
    }

    public static final Quaternion4f IDENTITY = new Quaternion4f(0.0F, 0.0F, 0.0F, 1.0F);
    public static final Quaternion4f ISOMETRIC = multiply(axis(1.0F, 0.0F, 0.0F, 30.0D), axis(0.0F, 1.0F, 0.0F, 45.0D));
    static final float FLAT = 0.001F;

    private MenuFold() {
    }

    public static Pose block(double centerX, double centerY, double centerZ, double size) {
        float edge = (float) size;
        Vector3f middle = rotate(ISOMETRIC, new Vector3f(0.5F, 0.5F, 0.5F));
        return new Pose(new Vector3f((float) (centerX - middle.x * edge), (float) (centerY - middle.y * edge),
                (float) (centerZ - middle.z * edge)), new Vector3f(edge, edge, edge));
    }

    public static Pose fold(Pose rest, double center, double open) {
        float factor = (float) Math.max(FLAT, Math.min(1.0D, open));
        Vector3f t = rest.translation();
        Vector3f s = rest.scale();
        return new Pose(new Vector3f(t.x, (float) (center + (t.y - center) * factor), t.z),
                new Vector3f(s.x, s.y * factor, s.z));
    }

    public static Pose grow(Pose rest, double pivotX, double pivotY, double factor) {
        Vector3f t = rest.translation();
        Vector3f s = rest.scale();
        float by = (float) factor;
        return new Pose(new Vector3f((float) (pivotX + (t.x - pivotX) * factor), (float) (pivotY + (t.y - pivotY) * factor),
                t.z), new Vector3f(s.x * by, s.y * by, s.z * by));
    }

    public static Vector3f rotate(Quaternion4f q, Vector3f v) {
        float x = q.getX();
        float y = q.getY();
        float z = q.getZ();
        float w = q.getW();
        float tx = 2.0F * (y * v.z - z * v.y);
        float ty = 2.0F * (z * v.x - x * v.z);
        float tz = 2.0F * (x * v.y - y * v.x);
        return new Vector3f(v.x + w * tx + (y * tz - z * ty), v.y + w * ty + (z * tx - x * tz),
                v.z + w * tz + (x * ty - y * tx));
    }

    static Quaternion4f axis(float x, float y, float z, double degrees) {
        double half = Math.toRadians(degrees) / 2.0D;
        float sin = (float) Math.sin(half);
        return new Quaternion4f(x * sin, y * sin, z * sin, (float) Math.cos(half));
    }

    static Quaternion4f multiply(Quaternion4f a, Quaternion4f b) {
        return new Quaternion4f(
                a.getW() * b.getX() + a.getX() * b.getW() + a.getY() * b.getZ() - a.getZ() * b.getY(),
                a.getW() * b.getY() - a.getX() * b.getZ() + a.getY() * b.getW() + a.getZ() * b.getX(),
                a.getW() * b.getZ() + a.getX() * b.getY() - a.getY() * b.getX() + a.getZ() * b.getW(),
                a.getW() * b.getW() - a.getX() * b.getX() - a.getY() * b.getY() - a.getZ() * b.getZ());
    }
}
