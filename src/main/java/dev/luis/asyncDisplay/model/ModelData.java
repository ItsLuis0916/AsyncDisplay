package dev.luis.asyncDisplay.model;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModelData {

    private static final float TEXT_HEIGHT = 0.25F;

    private final List<ModelPart> parts;
    private final int skipped;
    private final float[] volumes;
    private final Map<String, Clip> animations;
    private final Map<String, Clip> sounds;
    private final Map<String, List<Integer>> tagged = new HashMap<>();
    private final Vector3f min = new Vector3f(Float.MAX_VALUE);
    private final Vector3f max = new Vector3f(-Float.MAX_VALUE);

    ModelData(List<ModelPart> unsorted, int skipped, Map<String, Clip> animations, Map<String, Clip> sounds) {
        this.skipped = skipped;
        List<ModelPart> sorted = new ArrayList<>(unsorted);
        sorted.sort((first, second) -> Float.compare(Matrices.volume(second.matrix()), Matrices.volume(first.matrix())));
        this.parts = List.copyOf(sorted);
        this.volumes = new float[sorted.size()];
        this.animations = animations;
        this.sounds = sounds;
        for (int i = 0; i < sorted.size(); i++) {
            ModelPart part = sorted.get(i);
            volumes[i] = Matrices.volume(part.matrix());
            for (String tag : part.tags()) tagged.computeIfAbsent(tag, ignored -> new ArrayList<>()).add(i);
            measure(part);
        }
    }

    private void measure(ModelPart part) {
        float low = part.kind() == ModelPart.Kind.BLOCK ? 0.0F : -0.5F;
        float bottom = part.kind() == ModelPart.Kind.TEXT ? 0.0F : low;
        float top = part.kind() == ModelPart.Kind.TEXT ? TEXT_HEIGHT : low + 1.0F;
        Matrix4f matrix = part.matrix();
        for (int corner = 0; corner < 8; corner++) {
            Vector3f point = matrix.transformPosition(new Vector3f(
                    (corner & 1) == 0 ? low : low + 1.0F,
                    (corner & 2) == 0 ? bottom : top,
                    (corner & 4) == 0 ? low : low + 1.0F));
            min.min(point);
            max.max(point);
        }
    }

    public List<ModelPart> parts() {
        return parts;
    }

    public int skipped() {
        return skipped;
    }

    public float[] volumes() {
        return volumes;
    }

    public List<Integer> tagged(String tag) {
        return tagged.getOrDefault(tag, List.of());
    }

    public Vector3f min() {
        return min;
    }

    public Vector3f max() {
        return max;
    }

    public Map<String, Clip> animations() {
        return animations;
    }

    public Map<String, Clip> sounds() {
        return sounds;
    }

    public Clip clip(String reference) {
        if (reference == null || reference.isBlank()) {
            if (!animations.isEmpty()) return animations.values().iterator().next();
            return sounds.isEmpty() ? null : sounds.values().iterator().next();
        }
        Clip found = find(animations, reference);
        return found != null ? found : find(sounds, reference);
    }

    public Clip sound(String reference, Clip clip) {
        if (clip == null || sounds.get(clip.key()) == clip) return null;
        if (reference != null && !reference.isBlank()) return find(sounds, reference);
        Clip match = sounds.get(clip.key());
        if (match == null) match = find(sounds, clip.name());
        if (match == null && animations.size() == 1 && sounds.size() == 1) match = sounds.values().iterator().next();
        return match;
    }

    private static Clip find(Map<String, Clip> clips, String reference) {
        Clip direct = clips.get(reference);
        if (direct != null) return direct;
        for (Clip clip : clips.values()) {
            if (clip.name().equalsIgnoreCase(reference) || clip.key().equalsIgnoreCase(reference)) return clip;
        }
        return null;
    }
}
