package dev.luis.asyncDisplay.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Keyframes {

    private static final String MERGE = "data merge entity ";
    private static final String PLAYSOUND = "playsound ";
    private static final Pattern TAG = Pattern.compile("[\\[,]\\s*tag\\s*=\\s*([A-Za-z0-9_.+-]+)");
    private static final Pattern SOUND_KEY = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final int MAX_TICKS = 20 * 60 * 30;

    private Keyframes() {
    }

    public static Map<String, Clip> read(JsonObject frames, JsonObject meta, int defaultStep) {
        Map<String, Clip> clips = new LinkedHashMap<>();
        if (frames == null) return clips;
        for (Map.Entry<String, JsonElement> sequence : frames.entrySet()) {
            if (!sequence.getValue().isJsonObject()) continue;
            String key = sequence.getKey();
            JsonObject info = meta != null && meta.has(key) && meta.get(key).isJsonObject()
                    ? meta.getAsJsonObject(key) : null;
            int step = Math.max(1, number(info, "stepTicks", defaultStep));
            NavigableMap<Integer, Clip.Step> steps = new TreeMap<>();
            for (Map.Entry<String, JsonElement> frame : sequence.getValue().getAsJsonObject().entrySet()) {
                int index = index(frame.getKey());
                if (index < 0 || (long) index * step > MAX_TICKS || !frame.getValue().isJsonArray()) continue;
                Clip.Step parsed = step(frame.getValue().getAsJsonArray());
                if (parsed != null) steps.put(index * step, parsed);
            }
            int last = steps.isEmpty() ? 0 : steps.lastKey();
            int length = Math.max(Math.min(MAX_TICKS, number(info, "durationTicks", 0)), last + 1);
            String name = info != null && info.has("name") && info.get("name").isJsonPrimitive()
                    ? info.get("name").getAsString() : key;
            clips.put(key, new Clip(key, name, length, steps));
        }
        return clips;
    }

    private static Clip.Step step(JsonArray commands) {
        List<Clip.Change> changes = new ArrayList<>();
        List<Clip.Sound> sounds = new ArrayList<>();
        for (JsonElement element : commands) {
            if (!element.isJsonPrimitive()) continue;
            String command = element.getAsString().strip();
            if (command.startsWith("/")) command = command.substring(1);
            try {
                if (command.startsWith(MERGE)) merge(command.substring(MERGE.length()).strip(), changes);
                else if (command.startsWith(PLAYSOUND)) sound(command.substring(PLAYSOUND.length()).strip(), sounds);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
        }
        return changes.isEmpty() && sounds.isEmpty() ? null : new Clip.Step(List.copyOf(changes), List.copyOf(sounds));
    }

    private static void merge(String rest, List<Clip.Change> changes) {
        int end = tokenEnd(rest, 0);
        String selector = rest.substring(0, end);
        if (!selector.startsWith("@")) return;
        if (!(Snbt.parse(rest.substring(end).strip()) instanceof Map<?, ?> nbt)) return;

        Matrix4f matrix = Matrices.read(nbt.get("transformation"));
        Integer duration = ticks(nbt.get("interpolation_duration"));
        Integer delay = ticks(nbt.get("start_interpolation"));
        if (matrix == null && duration == null && delay == null) return;

        Matcher tags = TAG.matcher(selector);
        if (tags.find()) changes.add(new Clip.Change(tags.group(1), matrix, duration, delay));
    }

    private static Integer ticks(Object value) {
        return value instanceof Number number ? Math.max(0, number.intValue()) : null;
    }

    private static void sound(String rest, List<Clip.Sound> sounds) {
        List<String> tokens = new ArrayList<>();
        int at = 0;
        while (at < rest.length()) {
            int end = tokenEnd(rest, at);
            if (end > at) tokens.add(rest.substring(at, end));
            at = end + 1;
        }
        if (tokens.isEmpty() || !SOUND_KEY.matcher(tokens.get(0)).matches()) return;
        sounds.add(new Clip.Sound(tokens.get(0), decimal(tokens, 6), decimal(tokens, 7)));
    }

    private static float decimal(List<String> tokens, int at) {
        if (at >= tokens.size()) return 1.0F;
        try {
            float value = Float.parseFloat(tokens.get(at));
            return Float.isFinite(value) ? Math.max(0.0F, value) : 1.0F;
        } catch (NumberFormatException exception) {
            return 1.0F;
        }
    }

    private static int tokenEnd(String text, int from) {
        int depth = 0;
        for (int i = from; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '[' || c == '{') depth++;
            else if (c == ']' || c == '}') depth--;
            else if (c == ' ' && depth <= 0) return i;
        }
        return text.length();
    }

    private static int index(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private static int number(JsonObject info, String key, int fallback) {
        if (info == null || !info.has(key) || !info.get(key).isJsonPrimitive()
                || !info.getAsJsonPrimitive(key).isNumber()) return fallback;
        return info.get(key).getAsInt();
    }
}
