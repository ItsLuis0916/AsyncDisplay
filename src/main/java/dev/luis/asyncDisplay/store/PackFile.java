package dev.luis.asyncDisplay.store;

import dev.luis.asyncDisplay.model.ModelSpec;
import dev.luis.asyncDisplay.npc.WalkPath;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class PackFile {

    public static final int FORMAT = 1;
    public static final String SUFFIX = ".zip";
    public static final String INFO = "pack.yml";
    public static final String EMOTES = "emotes.yml";

    private static final Pattern OBJECT = Pattern.compile("objects/([a-z0-9_-]{1,48})\\.yml");
    private static final Pattern SKIN = Pattern.compile("skins/([0-9a-f]{32})\\.yml");
    private static final Pattern MODEL = Pattern.compile("models/([^/\\\\]{1,64})\\.json");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final Set<String> FOLDERS = Set.of("objects/", "skins/", "models/");
    private static final Pattern EMOTES_HEAD = Pattern.compile("(?m)^emotes:[ \\t]*(#.*)?\\r?\\n");
    private static final Pattern ANY_EMOTES = Pattern.compile("(?m)^emotes:");
    private static final Pattern CHILD = Pattern.compile("(?m)^( +)[^\\s#]");
    private static final int STEM = 44;
    private static final int GROUP_STEM = Groups.MAX - 4;

    public record Limits(long maxBytes, long maxFileBytes, int maxFiles) {
    }

    public record Pack(YamlConfiguration info, Map<String, String> objects, Map<String, String> skins,
                       Map<String, String> models, String emotes) {
    }

    public record Origin(String world, double x, double y, double z, float yaw) {
    }

    public static final class Refused extends IOException {

        private final String key;
        private final String detail;

        public Refused(String key, String detail) {
            super(key);
            this.key = key;
            this.detail = shown(detail);
        }

        public String key() {
            return key;
        }

        public String detail() {
            return detail;
        }
    }

    private PackFile() {
    }

    public static String fileName(String raw) {
        if (raw == null) return null;
        String name = raw.trim().toLowerCase(Locale.ROOT);
        if (name.endsWith(SUFFIX)) name = name.substring(0, name.length() - SUFFIX.length());
        return NAME.matcher(name).matches() ? name : null;
    }

    public static String shown(String raw) {
        if (raw == null) return "";
        String clean = raw.replaceAll("[^A-Za-z0-9_./-]", "?");
        return clean.length() > 64 ? clean.substring(0, 64) + "…" : clean;
    }

    public static byte[] write(Pack pack) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            entry(zip, INFO, pack.info().saveToString());
            for (Map.Entry<String, String> object : new TreeMap<>(pack.objects()).entrySet()) {
                entry(zip, "objects/" + object.getKey() + ".yml", object.getValue());
            }
            for (Map.Entry<String, String> skin : new TreeMap<>(pack.skins()).entrySet()) {
                entry(zip, "skins/" + skin.getKey() + ".yml", skin.getValue());
            }
            for (Map.Entry<String, String> model : new TreeMap<>(pack.models()).entrySet()) {
                entry(zip, "models/" + model.getKey() + ".json", model.getValue());
            }
            if (!pack.emotes().isEmpty()) entry(zip, EMOTES, pack.emotes());
        }
        return bytes.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    public static Pack read(InputStream input, Limits limits, boolean infoOnly) throws IOException {
        Map<String, String> objects = new TreeMap<>();
        Map<String, String> skins = new TreeMap<>();
        Map<String, String> models = new TreeMap<>();
        Set<String> seen = new HashSet<>();
        String info = null;
        String emotes = "";
        long total = 0L;
        int files = 0;
        try (ZipInputStream zip = new ZipInputStream(input, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (++files > limits.maxFiles()) throw new Refused("pack.too-big", name);
                if (!seen.add(name)) throw new Refused("pack.unexpected", name);
                if (entry.isDirectory()) {
                    if (!FOLDERS.contains(name)) throw new Refused("pack.unexpected", name);
                    continue;
                }
                Matcher object = OBJECT.matcher(name);
                Matcher skin = SKIN.matcher(name);
                Matcher model = MODEL.matcher(name);
                boolean known = name.equals(INFO) || name.equals(EMOTES) || object.matches() || skin.matches()
                        || model.matches() && ModelSpec.validFile(model.group(1));
                if (!known) throw new Refused("pack.unexpected", name);
                if (infoOnly && !name.equals(INFO)) continue;
                byte[] data = bounded(zip, Math.min(limits.maxFileBytes(), limits.maxBytes() - total), name);
                total += data.length;
                String text = new String(data, StandardCharsets.UTF_8);
                if (name.equals(INFO)) info = text;
                else if (name.equals(EMOTES)) emotes = text;
                else if (object.matches()) objects.put(object.group(1), text);
                else if (skin.matches()) skins.put(skin.group(1), text);
                else models.put(model.group(1), text);
                if (infoOnly) break;
            }
        }
        if (info == null) throw new Refused("pack.no-info", INFO);
        YamlConfiguration yaml = parse(info, INFO);
        int format = yaml.getInt("format", 0);
        if (format < 1 || format > FORMAT) throw new Refused("pack.format", String.valueOf(format));
        if (!infoOnly) {
            for (Map.Entry<String, String> object : objects.entrySet()) {
                try {
                    DisplayObject.parse(object.getKey(), object.getValue());
                } catch (InvalidConfigurationException exception) {
                    throw new Refused("pack.damaged", "objects/" + object.getKey() + ".yml");
                }
            }
            if (objects.isEmpty()) throw new Refused("pack.damaged", "objects/");
            if (!emotes.isEmpty()) parse(emotes, EMOTES);
        }
        return new Pack(yaml, objects, skins, models, emotes);
    }

    private static YamlConfiguration parse(String text, String name) throws Refused {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException exception) {
            throw new Refused("pack.damaged", name);
        }
        return yaml;
    }

    private static byte[] bounded(InputStream input, long limit, String name) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long size = 0L;
        int read;
        while ((read = input.read(buffer)) > 0) {
            size += read;
            if (size > limit) throw new Refused("pack.too-big", name);
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    public static Origin origin(Collection<Position> positions, float yaw) {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        String world = "";
        for (Position at : positions) {
            minX = Math.min(minX, at.x());
            maxX = Math.max(maxX, at.x());
            minZ = Math.min(minZ, at.z());
            maxZ = Math.max(maxZ, at.z());
            minY = Math.min(minY, at.y());
            if (world.isEmpty()) world = at.world();
        }
        if (positions.isEmpty()) return new Origin(world, 0.0D, 0.0D, 0.0D, yaw);
        return new Origin(world, round((minX + maxX) / 2.0D), round(minY), round((minZ + maxZ) / 2.0D), yaw);
    }

    public static float snap(float yaw, float step) {
        float value = step > 0.0F ? Math.round(yaw / step) * step : yaw;
        return wrap(value);
    }

    public static float turn(float facing, float packYaw, float step) {
        return wrap(snap(facing, step) - packYaw);
    }

    public static void relative(ConfigurationSection config, Position at, Origin origin) {
        config.set("position.world", null);
        config.set("position.x", round(at.x() - origin.x()));
        config.set("position.y", round(at.y() - origin.y()));
        config.set("position.z", round(at.z() - origin.z()));
        config.set("position.yaw", round(at.yaw()));
        config.set("position.pitch", round(at.pitch()));
        List<String> points = config.getStringList("path.points");
        if (!points.isEmpty()) {
            config.set("path.points", WalkPath.shift(points, -origin.x(), -origin.y(), -origin.z()));
        }
    }

    public static void place(ConfigurationSection config, Position target, float turn) {
        Position at = Position.read(config);
        double[] flat = rotate(at.x(), at.z(), turn);
        new Position(target.world(), target.x() + flat[0], target.y() + at.y(), target.z() + flat[1],
                wrap(at.yaw() + turn), at.pitch()).write(config);
        List<String> points = config.getStringList("path.points");
        if (!points.isEmpty()) {
            List<String> placed = new ArrayList<>();
            for (String raw : points) {
                WalkPath.Point point = WalkPath.parse(raw);
                if (point == null) {
                    placed.add(raw);
                    continue;
                }
                double[] turned = rotate(point.x(), point.z(), turn);
                placed.add(WalkPath.format(new WalkPath.Point(target.x() + turned[0], target.y() + point.y(),
                        target.z() + turned[1], point.pauseMillis())));
            }
            config.set("path.points", placed);
        }
        if (config.isConfigurationSection("attach.offset")) {
            double[] offset = rotate(config.getDouble("attach.offset.x"), config.getDouble("attach.offset.z"), turn);
            config.set("attach.offset.x", round(offset[0]));
            config.set("attach.offset.z", round(offset[1]));
        }
    }

    public static double[] rotate(double x, double z, float turn) {
        if (turn == 0.0F) return new double[]{x, z};
        double radians = Math.toRadians(turn);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new double[]{x * cos - z * sin, z * cos + x * sin};
    }

    public static Map<String, String> renames(Collection<String> wanted, Predicate<String> taken, int max) {
        Map<String, String> result = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        int stemMax = max == Groups.MAX ? GROUP_STEM : STEM;
        for (String name : wanted) {
            String free = name;
            if (taken.test(free) || used.contains(free)) {
                String stem = name.length() > stemMax ? name.substring(0, stemMax) : name;
                int number = 2;
                do {
                    free = stem + "-" + number++;
                } while (taken.test(free) || used.contains(free));
            }
            used.add(free);
            result.put(name, free);
        }
        return result;
    }

    public static Set<String> strings(ConfigurationSection config) {
        Set<String> found = new LinkedHashSet<>();
        for (Object value : config.getValues(true).values()) {
            if (value instanceof String text) found.add(text);
            else if (value instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof String text) found.add(text);
                }
            }
        }
        return found;
    }

    public static boolean console(ConfigurationSection config) {
        for (String text : strings(config)) {
            String value = text.trim().toUpperCase(Locale.ROOT);
            if (value.equals("CONSOLE") || value.startsWith("CONSOLE:")) return true;
        }
        return false;
    }

    public static String emoteKey(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static Set<String> usedEmotes(Collection<? extends ConfigurationSection> configs, Set<String> own) {
        Set<String> used = new java.util.TreeSet<>();
        for (ConfigurationSection config : configs) {
            for (String text : strings(config)) {
                String key = emoteKey(text);
                if (own.contains(key)) used.add(key);
            }
        }
        return used;
    }

    public static String insertEmotes(String file, String block) {
        String body = block.substring(block.indexOf('\n') + 1);
        Matcher head = EMOTES_HEAD.matcher(file);
        String merged;
        if (head.find()) {
            Matcher child = CHILD.matcher(file.substring(head.end()));
            int indent = child.find() ? child.group(1).length() : 2;
            String extra = " ".repeat(Math.max(0, indent - 2));
            merged = file.substring(0, head.end()) + body.replaceAll("(?m)^(?=.)", extra) + file.substring(head.end());
        } else if (ANY_EMOTES.matcher(file).find()) {
            return null;
        } else {
            merged = (file.isEmpty() || file.endsWith("\n") ? file : file + "\n") + block;
        }
        YamlConfiguration check = new YamlConfiguration();
        try {
            check.loadFromString(merged);
        } catch (InvalidConfigurationException exception) {
            return null;
        }
        return merged;
    }

    public static boolean emoteName(String key) {
        return NAME.matcher(key).matches();
    }

    private static float wrap(float yaw) {
        float value = yaw % 360.0F;
        if (value >= 180.0F) value -= 360.0F;
        if (value < -180.0F) value += 360.0F;
        return value;
    }

    private static double round(double value) {
        return Math.round(value * 1000.0D) / 1000.0D;
    }

    public static void restore(Path file, String before) throws IOException {
        if (before == null) Files.deleteIfExists(file);
        else Files.writeString(file, before, StandardCharsets.UTF_8);
    }

    public static Position ahead(Position at, double distance) {
        double yaw = Math.toRadians(at.yaw());
        return new Position(at.world(), at.x() - Math.sin(yaw) * distance, at.y(), at.z() + Math.cos(yaw) * distance,
                at.yaw(), at.pitch());
    }
}
