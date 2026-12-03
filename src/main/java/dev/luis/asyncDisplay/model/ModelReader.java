package dev.luis.asyncDisplay.model;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.luis.asyncDisplay.render.PacketDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ModelReader {

    public static final String TAG_MARKER = "[BDESERVERTAG]";

    private static final int DEFAULT_BACKGROUND = 0x40000000;
    private static final int DEFAULT_LINE_WIDTH = 200;
    private static final int MAX_NESTING = 16;
    private static final Gson GSON = new Gson();
    private static final Set<String> AIR = Set.of("air", "cave_air", "void_air");

    private ModelReader() {
    }

    public static ModelData read(String json, String tag, int defaultStep, int maxParts) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json.replace(TAG_MARKER, tag));
        } catch (JsonParseException exception) {
            throw new IllegalArgumentException("json", exception);
        }
        if (!parsed.isJsonObject()) throw new IllegalArgumentException("json");
        JsonObject root = parsed.getAsJsonObject();
        JsonObject content = object(root, "content");
        if (content == null) content = root;

        List<ModelPart> parts = new ArrayList<>();
        int skipped = 0;
        JsonElement passengers = content.get("passengers");
        if (passengers != null && passengers.isJsonArray()) {
            for (JsonElement passenger : passengers.getAsJsonArray()) {
                if (!passenger.isJsonPrimitive()) {
                    skipped++;
                    continue;
                }
                for (Object value : Snbt.parseSequence(passenger.getAsString())) {
                    skipped += collect(value, parts, maxParts, 0);
                }
            }
        }
        if (parts.isEmpty()) throw new IllegalArgumentException("passengers");

        JsonObject datapack = object(content, "datapack");
        JsonObject meta = object(content, "meta");
        if (meta == null) meta = object(root, "meta");
        return new ModelData(parts, skipped,
                Keyframes.read(object(datapack, "anim_keyframes"), object(meta, "animations"), defaultStep),
                Keyframes.read(object(datapack, "sound_keyframes"), object(meta, "sounds"), defaultStep));
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : null;
    }

    private static int collect(Object value, List<ModelPart> parts, int maxParts, int depth) {
        if (!(value instanceof Map<?, ?> entity) || depth > MAX_NESTING) return 1;
        List<?> children = entity.get("Passengers") instanceof List<?> list ? list : List.of();
        int skipped = 0;
        ModelPart part = part(entity);
        if (part != null) {
            if (parts.size() >= maxParts) throw new IllegalArgumentException("parts");
            parts.add(part);
        } else if (unreadable(entity, !children.isEmpty())) {
            skipped++;
        }
        for (Object child : children) skipped += collect(child, parts, maxParts, depth + 1);
        return skipped;
    }

    private static boolean unreadable(Map<?, ?> entity, boolean carrier) {
        Object content = entity.containsKey("block_state") ? entity.get("block_state") : entity.get("item");
        if (content == null) return !carrier;
        if (!(content instanceof Map<?, ?> map)) return true;
        String name = string(map.get("Name"), string(map.get("id"), ""));
        return !AIR.contains(name.substring(name.indexOf(':') + 1));
    }

    public static ModelPart part(Map<?, ?> entity) {
        String id = string(entity.get("id"), "").replace("minecraft:", "");
        ModelPart.Kind kind = switch (id) {
            case "block_display" -> ModelPart.Kind.BLOCK;
            case "item_display" -> ModelPart.Kind.ITEM;
            case "text_display" -> ModelPart.Kind.TEXT;
            default -> null;
        };
        if (kind == null) return null;

        String content = "";
        Component text = Component.empty();
        if (kind == ModelPart.Kind.BLOCK) {
            content = block(entity.get("block_state"));
        } else if (kind == ModelPart.Kind.ITEM) {
            content = item(entity.get("item"));
        } else {
            text = text(entity.get("text"));
        }
        if (content == null) return null;

        Matrix4f matrix = Matrices.read(entity.get("transformation"));
        Set<String> tags = new LinkedHashSet<>();
        if (entity.get("Tags") instanceof List<?> list) list.forEach(tag -> tags.add(String.valueOf(tag)));

        byte flags = 0;
        if (flag(entity.get("shadow"))) flags |= PacketDisplay.FLAG_SHADOW;
        if (flag(entity.get("see_through"))) flags |= PacketDisplay.FLAG_SEE_THROUGH;
        if (flag(entity.get("default_background"))) flags |= PacketDisplay.FLAG_DEFAULT_BACKGROUND;
        String alignment = string(entity.get("alignment"), "center");
        if (alignment.equalsIgnoreCase("left")) flags |= PacketDisplay.FLAG_ALIGN_LEFT;
        if (alignment.equalsIgnoreCase("right")) flags |= PacketDisplay.FLAG_ALIGN_RIGHT;

        int brightness = -1;
        if (entity.get("brightness") instanceof Map<?, ?> light) {
            brightness = light(light.get("block")) << 4 | light(light.get("sky")) << 20;
        }

        return new ModelPart(kind,
                matrix == null ? new Matrix4f() : matrix,
                tags,
                content,
                string(entity.get("item_display"), "none").toUpperCase(Locale.ROOT),
                text,
                integer(entity.get("background"), DEFAULT_BACKGROUND),
                flags,
                integer(entity.get("line_width"), DEFAULT_LINE_WIDTH),
                (byte) integer(entity.get("text_opacity"), -1),
                string(entity.get("billboard"), "fixed").toUpperCase(Locale.ROOT),
                brightness,
                flag(entity.get("Glowing")),
                integer(entity.get("glow_color_override"), -1));
    }

    private static String block(Object value) {
        if (!(value instanceof Map<?, ?> state)) return null;
        String name = string(state.get("Name"), string(state.get("id"), ""));
        String path = name.substring(name.indexOf(':') + 1);
        if (path.isEmpty() || AIR.contains(path)) return null;
        Object raw = state.containsKey("Properties") ? state.get("Properties") : state.get("properties");
        if (!(raw instanceof Map<?, ?> properties) || properties.isEmpty()) return name;
        StringBuilder result = new StringBuilder(name).append('[');
        for (Map.Entry<?, ?> property : properties.entrySet()) {
            if (result.charAt(result.length() - 1) != '[') result.append(',');
            result.append(property.getKey()).append('=').append(property.getValue());
        }
        return result.append(']').toString();
    }

    private static String item(Object value) {
        if (!(value instanceof Map<?, ?> item)) return null;
        String id = string(item.get("id"), "");
        if (id.isEmpty() || id.equals("minecraft:air")) return null;
        if (item.get("component_string") instanceof String raw) return id + raw;
        if (!(item.get("components") instanceof Map<?, ?> components) || components.isEmpty()) return id;
        List<String> entries = new ArrayList<>();
        for (Map.Entry<?, ?> component : components.entrySet()) {
            entries.add(component.getKey() + "=" + Snbt.write(component.getValue()));
        }
        return id + "[" + String.join(",", entries) + "]";
    }

    private static Component text(Object value) {
        if (value == null) return Component.empty();
        try {
            if (value instanceof String raw) {
                String start = raw.stripLeading();
                if (start.startsWith("{") || start.startsWith("[") || start.startsWith("\"")) {
                    return GsonComponentSerializer.gson().deserialize(raw);
                }
                return Component.text(raw);
            }
            return GsonComponentSerializer.gson().deserializeFromTree(GSON.toJsonTree(json(value)));
        } catch (RuntimeException exception) {
            return Component.text(String.valueOf(value));
        }
    }

    private static Object json(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, entry) -> result.put(String.valueOf(key), json(entry)));
            return result;
        }
        if (value instanceof List<?> list) return list.stream().map(ModelReader::json).toList();
        if (value instanceof Snbt.Array array) return array.values();
        if (value instanceof Byte number && (number == 0 || number == 1)) return number == 1;
        return value;
    }

    private static String string(Object value, String fallback) {
        return value instanceof String text ? text : fallback;
    }

    private static int integer(Object value, int fallback) {
        return value instanceof Number number ? (int) number.longValue() : fallback;
    }

    private static boolean flag(Object value) {
        return value instanceof Boolean bool ? bool : value instanceof Number number && number.intValue() != 0;
    }

    private static int light(Object value) {
        return Math.max(0, Math.min(15, integer(value, 0)));
    }
}
