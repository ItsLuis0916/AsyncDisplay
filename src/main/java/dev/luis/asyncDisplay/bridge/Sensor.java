package dev.luis.asyncDisplay.bridge;

import dev.luis.asyncDisplay.life.Sight;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.render.ApiHooks;
import dev.luis.asyncDisplay.render.Viewer;
import org.bukkit.Location;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Supplier;

final class Sensor implements ApiHooks.Tick {

    static final int NEAR = 1;
    static final int LOOK = 2;

    record Watch(double near, double look) {
    }

    record Ranges(double hysteresis, double padding) {
    }

    interface Fire {
        void edge(Viewer viewer, String name, int changed, int now);
    }

    private final Map<String, Watch> watched = new ConcurrentHashMap<>();
    private final Map<String, Map<UUID, Integer>> state = new HashMap<>();
    private final Supplier<Ranges> ranges;
    private final Fire fire;

    Sensor(Supplier<Ranges> ranges, Fire fire) {
        this.ranges = ranges;
        this.fire = fire;
    }

    void watch(String name, double near, double look) {
        double n = Double.isFinite(near) ? Math.max(0.0D, near) : 0.0D;
        double l = Double.isFinite(look) ? Math.max(0.0D, look) : 0.0D;
        if (n <= 0.0D && l <= 0.0D) watched.remove(name);
        else watched.put(name, new Watch(n, l));
    }

    Watch watching(String name) {
        return watched.get(name);
    }

    void forget(String name) {
        watched.remove(name);
    }

    void clear() {
        watched.clear();
    }

    @Override
    public void looks(ObjDoubleConsumer<String> sink) {
        watched.forEach((name, watch) -> sink.accept(name, watch.look()));
    }

    @Override
    public synchronized void after(Map<UUID, Viewer> online, Function<String, Target> targets) {
        if (watched.isEmpty()) {
            state.clear();
            return;
        }
        state.keySet().retainAll(watched.keySet());
        Ranges current = ranges.get();
        for (Map.Entry<String, Watch> entry : watched.entrySet()) {
            String name = entry.getKey();
            Target target = targets.apply(name);
            Map<UUID, Integer> flags = state.computeIfAbsent(name, ignored -> new HashMap<>());
            flags.keySet().retainAll(online.keySet());
            for (Map.Entry<UUID, Viewer> viewing : online.entrySet()) {
                UUID uuid = viewing.getKey();
                Viewer viewer = viewing.getValue();
                int was = flags.getOrDefault(uuid, 0);
                int now = target == null || !ApiHooks.sees(uuid, name) ? 0
                        : flags(was, viewer.eye(), viewer.sight(), target, entry.getValue(), current);
                if (now == was) continue;
                if (now == 0) flags.remove(uuid);
                else flags.put(uuid, now);
                fire.edge(viewer, name, now ^ was, now);
            }
        }
    }

    static int flags(int was, Location eye, double sight, Target target, Watch watch, Ranges ranges) {
        if (eye.getWorld() != target.world()) return 0;
        int now = 0;
        if (watch.near() > 0.0D && Sight.near((was & NEAR) != 0,
                Sight.distanceSquared(eye.getX(), eye.getY(), eye.getZ(), target.box()), watch.near(),
                ranges.hysteresis())) now |= NEAR;
        if (watch.look() > 0.0D) {
            double padding = (was & LOOK) != 0 ? ranges.padding() : 0.0D;
            double reach = Math.min(watch.look(), sight);
            boolean looks = target.panel() == null
                    ? Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.box(),
                    padding, reach)
                    : Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.panel(),
                    padding, reach);
            if (looks) now |= LOOK;
        }
        return now;
    }
}
