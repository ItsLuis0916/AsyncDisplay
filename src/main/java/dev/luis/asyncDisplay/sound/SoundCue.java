package dev.luis.asyncDisplay.sound;

import java.util.Locale;
import java.util.Map;

public record SoundCue(String key, float volume, float pitch) {

    private static final String OFF = "none";

    public static SoundCue parse(String raw) {
        if (raw == null) return null;
        String[] parts = raw.trim().split("\\s+");
        if (parts[0].isEmpty() || parts[0].equalsIgnoreCase(OFF) || parts[0].equalsIgnoreCase("off")
                || parts[0].equalsIgnoreCase("false")) return null;
        String key = parts[0].toLowerCase(Locale.ROOT);
        if (!key.matches("[a-z0-9_.:/-]+")) return null;
        return new SoundCue(key, clamp(number(parts, 1, 1.0F), 0.0F, 10.0F), clamp(number(parts, 2, 1.0F), 0.5F, 2.0F));
    }

    public static SoundCue of(Object raw) {
        if (raw instanceof Map<?, ?> map) {
            Object sound = map.get("sound");
            if (sound == null) return null;
            Object volume = map.get("volume");
            Object pitch = map.get("pitch");
            return parse(sound + " " + (volume == null ? "1" : volume) + " " + (pitch == null ? "1" : pitch));
        }
        return raw == null ? null : parse(String.valueOf(raw));
    }

    public static boolean off(String raw) {
        return raw != null && parse(raw) == null;
    }

    private static float number(String[] parts, int index, float fallback) {
        if (index >= parts.length) return fallback;
        try {
            float value = Float.parseFloat(parts[index].replace(',', '.'));
            return Float.isFinite(value) ? value : fallback;
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
