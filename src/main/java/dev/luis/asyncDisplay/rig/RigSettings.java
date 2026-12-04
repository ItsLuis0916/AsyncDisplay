package dev.luis.asyncDisplay.rig;

import org.bukkit.configuration.ConfigurationSection;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public record RigSettings(String mineSkinKey,
                          String mineSkinUrl,
                          String userAgent,
                          String visibility,
                          String uploadName,
                          long minDelayMillis,
                          long limitedDelayMillis,
                          long retryMillis,
                          int timeoutSeconds,
                          String textureHost,
                          String profileName,
                          int stepTicks,
                          double lodDistance,
                          double lodHysteresis,
                          String idle,
                          String sitting,
                          double stride,
                          float legAngle,
                          float armAngle,
                          float maxPitch,
                          float epsilon,
                          float viewRange,
                          String cacheFolder,
                          RigMath.Head head,
                          float scaleBase,
                          double nameGap,
                          Map<Gear, RigMath.Anchor> gear,
                          int blendTicks,
                          int leadTicks,
                          float kneeAngle) {

    private static final long MINUTE = 60_000L;

    public static RigSettings read(ConfigurationSection file, String textureHost) {
        String root = "npc.rig.";
        return new RigSettings(
                file.getString(root + "mineskin-key", "").trim(),
                file.getString(root + "mineskin-url", "https://api.mineskin.org/v2/generate"),
                file.getString(root + "user-agent", "AsyncDisplay"),
                file.getString(root + "visibility", "unlisted"),
                file.getString(root + "upload-name", "asyncdisplay-rig"),
                Math.max(0L, file.getLong(root + "min-delay-millis", 1000L)),
                Math.max(1000L, file.getLong(root + "limited-delay-millis", 60_000L)),
                Math.max(1L, file.getLong(root + "retry-minutes", 10L)) * MINUTE,
                Math.max(1, file.getInt(root + "timeout-seconds", 30)),
                textureHost,
                file.getString(root + "profile-name", "AsyncDisplay"),
                Math.max(1, file.getInt(root + "step-ticks", 2)),
                Math.max(0.0D, file.getDouble(root + "lod-distance", 24.0D)),
                Math.max(0.0D, file.getDouble(root + "lod-hysteresis", 4.0D)),
                file.getString(root + "idle", "breathe"),
                file.getString(root + "sitting", "sitting"),
                Math.max(0.1D, file.getDouble(root + "walk.stride", 1.4D)),
                (float) file.getDouble(root + "walk.leg-angle", 35.0D),
                (float) file.getDouble(root + "walk.arm-angle", 25.0D),
                (float) file.getDouble(root + "max-head-pitch", 80.0D),
                (float) Math.max(1.0E-5D, file.getDouble(root + "change-epsilon", 0.001D)),
                (float) Math.max(0.1D, file.getDouble(root + "view-range", 16.0D)),
                file.getString(root + "cache-folder", "skins/rig"),
                new RigMath.Head(
                        (float) Math.max(0.01D, file.getDouble(root + "head.size", 0.5D)),
                        (float) file.getDouble(root + "head.center-y", -0.25D),
                        (float) file.getDouble(root + "head.yaw", 180.0D)),
                (float) Math.max(0.01D, file.getDouble(root + "scale-base", 0.9375D)),
                file.getDouble(root + "name-gap", 0.125D),
                gear(file, root + "equipment."),
                Math.max(0, file.getInt(root + "blend-ticks", 6)),
                Math.max(0, file.getInt(root + "lead-ticks", 2)),
                (float) file.getDouble(root + "walk.knee-angle", 0.0D));
    }

    private static Map<Gear, RigMath.Anchor> gear(ConfigurationSection file, String root) {
        Map<Gear, RigMath.Anchor> result = new EnumMap<>(Gear.class);
        for (Gear gear : Gear.values()) {
            String path = root + gear.key() + ".";
            RigMath.Anchor fallback = gear.fallback();
            result.put(gear, new RigMath.Anchor(
                    file.getString(path + "display", fallback.display()),
                    vector(file.getDoubleList(path + "offset"), fallback.offset()),
                    vector(file.getDoubleList(path + "rotation"), fallback.rotation()),
                    (float) Math.max(0.01D, file.getDouble(path + "scale", fallback.scale()))));
        }
        return result;
    }

    private static Vector3f vector(List<Double> values, Vector3f fallback) {
        if (values.size() != 3) return fallback;
        return new Vector3f(values.get(0).floatValue(), values.get(1).floatValue(), values.get(2).floatValue());
    }

    public double nameTop(float drop, double scale) {
        return RigMath.top(drop) * scaleBase * scale + nameGap;
    }

    public boolean far(double distanceSquared, boolean wasFar) {
        if (lodDistance <= 0.0D) return false;
        double limit = wasFar ? Math.max(0.0D, lodDistance - lodHysteresis) : lodDistance;
        return distanceSquared > limit * limit;
    }

    public boolean uploads() {
        return !mineSkinKey.isBlank();
    }
}
