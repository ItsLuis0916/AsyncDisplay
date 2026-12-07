package dev.luis.asyncDisplay.stats;

import dev.luis.asyncDisplay.life.Sight;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.render.Viewer;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public final class LookCounter {

    record Part(String root, Target target) {
    }

    private final Map<UUID, String> looking = new HashMap<>();
    private long ticks;

    public void tick(Collection<DisplayObject> objects, Map<UUID, Viewer> online, Function<String, Target> targets,
                     Function<String, DisplayObject> lookup, ObjectStats stats, int period) {
        ticks += period;
        StatsSettings settings = stats.settings();
        if (!settings.enabled() || online.isEmpty()) {
            looking.clear();
            return;
        }
        if (ticks % settings.lookTicks() >= period) return;
        looking.keySet().retainAll(online.keySet());
        List<Part> parts = new ArrayList<>();
        for (DisplayObject object : objects) {
            Target target = targets.apply(object.name());
            if (target != null) parts.add(new Part(ObjectStats.root(object, lookup), target));
        }
        for (Map.Entry<UUID, Viewer> entry : online.entrySet()) {
            UUID uuid = entry.getKey();
            Viewer viewer = entry.getValue();
            String before = looking.get(uuid);
            String now = aimed(parts, viewer.eye(), before, Math.min(settings.lookRange(), viewer.sight()),
                    settings.lookPadding());
            if (now == null) {
                looking.remove(uuid);
                continue;
            }
            looking.put(uuid, now);
            if (!now.equals(before)) stats.look(now, uuid);
        }
    }

    static String aimed(List<Part> parts, Location eye, String before, double reach, double padding) {
        String best = null;
        double nearest = reach;
        for (Part part : parts) {
            Target target = part.target();
            if (target.world() != eye.getWorld()) continue;
            double pad = part.root().equals(before) ? padding : 0.0D;
            double limit = nearest + pad;
            if (Sight.distanceSquared(eye.getX(), eye.getY(), eye.getZ(), target.box()) > limit * limit) continue;
            double distance = target.panel() == null
                    ? Sight.hit(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.box(), pad,
                    limit)
                    : Sight.hit(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.panel(), pad,
                    limit);
            if (Double.isNaN(distance) || distance > limit) continue;
            nearest = Math.min(reach, distance);
            best = part.root();
        }
        return best;
    }
}
