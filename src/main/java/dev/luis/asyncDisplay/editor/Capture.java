package dev.luis.asyncDisplay.editor;

import com.google.gson.Gson;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.model.Matrices;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.model.Snbt;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class Capture {

    private static final String BASE_NAME = "capture";
    private static final Gson GSON = new Gson();

    private final JavaPlugin plugin;
    private final Supplier<Settings> settings;
    private final Supplier<Messages> messages;
    private final ObjectService service;
    private final ModelLibrary library;
    private final Map<UUID, Long> recent = new ConcurrentHashMap<>();

    public Capture(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                   ObjectService service, ModelLibrary library) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.service = service;
        this.library = library;
    }

    public void around(Player player, Double radius, String name) {
        double wanted = radius == null ? settings.get().captureRadius() : radius;
        take(player, player.getLocation(),
                Math.max(0.1D, Math.min(settings.get().captureMaxRadius(), wanted)), name);
    }

    public void aimed(Player player) {
        Location eye = player.getEyeLocation();
        Vector origin = eye.toVector();
        Vector look = eye.getDirection();
        double best = settings.get().grabRange();
        double tolerance = settings.get().hitRadius();
        Location target = null;

        for (Display display : displays(eye, best)) {
            Vector point = center(display);
            double along = point.clone().subtract(origin).dot(look);
            if (along <= 0.0D || along >= best) continue;
            if (origin.clone().add(look.clone().multiply(along)).distance(point) > tolerance) continue;
            best = along;
            target = display.getLocation();
        }

        if (target == null) messages.get().send(player, "capture.nothing");
        else take(player, target, settings.get().captureRadius(), null);
    }

    private static List<Display> displays(Location around, double radius) {
        List<Display> found = new ArrayList<>();
        for (Entity entity : around.getWorld().getNearbyEntities(around, radius, radius, radius)) {
            if (!(entity instanceof BlockDisplay || entity instanceof ItemDisplay || entity instanceof TextDisplay)) continue;
            if (Bukkit.isOwnedByCurrentRegion(entity)) found.add((Display) entity);
        }
        return found;
    }

    private static Vector center(Display display) {
        float half = display instanceof BlockDisplay ? 0.5F : 0.0F;
        org.joml.Vector3f point = matrix(display).transformPosition(new org.joml.Vector3f(half, half, half));
        return display.getLocation().toVector().add(new Vector(point.x, point.y, point.z));
    }

    private static Matrix4f matrix(Display display) {
        Transformation transformation = display.getTransformation();
        Matrix4f local = new Matrix4f()
                .translate(transformation.getTranslation())
                .rotate(transformation.getLeftRotation())
                .scale(transformation.getScale())
                .rotate(transformation.getRightRotation());
        if (display.getBillboard() != Display.Billboard.FIXED) return local;
        Location at = display.getLocation();
        return Matrices.placed(at.getYaw(), at.getPitch(), 1.0F, local);
    }

    private void take(Player player, Location center, double radius, String requested) {
        long now = System.currentTimeMillis();
        Long last = recent.get(player.getUniqueId());
        if (last != null && now - last < settings.get().captureCooldownMillis()) return;
        List<Display> found = displays(center, radius).stream()
                .filter(display -> display.getLocation().distanceSquared(center) <= radius * radius)
                .toList();
        BoundingBox box = null;
        for (Display display : found) {
            Vector at = display.getLocation().toVector();
            if (box == null) box = BoundingBox.of(at, at);
            else box = box.union(BoundingBox.of(at, at));
        }
        if (box == null) {
            messages.get().send(player, "capture.nothing");
            return;
        }

        Vector origin = new Vector(box.getCenterX(), box.getMinY(), box.getCenterZ());
        List<String> passengers = new ArrayList<>();
        List<Display> taken = new ArrayList<>();
        for (Display display : found) {
            if (display instanceof BlockDisplay block && block.getBlock().getMaterial().isAir()) {
                taken.add(display);
                continue;
            }
            Vector offset = display.getLocation().toVector().subtract(origin);
            Map<String, Object> entity = describe(display, offset);
            if (entity == null) continue;
            passengers.add(Snbt.write(entity));
            taken.add(display);
        }
        if (passengers.isEmpty()) {
            messages.get().send(player, "capture.nothing");
            return;
        }
        if (passengers.size() > settings.get().maxPartsPerModel()) {
            messages.get().send(player, "capture.too-many",
                    "count", String.valueOf(passengers.size()),
                    "limit", String.valueOf(settings.get().maxPartsPerModel()));
            return;
        }
        recent.put(player.getUniqueId(), now);

        Map<String, Object> export = new LinkedHashMap<>();
        export.put("version", Bukkit.getMinecraftVersion());
        export.put("type", "modelOnly");
        export.put("passengers", passengers);
        String json = GSON.toJson(export);
        Position position = new Position(center.getWorld().getName(), origin.getX(), origin.getY(), origin.getZ(),
                0.0F, 0.0F);
        service.run(() -> store(player, requested, json, position, taken));
    }

    private void store(Player player, String requested, String json, Position position, List<Display> taken) {
        String name = requested != null ? requested
                : service.store().get(BASE_NAME) == null ? BASE_NAME : service.freeName(BASE_NAME);
        if (!DisplayObject.validName(name)) {
            messages.get().send(player, "object.bad-name", "name", name);
            return;
        }
        if (service.store().get(name) != null || service.store().broken(name)) {
            messages.get().send(player, "object.exists", "name", name);
            return;
        }
        String file;
        try {
            library.parse(json, name);
            file = library.save(name, json);
        } catch (IOException | IllegalArgumentException exception) {
            messages.get().send(player, "model.save-failed");
            return;
        }
        service.createModel(player, name, file, position, result -> {
            if (result != ObjectStore.Result.OK) return;
            for (Display display : taken) {
                display.getScheduler().run(plugin, task -> display.remove(), null);
            }
            messages.get().send(player, "capture.done", "count", String.valueOf(taken.size()), "name", name);
        });
    }

    private static Map<String, Object> describe(Display display, Vector offset) {
        Map<String, Object> entity = new LinkedHashMap<>();
        if (display instanceof BlockDisplay block) {
            entity.put("id", "minecraft:block_display");
            entity.put("block_state", blockState(block.getBlock().getAsString()));
        } else if (display instanceof ItemDisplay holder) {
            Map<String, Object> item = item(holder.getItemStack());
            if (item == null) return null;
            entity.put("id", "minecraft:item_display");
            entity.put("item", item);
            entity.put("item_display", holder.getItemDisplayTransform().name().toLowerCase(Locale.ROOT));
        } else if (display instanceof TextDisplay text) {
            entity.put("id", "minecraft:text_display");
            describeText(text, entity);
        } else {
            return null;
        }

        Matrix4f world = new Matrix4f()
                .translate((float) offset.getX(), (float) offset.getY(), (float) offset.getZ())
                .mul(matrix(display));
        List<Float> values = new ArrayList<>(16);
        for (float value : Matrices.toRowMajor(world)) values.add(value);
        entity.put("transformation", values);
        entity.put("Tags", List.copyOf(display.getScoreboardTags()));
        entity.put("billboard", display.getBillboard().name().toLowerCase(Locale.ROOT));

        Display.Brightness brightness = display.getBrightness();
        if (brightness != null) {
            entity.put("brightness", Map.of("block", brightness.getBlockLight(), "sky", brightness.getSkyLight()));
        }
        if (display.isGlowing()) entity.put("Glowing", true);
        Color glow = display.getGlowColorOverride();
        if (glow != null) entity.put("glow_color_override", glow.asARGB());
        return entity;
    }

    @SuppressWarnings("deprecation")
    private static void describeText(TextDisplay text, Map<String, Object> entity) {
        entity.put("text", GsonComponentSerializer.gson().serialize(text.text()));
        Color background = text.getBackgroundColor();
        if (background != null) entity.put("background", background.asARGB());
        entity.put("default_background", text.isDefaultBackground());
        entity.put("text_opacity", (int) text.getTextOpacity());
        entity.put("line_width", text.getLineWidth());
        entity.put("shadow", text.isShadowed());
        entity.put("see_through", text.isSeeThrough());
        entity.put("alignment", text.getAlignment().name().toLowerCase(Locale.ROOT));
    }

    private static Map<String, Object> blockState(String data) {
        Map<String, Object> state = new LinkedHashMap<>();
        int open = data.indexOf('[');
        state.put("Name", open < 0 ? data : data.substring(0, open));
        if (open < 0) return state;
        Map<String, Object> properties = new LinkedHashMap<>();
        for (String pair : data.substring(open + 1, data.length() - 1).split(",")) {
            int equals = pair.indexOf('=');
            if (equals > 0) properties.put(pair.substring(0, equals), pair.substring(equals + 1));
        }
        state.put("Properties", properties);
        return state;
    }

    private static Map<String, Object> item(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = stack.getType().getKey().toString();
        String components = stack.hasItemMeta() ? stack.getItemMeta().getAsComponentString() : "";
        try {
            Bukkit.getItemFactory().createItemStack(id + components);
        } catch (IllegalArgumentException exception) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", id);
        if (!components.isEmpty() && !components.equals("[]")) item.put("component_string", components);
        return item;
    }
}
