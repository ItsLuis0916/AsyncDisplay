package dev.luis.asyncDisplay.model;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

public final class Matrices {

    private static final int SWEEPS = 24;
    private static final double EPSILON = 1.0E-12D;
    private static final double FLAT = 1.0E-6D;
    private static final double NOISE = 1.0E-6D;
    private static final int[][] PAIRS = {{0, 1}, {0, 2}, {1, 2}};

    private Matrices() {
    }

    public static Matrix4f fromRowMajor(float[] values) {
        return new Matrix4f().set(values).transpose();
    }

    public static float[] toRowMajor(Matrix4f matrix) {
        return new Matrix4f(matrix).transpose().get(new float[16]);
    }

    public static float volume(Matrix4f matrix) {
        return Math.abs(matrix.determinant3x3());
    }

    public static Matrix4f placed(float yaw, float pitch, float scale, Matrix4f part) {
        return new Matrix4f()
                .rotateY((float) Math.toRadians(-yaw))
                .rotateX((float) Math.toRadians(pitch))
                .scale(scale)
                .mul(part);
    }

    public static Matrix4f placed(String billboard, float yaw, float pitch, float scale, Matrix4f part) {
        boolean center = billboard.equals("CENTER");
        return placed(center || billboard.equals("VERTICAL") ? 0.0F : yaw,
                center || billboard.equals("HORIZONTAL") ? 0.0F : pitch, scale, part);
    }

    public static Matrix4f compose(Pose pose) {
        return new Matrix4f()
                .translate(pose.translation())
                .rotate(pose.left())
                .scale(pose.scale())
                .rotate(pose.right());
    }

    public static Matrix4f read(Object value) {
        if (value instanceof List<?> list) {
            if (list.size() != 16) return null;
            float[] values = new float[16];
            for (int i = 0; i < 16; i++) {
                if (!(list.get(i) instanceof Number number)) return null;
                values[i] = number.floatValue();
                if (!Float.isFinite(values[i])) return null;
            }
            return fromRowMajor(values);
        }
        if (value instanceof Map<?, ?> map) {
            return compose(new Pose(vector(map.get("translation"), 0.0F), rotation(map.get("left_rotation")),
                    vector(map.get("scale"), 1.0F), rotation(map.get("right_rotation"))));
        }
        return null;
    }

    private static Vector3f vector(Object value, float fallback) {
        if (!(value instanceof List<?> list) || list.size() != 3) return new Vector3f(fallback);
        return new Vector3f(number(list.get(0), fallback), number(list.get(1), fallback), number(list.get(2), fallback));
    }

    private static Quaternionf rotation(Object value) {
        if (value instanceof List<?> list && list.size() == 4) {
            Quaternionf result = new Quaternionf(number(list.get(0), 0.0F), number(list.get(1), 0.0F),
                    number(list.get(2), 0.0F), number(list.get(3), 1.0F));
            return result.lengthSquared() < FLAT ? new Quaternionf() : result.normalize();
        }
        if (value instanceof Map<?, ?> map && map.get("axis") instanceof List<?>) {
            Vector3f axis = vector(map.get("axis"), 0.0F);
            if (axis.lengthSquared() < FLAT) return new Quaternionf();
            axis.normalize();
            return new Quaternionf().rotationAxis(number(map.get("angle"), 0.0F), axis.x, axis.y, axis.z);
        }
        return new Quaternionf();
    }

    private static float number(Object value, float fallback) {
        return value instanceof Number number && Float.isFinite(number.floatValue()) ? number.floatValue() : fallback;
    }

    public static Pose decompose(Matrix4f matrix) {
        Matrix3f linear = new Matrix3f().set(matrix);
        Matrix3f product = new Matrix3f(linear).transpose().mul(linear);
        double[][] s = new double[3][3];
        double[][] v = new double[3][3];
        Vector3f column = new Vector3f();
        for (int c = 0; c < 3; c++) {
            product.getColumn(c, column);
            for (int r = 0; r < 3; r++) s[r][c] = column.get(r);
            v[c][c] = 1.0D;
        }
        diagonalize(s, v);

        Matrix3f basis = new Matrix3f();
        for (int c = 0; c < 3; c++) basis.setColumn(c, (float) v[0][c], (float) v[1][c], (float) v[2][c]);

        Vector3f[] axes = new Vector3f[3];
        float[] sigma = new float[3];
        for (int c = 0; c < 3; c++) {
            Vector3f stretched = linear.transform(basis.getColumn(c, new Vector3f()));
            sigma[c] = stretched.length();
            if (sigma[c] > FLAT) axes[c] = stretched.div(sigma[c]);
        }
        int open = complete(axes);

        Matrix3f left = new Matrix3f();
        for (int c = 0; c < 3; c++) left.setColumn(c, axes[c].x, axes[c].y, axes[c].z);
        if (left.determinant() < 0.0F) {
            int flip = open >= 0 ? open : 2;
            axes[flip].negate();
            sigma[flip] = -sigma[flip];
            left.setColumn(flip, axes[flip].x, axes[flip].y, axes[flip].z);
        }

        return new Pose(matrix.getTranslation(new Vector3f()),
                new Quaternionf().setFromNormalized(left),
                new Vector3f(sigma[0], sigma[1], sigma[2]),
                new Quaternionf().setFromNormalized(basis.transpose(new Matrix3f())));
    }

    private static void diagonalize(double[][] s, double[][] v) {
        for (int sweep = 0; sweep < SWEEPS; sweep++) {
            for (int[] pair : PAIRS) {
                int p = pair[0];
                int q = pair[1];
                if (Math.abs(s[p][q]) <= EPSILON + NOISE * Math.sqrt(Math.abs(s[p][p] * s[q][q]))) continue;
                double theta = 0.5D * Math.atan(2.0D * s[p][q] / (s[q][q] - s[p][p]));
                double cos = Math.cos(theta);
                double sin = Math.sin(theta);
                for (int k = 0; k < 3; k++) {
                    double kp = s[k][p];
                    double kq = s[k][q];
                    s[k][p] = cos * kp - sin * kq;
                    s[k][q] = sin * kp + cos * kq;
                }
                for (int k = 0; k < 3; k++) {
                    double pk = s[p][k];
                    double qk = s[q][k];
                    s[p][k] = cos * pk - sin * qk;
                    s[q][k] = sin * pk + cos * qk;
                    double vp = v[k][p];
                    double vq = v[k][q];
                    v[k][p] = cos * vp - sin * vq;
                    v[k][q] = sin * vp + cos * vq;
                }
            }
        }
    }

    private static int complete(Vector3f[] axes) {
        int open = -1;
        for (int i = 0; i < 3; i++) {
            if (axes[i] != null) continue;
            open = i;
            Vector3f next = axes[(i + 1) % 3];
            Vector3f after = axes[(i + 2) % 3];
            if (next != null && after != null) {
                axes[i] = next.cross(after, new Vector3f()).normalize();
            } else if (next != null || after != null) {
                Vector3f known = next != null ? next : after;
                Vector3f helper = Math.abs(known.x) < 0.9F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 1.0F, 0.0F);
                axes[i] = known.cross(helper, new Vector3f()).normalize();
            } else {
                axes[i] = new Vector3f(i == 0 ? 1.0F : 0.0F, i == 1 ? 1.0F : 0.0F, i == 2 ? 1.0F : 0.0F);
            }
        }
        return open;
    }
}
