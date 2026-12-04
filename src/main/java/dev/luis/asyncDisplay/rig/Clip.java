package dev.luis.asyncDisplay.rig;

import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.sound.SoundTrack;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Clip {

    public record Key(int at, float x, float y, float z, Easing easing) {
    }

    public enum Face {
        NONE,
        HEAD,
        BODY
    }

    private static final Key ZERO = new Key(0, 0.0F, 0.0F, 0.0F, Easing.LINEAR);

    private final String name;
    private final int length;
    private final boolean loop;
    private final String fallback;
    private final Map<Bone, List<Key>> rotations;
    private final List<Key> moves;
    private final Face face;
    private SoundTrack sounds = SoundTrack.EMPTY;

    public Clip(String name, int length, boolean loop, String fallback, Map<Bone, List<Key>> rotations,
                List<Key> moves) {
        this(name, length, loop, fallback, rotations, moves, Face.NONE);
    }

    public Clip(String name, int length, boolean loop, String fallback, Map<Bone, List<Key>> rotations,
                List<Key> moves, Face face) {
        this.name = name;
        this.length = Math.max(1, length);
        this.loop = loop;
        this.fallback = fallback;
        this.rotations = rotations;
        this.moves = moves;
        this.face = face == null ? Face.NONE : face;
    }

    public static Clip read(String name, ConfigurationSection section, Easing defaultEasing, String defaultFallback) {
        Map<Bone, List<Key>> rotations = new EnumMap<>(Bone.class);
        for (Bone bone : Bone.values()) {
            List<Key> keys = keys(section, "bones." + bone.key(), "rotate", defaultEasing);
            if (!keys.isEmpty()) rotations.put(bone, keys);
        }
        Clip clip = new Clip(name.toLowerCase(Locale.ROOT),
                section.getInt("length", 40),
                section.getBoolean("loop", false),
                section.getString("fallback", defaultFallback),
                rotations,
                keys(section, "bones." + Bone.ROOT.key(), "move", defaultEasing),
                face(section.getString("face")));
        clip.sounds = SoundTrack.read(section.getMapList("sounds"));
        return clip;
    }

    public SoundTrack sounds() {
        return sounds;
    }

    private static Face face(String raw) {
        if (raw == null) return Face.NONE;
        try {
            return Face.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return Face.NONE;
        }
    }

    public Face face() {
        return face;
    }

    private static List<Key> keys(ConfigurationSection section, String path, String field, Easing defaultEasing) {
        List<Key> keys = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList(path)) {
            if (!(raw.get(field) instanceof List<?> values) || values.size() != 3) continue;
            float[] axes = new float[3];
            boolean valid = true;
            for (int i = 0; i < 3; i++) {
                if (values.get(i) instanceof Number number && Float.isFinite(number.floatValue())) {
                    axes[i] = number.floatValue();
                } else {
                    valid = false;
                }
            }
            if (!valid || !(raw.get("at") instanceof Number at)) continue;
            Object ease = raw.get("ease");
            keys.add(new Key(Math.max(0, at.intValue()), axes[0], axes[1], axes[2],
                    Easing.parse(ease == null ? null : String.valueOf(ease), defaultEasing)));
        }
        keys.sort(Comparator.comparingInt(Key::at));
        return List.copyOf(keys);
    }

    public String name() {
        return name;
    }

    public int length() {
        return length;
    }

    public boolean loop() {
        return loop;
    }

    public String fallback() {
        return fallback;
    }

    public boolean done(long tick) {
        return !loop && tick >= length;
    }

    public RigPose sample(double tick, RigPose into) {
        if (tick < 0.0D || done((long) Math.floor(tick))) return into;
        double time = loop ? tick % length : tick;
        float[] value = new float[3];
        for (Map.Entry<Bone, List<Key>> track : rotations.entrySet()) {
            value(track.getValue(), time, value);
            into.rotate(track.getKey(), value[0], value[1], value[2]);
        }
        if (!moves.isEmpty()) {
            value(moves, time, value);
            into.move(value[0], value[1], value[2]);
        }
        return into;
    }

    private void value(List<Key> keys, double time, float[] out) {
        Key previous = keys.get(0).at() == 0 ? keys.get(0) : ZERO;
        Key next = null;
        for (Key key : keys) {
            if (key.at() <= time) {
                previous = key;
            } else {
                next = key;
                break;
            }
        }
        if (next == null) {
            if (!loop || previous.at() >= length) {
                set(out, previous);
                return;
            }
            Key first = keys.get(0).at() == 0 ? keys.get(0) : ZERO;
            next = new Key(length, first.x(), first.y(), first.z(), first.easing());
        }
        double span = next.at() - previous.at();
        float t = (float) next.easing().clamped(span <= 0.0D ? 1.0D : (time - previous.at()) / span);
        out[0] = previous.x() + (next.x() - previous.x()) * t;
        out[1] = previous.y() + (next.y() - previous.y()) * t;
        out[2] = previous.z() + (next.z() - previous.z()) * t;
    }

    private static void set(float[] out, Key key) {
        out[0] = key.x();
        out[1] = key.y();
        out[2] = key.z();
    }
}
