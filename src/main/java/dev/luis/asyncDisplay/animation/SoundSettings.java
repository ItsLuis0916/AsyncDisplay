package dev.luis.asyncDisplay.animation;

public final class SoundSettings {

    private boolean enabled = false;
    private String key = "minecraft:block.note_block.hat";
    private float volume = 0.35F;
    private float pitchMin = 1.6F;
    private float pitchMax = 2.0F;

    private double radius = 16.0D;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String key() {
        return key;
    }

    public void setKey(String key) {
        this.key = key == null || key.isBlank() ? "minecraft:block.note_block.hat" : key;
    }

    public float volume() {
        return volume;
    }

    public void setVolume(float volume) {
        this.volume = Math.max(0.0F, volume);
    }

    public float pitchMin() {
        return pitchMin;
    }

    public void setPitchMin(float pitchMin) {
        this.pitchMin = clampPitch(pitchMin);
    }

    public float pitchMax() {
        return pitchMax;
    }

    public void setPitchMax(float pitchMax) {
        this.pitchMax = clampPitch(pitchMax);
    }

    public double radius() {
        return radius;
    }

    public void setRadius(double radius) {
        this.radius = Math.max(1.0D, radius);
    }

    public float pitchFor(int index, int rowCount) {
        if (rowCount <= 1) return pitchMin;
        float t = Math.min(1.0F, index / (float) (rowCount - 1));
        return pitchMin + (pitchMax - pitchMin) * t;
    }

    private static float clampPitch(float pitch) {
        return Math.max(0.5F, Math.min(2.0F, pitch));
    }
}
