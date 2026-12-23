package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.life.Panel;
import dev.luis.asyncDisplay.life.Sight;
import dev.luis.asyncDisplay.life.SpatialIndex;
import dev.luis.asyncDisplay.life.Target;
import org.bukkit.Location;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Gaze {

    public record Look(double ray, double widget, boolean click, boolean facing) {
    }

    private record Spot(Target target, double x, double y, double z, double radius, double sight, LookHint.Spot hint,
                        double click, double widget) {
    }

    private record Field(SpatialIndex<Spot> index, List<Spot> all, double base, boolean hints) {

        private List<Spot> near(Location eye, double playerReach) {
            return playerReach > base ? all : index.at(eye.getWorld(), index.cell(eye.getX()), index.cell(eye.getZ()));
        }
    }

    private static final class Draft {
        private Target target;
        private double sight;
        private LookHint.Spot hint;
        private double click;
        private double widget;
    }

    private static final int CELL = 16;
    private static final double SLACK = 1.0D;
    private static final Look NOTHING = new Look(0.0D, 0.0D, false, false);

    private final Map<String, Draft> drafts = new LinkedHashMap<>();
    private volatile Field field = new Field(new SpatialIndex<>(CELL), List.of(), 0.0D, false);

    private Draft draft(String name, Target target) {
        Draft draft = drafts.computeIfAbsent(name, ignored -> new Draft());
        draft.target = target;
        return draft;
    }

    public void sight(String name, Target target, double reach) {
        if (target == null || reach <= 0.0D) return;
        Draft draft = draft(name, target);
        draft.sight = Math.max(draft.sight, reach);
    }

    public void click(String name, Target target, double reach) {
        if (target == null || reach <= 0.0D) return;
        Draft draft = draft(name, target);
        draft.click = Math.max(draft.click, reach);
    }

    public void hint(LookHint.Spot spot, Target target) {
        if (target != null) draft(spot.name(), target).hint = spot;
    }

    public void widget(String name, Target target, double reach) {
        if (target == null || reach <= 0.0D) return;
        Draft draft = draft(name, target);
        draft.widget = Math.max(draft.widget, reach);
    }

    public void publish(double base, double padding) {
        List<Spot> next = new ArrayList<>(drafts.size());
        boolean hints = false;
        for (Draft draft : drafts.values()) {
            next.add(spot(draft, padding + SLACK));
            hints |= draft.hint != null;
        }
        drafts.clear();
        if (field.base() == base && next.equals(field.all())) return;
        SpatialIndex<Spot> index = new SpatialIndex<>(CELL);
        for (Spot spot : next) {
            double reach = spot.radius() + Math.max(Math.max(spot.sight(), spot.click()),
                    Math.max(spot.widget(), spot.hint() == null ? 0.0D : Math.max(base, spot.hint().reach())));
            index.add(spot, index.cells(spot.target().world(), spot.x() - reach, spot.z() - reach,
                    spot.x() + reach, spot.z() + reach));
        }
        field = new Field(index, List.copyOf(next), base, hints);
    }

    private static Spot spot(Draft draft, double slack) {
        Panel panel = draft.target.panel();
        BoundingBox box = draft.target.box();
        double x = panel == null ? box.getCenterX() : panel.x();
        double y = panel == null ? box.getCenterY() : panel.y();
        double z = panel == null ? box.getCenterZ() : panel.z();
        double radius = length(Math.max(box.getMaxX() - x, x - box.getMinX()),
                Math.max(box.getMaxY() - y, y - box.getMinY()), Math.max(box.getMaxZ() - z, z - box.getMinZ()));
        if (panel != null) {
            radius = Math.max(radius, length(panel.halfWidth(),
                    Math.max(Math.abs(panel.bottom()), Math.abs(panel.top())), 0.0D));
        }
        return new Spot(draft.target, x, y, z, radius + slack, draft.sight, draft.hint, draft.click, draft.widget);
    }

    public boolean hints() {
        return field.hints();
    }

    public Look look(Location eye, double hand, double click, double cos) {
        List<Spot> near = field.near(eye, hand);
        if (near.isEmpty()) return NOTHING;
        double turn = Math.toRadians(eye.getYaw());
        double tilt = Math.toRadians(eye.getPitch());
        double flat = Math.cos(tilt);
        double dx = -Math.sin(turn) * flat;
        double dy = -Math.sin(tilt);
        double dz = Math.cos(turn) * flat;
        double ray = 0.0D;
        double widget = 0.0D;
        boolean clicked = false;
        boolean facing = false;
        for (int i = 0; i < near.size(); i++) {
            Spot spot = near.get(i);
            if (spot.target().world() != eye.getWorld()) continue;
            double ox = spot.x() - eye.getX();
            double oy = spot.y() - eye.getY();
            double oz = spot.z() - eye.getZ();
            double away = ox * ox + oy * oy + oz * oz;
            if (spot.widget() > widget && within(away, spot.widget() + spot.radius())) widget = spot.widget();
            double swing = Math.min(click, spot.click());
            double reach = Math.max(Math.max(spot.sight(), swing),
                    hand < 0.0D || spot.hint() == null ? 0.0D : Math.max(hand, spot.hint().reach()));
            if (reach <= 0.0D || !within(away, reach + spot.radius())) continue;
            if (!facing && swing > 0.0D) facing = faces(spot.target().box(), eye, dx, dy, dz, cos, swing);
            double along = ox * dx + oy * dy + oz * dz;
            double close = spot.radius() * spot.radius();
            if (away > close && (along <= 0.0D || away - along * along > close)) continue;
            ray = Math.max(ray, reach);
            clicked |= swing > 0.0D;
        }
        return new Look(Math.max(ray, widget), widget, clicked, facing);
    }

    public LookHint.Spot hinted(Location eye, double hand, double sight) {
        List<Spot> near = field.near(eye, hand);
        LookHint.Spot best = null;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < near.size(); i++) {
            Spot spot = near.get(i);
            if (spot.hint() == null || spot.target().world() != eye.getWorld()) continue;
            double reach = Math.min(sight, Math.max(hand, spot.hint().reach()));
            double distance = LookHint.distance(spot.target(), eye, reach);
            if (Double.isNaN(distance) || distance >= nearest) continue;
            nearest = distance;
            best = spot.hint();
        }
        return best;
    }

    private static double length(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static boolean within(double squared, double reach) {
        return squared <= reach * reach;
    }

    private static boolean faces(BoundingBox box, Location eye, double dx, double dy, double dz, double cos,
                                 double reach) {
        if (cos > 1.0D || Sight.distanceSquared(eye.getX(), eye.getY(), eye.getZ(), box) > reach * reach) return false;
        double tx = box.getCenterX() - eye.getX();
        double ty = box.getCenterY() - eye.getY();
        double tz = box.getCenterZ() - eye.getZ();
        double length = length(tx, ty, tz);
        return length < 1.0E-6D || tx * dx + ty * dy + tz * dz >= cos * length;
    }
}
