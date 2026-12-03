package dev.luis.asyncDisplay.life;

import java.util.List;

public record Overlay(float scale, float lift, float spin, String glow, List<String> text, int ticks) {

    public static final Overlay NONE = new Overlay(1.0F, 0.0F, 0.0F, null, null, 0);

    public boolean moves(Overlay other) {
        return scale != other.scale || lift != other.lift || spin != other.spin;
    }

    public boolean transforms() {
        return scale != 1.0F || lift != 0.0F || spin != 0.0F;
    }

    public boolean plain() {
        return !transforms() && glow == null && text == null;
    }

    public Overlay textOnly() {
        return text == null ? NONE : new Overlay(1.0F, 0.0F, 0.0F, null, text, ticks);
    }

    public float[] place(float x, float y, float z) {
        double angle = Math.toRadians(spin);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        return new float[]{(x * cos + z * sin) * scale, y * scale + lift, (z * cos - x * sin) * scale};
    }

    public float[] rotation() {
        double half = Math.toRadians(spin) / 2.0D;
        return new float[]{0.0F, (float) Math.sin(half), 0.0F, (float) Math.cos(half)};
    }

    public String line(int row, int rows) {
        if (text == null || row >= text.size()) return "";
        return row == rows - 1 ? String.join("\n", text.subList(row, text.size())) : text.get(row);
    }
}
