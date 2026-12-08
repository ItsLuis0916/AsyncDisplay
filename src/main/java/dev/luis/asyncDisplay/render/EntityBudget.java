package dev.luis.asyncDisplay.render;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class EntityBudget {

    public record Rules(int budget, double alwaysWithin, double behindWeight, double hysteresis, int changes) {

        public static final Rules OFF = new Rules(0, 0.0D, 1.0D, 0.0D, 0);

        public boolean on() {
            return budget > 0;
        }
    }

    public record Item(String name, World world, double x, double y, double z, double size, double range, int cost,
                       int farCost, double farFrom) {

        public Item plus(int more) {
            return new Item(name, world, x, y, z, size, range, cost + more, farCost + more, farFrom);
        }

        int costAt(double distance) {
            return distance > farFrom ? farCost : cost;
        }
    }

    private record Ranked(Item item, double score, int cost, boolean known, boolean admitted) {
    }

    private record Plan(Set<String> rejected, Set<String> known) {
    }

    private static final Plan EMPTY = new Plan(Set.of(), Set.of());

    private final Rules rules;
    private final Map<UUID, Plan> plans = new ConcurrentHashMap<>();

    public EntityBudget(Rules rules) {
        this.rules = rules == null ? Rules.OFF : rules;
    }

    public Rules rules() {
        return rules;
    }

    public boolean allows(UUID viewer, String name) {
        if (!ApiHooks.sees(viewer, name)) return false;
        if (!rules.on()) return true;
        Plan plan = plans.get(viewer);
        return plan == null || !plan.rejected().contains(name);
    }

    public int rejected(UUID viewer) {
        Plan plan = plans.get(viewer);
        return plan == null ? 0 : plan.rejected().size();
    }

    public void plan(Map<UUID, Viewer> online, Collection<Item> items) {
        if (!rules.on()) return;
        plans.keySet().retainAll(online.keySet());
        for (Map.Entry<UUID, Viewer> entry : online.entrySet()) {
            Viewer viewer = entry.getValue();
            if (viewer.bedrock()) {
                plans.remove(entry.getKey());
                continue;
            }
            plans.put(entry.getKey(), choose(viewer, items, plans.getOrDefault(entry.getKey(), EMPTY)));
        }
    }

    Plan choose(Viewer viewer, Collection<Item> items, Plan before) {
        Location eye = viewer.eye();
        List<Ranked> ranked = new ArrayList<>();
        Set<String> known = new HashSet<>();
        int total = 0;
        for (Item item : items) {
            if (item.world() != eye.getWorld()) continue;
            double dx = item.x() - eye.getX();
            double dy = item.y() - eye.getY();
            double dz = item.z() - eye.getZ();
            double squared = dx * dx + dy * dy + dz * dz;
            if (squared > item.range() * item.range()) continue;
            double distance = Math.sqrt(squared);
            int cost = Math.max(0, item.costAt(distance));
            boolean admitted = !before.rejected().contains(item.name());
            double score;
            if (distance <= rules.alwaysWithin()) {
                score = Double.POSITIVE_INFINITY;
            } else {
                score = Math.max(0.01D, item.size()) / Math.max(1.0D, distance);
                if (!ViewCone.sees(eye, item.world(), item.x(), item.y(), item.z(), item.size() / 2.0D,
                        ViewCone.cos(), 0.0D)) score *= rules.behindWeight();
                if (admitted) score *= 1.0D + rules.hysteresis();
            }
            known.add(item.name());
            ranked.add(new Ranked(item, score, cost, before.known().contains(item.name()), admitted));
            total += cost;
        }
        if (total <= rules.budget()) return new Plan(Set.of(), known);

        ranked.sort(Comparator.comparingDouble(Ranked::score).reversed());
        int left = rules.budget();
        List<Ranked> out = new ArrayList<>();
        for (Ranked entry : ranked) {
            if (entry.score() == Double.POSITIVE_INFINITY || entry.cost() <= left) {
                left -= entry.cost();
                continue;
            }
            out.add(entry);
        }
        Set<String> rejected = new HashSet<>();
        int dropped = 0;
        for (int i = out.size() - 1; i >= 0; i--) {
            Ranked entry = out.get(i);
            boolean shown = entry.known() && entry.admitted();
            if (shown && rules.changes() > 0 && dropped++ >= rules.changes()) continue;
            rejected.add(entry.item().name());
        }
        return new Plan(rejected, known);
    }
}
