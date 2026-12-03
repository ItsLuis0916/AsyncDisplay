package dev.luis.asyncDisplay.npc;

import java.util.ArrayList;
import java.util.List;

public final class WalkPath {

    public enum Mode {
        LOOP,
        BOUNCE
    }

    public record Point(double x, double y, double z, long pauseMillis) {
    }

    public record Sample(double x, double y, double z, float yaw, boolean moving) {
    }

    private record Leg(Point from, Point to, long start, long duration, float yaw, boolean moving) {
    }

    private static final double FLAT = 1.0E-6D;

    private final List<Leg> legs = new ArrayList<>();
    private final Point first;
    private final float restYaw;
    private long total;

    public WalkPath(List<Point> points, double speed, Mode mode, float restYaw) {
        this.first = points.get(0);
        this.restYaw = restYaw;
        List<Point> order = new ArrayList<>(points);
        if (mode == Mode.BOUNCE) {
            for (int i = points.size() - 2; i > 0; i--) order.add(points.get(i));
        }
        int size = order.size();
        float[] heading = new float[size];
        float last = restYaw;
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < size; i++) {
                Point from = order.get(i);
                Point to = order.get((i + 1) % size);
                double dx = to.x() - from.x();
                double dz = to.z() - from.z();
                if (dx * dx + dz * dz > FLAT) last = (float) Math.toDegrees(Math.atan2(-dx, dz));
                heading[i] = last;
            }
        }
        for (int i = 0; i < size; i++) {
            Point from = order.get(i);
            Point to = order.get((i + 1) % size);
            add(from, from, from.pauseMillis(), heading[(i + size - 1) % size], false);
            double dx = to.x() - from.x();
            double dy = to.y() - from.y();
            double dz = to.z() - from.z();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            add(from, to, Math.round(distance / Math.max(0.01D, speed) * 1000.0D), heading[i], true);
        }
    }

    private void add(Point from, Point to, long duration, float yaw, boolean moving) {
        if (duration <= 0L) return;
        legs.add(new Leg(from, to, total, duration, yaw, moving));
        total += duration;
    }

    public Sample at(long millis) {
        if (total <= 0L) return new Sample(first.x(), first.y(), first.z(), restYaw, false);
        long time = Math.floorMod(millis, total);
        Leg leg = legs.get(0);
        for (Leg candidate : legs) {
            if (candidate.start() > time) break;
            leg = candidate;
        }
        double part = (time - leg.start()) / (double) leg.duration();
        Point from = leg.from();
        Point to = leg.to();
        return new Sample(from.x() + (to.x() - from.x()) * part,
                from.y() + (to.y() - from.y()) * part,
                from.z() + (to.z() - from.z()) * part,
                leg.yaw(), leg.moving());
    }

    public static Point parse(String raw) {
        if (raw == null) return null;
        String[] parts = raw.trim().split("\\s+");
        if (parts.length < 3 || parts.length > 4) return null;
        try {
            double x = Double.parseDouble(parts[0]);
            double y = Double.parseDouble(parts[1]);
            double z = Double.parseDouble(parts[2]);
            long pause = parts.length == 4 ? Long.parseLong(parts[3]) : 0L;
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || pause < 0L) return null;
            return new Point(x, y, z, pause);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public static String format(Point point) {
        return round(point.x()) + " " + round(point.y()) + " " + round(point.z()) + " " + point.pauseMillis();
    }

    public static List<String> shift(List<String> points, double x, double y, double z) {
        return points.stream().map(raw -> {
            Point point = parse(raw);
            return point == null ? raw
                    : format(new Point(point.x() + x, point.y() + y, point.z() + z, point.pauseMillis()));
        }).toList();
    }

    private static double round(double value) {
        return Math.round(value * 1000.0D) / 1000.0D;
    }
}
