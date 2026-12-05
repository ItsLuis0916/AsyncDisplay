package dev.luis.asyncDisplay.life;

import java.util.List;

public record Overlay(float scale, float lift, float spin, String glow, List<String> text, int ticks, float tilt) {

    public static final Overlay NONE = new Overlay(1.0F, 0.0F, 0.0F, null, null, 0, 0.0F);

    public Overlay(float scale, float lift, float spin, String glow, List<String> text, int ticks) {
        this(scale, lift, spin, glow, text, ticks, 0.0F);
    }

    public boolean moves(Overlay other) {
        return scale != other.scale || lift != other.lift || spin != other.spin || tilt != other.tilt;
    }

    public boolean transforms() {
        return scale != 1.0F || lift != 0.0F || spin != 0.0F || tilt != 0.0F;
    }

    public boolean plain() {
        return !transforms() && glow == null && text == null;
    }

    public Overlay textOnly() {
        return text == null ? NONE : new Overlay(1.0F, 0.0F, 0.0F, null, text, ticks);
    }

    public float[] place(float x, float y, float z) {
        return place(x, y, z, 0.0F);
    }

    public float[] place(float x, float y, float z, float pivot) {
        float sx = x * scale;
        float sy = pivot + (y - pivot) * scale;
        float sz = z * scale;
        double roll = Math.toRadians(tilt);
        float rollCos = (float) Math.cos(roll);
        float rollSin = (float) Math.sin(roll);
        float rx = sx * rollCos - sy * rollSin;
        float ry = sx * rollSin + sy * rollCos;
        double angle = Math.toRadians(spin);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        return new float[]{rx * cos + sz * sin, ry + lift, sz * cos - rx * sin};
    }

    public float[] rotation() {
        double half = Math.toRadians(spin) / 2.0D;
        double roll = Math.toRadians(tilt) / 2.0D;
        float yw = (float) Math.cos(half);
        float yy = (float) Math.sin(half);
        float zw = (float) Math.cos(roll);
        float zz = (float) Math.sin(roll);
        return new float[]{yy * zz, yy * zw, yw * zz, yw * zw};
    }

    public String line(int row, int rows) {
        if (text == null || row >= text.size()) return "";
        return row == rows - 1 ? String.join("\n", text.subList(row, text.size())) : text.get(row);
    }
}
