package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.render.Viewer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class LifeEngine {

    public record Stats(int objects, int watching, int running, int checks, int changes, long micros) {
    }

    private record Click(String name, UUID viewer, Trigger trigger) {
    }

    private static final long MILLIS_PER_TICK = 50L;

    private static final class Presence {
        private final Player player;
        private final Timeline timeline;
        private Object handle;
        private long looking;
        private long inside;
        private Overlay applied = Overlay.NONE;

        private Presence(Player player, Timeline timeline, Object handle) {
            this.player = player;
            this.timeline = timeline;
            this.handle = handle;
        }
    }

    private static final class Subject {
        private final DisplayObject source;
        private final List<Reaction> reactions;
        private final IdleClock[] clocks;
        private final Map<UUID, Presence> presences = new HashMap<>();
        private final Map<UUID, long[]> cooldowns = new HashMap<>();
        private double reach;
        private boolean looks;
        private boolean nears;
        private boolean idles;
        private long occupied;
        private Target target;
        private SpatialIndex.Cells cells;

        private Subject(DisplayObject source, List<Reaction> reactions, long now) {
            this.source = source;
            this.reactions = reactions;
            this.clocks = new IdleClock[reactions.size()];
            for (int slot = 0; slot < reactions.size(); slot++) {
                Reaction reaction = reactions.get(slot);
                switch (reaction.trigger()) {
                    case LOOK, LOOK_AWAY -> looks = true;
                    case NEAR, LEAVE -> nears = true;
                    case IDLE -> {
                        idles = true;
                        if (reaction.everyMillis() > 0L) clocks[slot] = new IdleClock(reaction.everyMillis(), now);
                    }
                    case LEFT_CLICK, RIGHT_CLICK -> {
                    }
                }
                reach = Math.max(reach, reaction.range());
            }
        }
    }

    private static final class Session {
        private World world;
        private int x;
        private int z;
        private int version = -1;
        private List<Subject> nearby = List.of();
    }

    private final LifeSettings settings;
    private final Stage stage;
    private final Effects effects;
    private final SpatialIndex<Subject> index;
    private final Map<String, Subject> subjects = new ConcurrentHashMap<>();
    private final Map<String, DisplayObject> plain = new HashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final ConcurrentLinkedQueue<Click> clicks = new ConcurrentLinkedQueue<>();

    private long ticks;
    private boolean dirty;
    private int checks;
    private int changes;
    private volatile Stats stats = new Stats(0, 0, 0, 0, 0, 0L);

    public LifeEngine(LifeSettings settings, Stage stage, Effects effects) {
        this.settings = settings;
        this.stage = stage;
        this.effects = effects;
        this.index = new SpatialIndex<>(settings.cellSize());
    }

    public boolean click(String name, UUID viewer, boolean left) {
        Subject subject = subjects.get(name);
        if (subject == null) return false;
        Trigger trigger = left ? Trigger.LEFT_CLICK : Trigger.RIGHT_CLICK;
        for (Reaction reaction : subject.reactions) {
            if (reaction.trigger() != trigger) continue;
            clicks.add(new Click(name, viewer, trigger));
            return true;
        }
        return false;
    }

    public Stats stats() {
        return stats;
    }

    public void tick(Collection<DisplayObject> objects, Map<UUID, Viewer> online, List<UUID> reborn, long now,
                     int period) {
        long started = System.nanoTime();
        ticks += period;
        checks = 0;
        changes = 0;
        for (int i = 0; i < reborn.size(); i++) {
            for (Subject subject : subjects.values()) subject.presences.remove(reborn.get(i));
            sessions.remove(reborn.get(i));
        }
        sync(objects, now);
        if (subjects.isEmpty()) {
            sessions.clear();
            clicks.clear();
            stage.flush();
            stats = new Stats(0, 0, 0, 0, 0, (System.nanoTime() - started) / 1000L);
            return;
        }

        boolean lookTick = ticks % settings.lookTicks() < period;
        boolean nearTick = ticks % settings.nearTicks() < period;
        for (Map.Entry<String, Subject> entry : subjects.entrySet()) locate(entry.getKey(), entry.getValue());
        if (dirty) rebuild();
        if (nearTick || lookTick) enroll(online);
        clicked(online, now);

        int watching = 0;
        int running = 0;
        for (Map.Entry<String, Subject> entry : subjects.entrySet()) {
            Subject subject = entry.getValue();
            String name = entry.getKey();
            for (Iterator<Map.Entry<UUID, Presence>> iterator = subject.presences.entrySet().iterator();
                 iterator.hasNext(); ) {
                Map.Entry<UUID, Presence> watched = iterator.next();
                UUID uuid = watched.getKey();
                Presence presence = watched.getValue();
                Viewer viewer = online.get(uuid);
                Object handle = viewer == null || subject.target == null ? null : stage.handle(name, uuid);
                if (handle == null) {
                    iterator.remove();
                    prune(subject, uuid, now);
                    continue;
                }
                if (handle != presence.handle) {
                    presence.handle = handle;
                    presence.applied = Overlay.NONE;
                }
                sense(subject, presence, viewer, now, lookTick && subject.looks, nearTick && subject.nears);
            }
            if (subject.idles && subject.target != null) {
                if (nearTick) occupancy(subject, online);
                idle(subject, now, nearTick);
            }
            for (Map.Entry<UUID, Presence> watched : subject.presences.entrySet()) {
                Presence presence = watched.getValue();
                play(name, subject, watched.getKey(), presence, now);
                watching++;
                running += presence.timeline.active();
            }
        }
        stage.flush();
        stats = new Stats(subjects.size(), watching, running, checks, changes, (System.nanoTime() - started) / 1000L);
    }

    private void sync(Collection<DisplayObject> objects, long now) {
        int found = 0;
        for (DisplayObject object : objects) {
            Subject subject = subjects.get(object.name());
            if (subject != null && subject.source == object) {
                found++;
                continue;
            }
            if (subject == null && plain.get(object.name()) == object) continue;
            if (subject != null) drop(object.name(), subject);
            List<Reaction> reactions = object.yaml().contains(Reaction.KEY)
                    ? Reaction.readAll(object.config(), settings) : List.of();
            if (reactions.isEmpty()) {
                plain.put(object.name(), object);
                continue;
            }
            plain.remove(object.name());
            subjects.put(object.name(), new Subject(object, reactions, now));
            dirty = true;
            found++;
        }
        if (found == subjects.size()) return;
        for (Map.Entry<String, Subject> entry : subjects.entrySet()) {
            if (!contains(objects, entry.getValue().source)) drop(entry.getKey(), entry.getValue());
        }
    }

    private static boolean contains(Collection<DisplayObject> objects, DisplayObject wanted) {
        for (DisplayObject object : objects) {
            if (object == wanted) return true;
        }
        return false;
    }

    private void drop(String name, Subject subject) {
        for (Map.Entry<UUID, Presence> watched : subject.presences.entrySet()) {
            if (!watched.getValue().applied.plain()) stage.show(name, watched.getKey(), Overlay.NONE);
        }
        subject.presences.clear();
        subjects.remove(name);
        dirty = true;
    }

    private void prune(Subject subject, UUID viewer, long now) {
        long[] ready = subject.cooldowns.get(viewer);
        if (ready == null) return;
        for (long at : ready) {
            if (at > now) return;
        }
        subject.cooldowns.remove(viewer);
    }

    private void locate(String name, Subject subject) {
        Target target = stage.target(name);
        if (target == subject.target) return;
        subject.target = target;
        SpatialIndex.Cells cells = null;
        if (target != null) {
            double reach = subject.idles ? Math.max(subject.reach, target.viewDistance())
                    : subject.reach + settings.hysteresis();
            BoundingBox box = target.box();
            cells = index.cells(target.world(), box.getMinX() - reach, box.getMinZ() - reach,
                    box.getMaxX() + reach, box.getMaxZ() + reach);
        }
        if (cells == null ? subject.cells == null : cells.equals(subject.cells)) return;
        subject.cells = cells;
        dirty = true;
    }

    private void rebuild() {
        index.clear();
        for (Subject subject : subjects.values()) {
            if (subject.cells != null) index.add(subject, subject.cells);
        }
        dirty = false;
    }

    private void enroll(Map<UUID, Viewer> online) {
        sessions.keySet().retainAll(online.keySet());
        for (Map.Entry<UUID, Viewer> viewing : online.entrySet()) {
            Location eye = viewing.getValue().eye();
            Session session = sessions.get(viewing.getKey());
            if (session == null) {
                session = new Session();
                sessions.put(viewing.getKey(), session);
            }
            World world = eye.getWorld();
            int x = index.cell(eye.getX());
            int z = index.cell(eye.getZ());
            if (session.version != index.version() || session.world != world || session.x != x || session.z != z) {
                session.world = world;
                session.x = x;
                session.z = z;
                session.version = index.version();
                session.nearby = index.at(world, x, z);
            }
            for (int i = 0; i < session.nearby.size(); i++) {
                Subject subject = session.nearby.get(i);
                if (!subject.presences.containsKey(viewing.getKey())) {
                    present(subject, viewing.getKey(), viewing.getValue().player());
                }
            }
        }
    }

    private Presence present(Subject subject, UUID viewer, Player player) {
        Object handle = stage.handle(subject.source.name(), viewer);
        if (handle == null) return null;
        long[] ready = subject.cooldowns.get(viewer);
        if (ready == null) {
            ready = new long[subject.reactions.size()];
            subject.cooldowns.put(viewer, ready);
        }
        Presence presence = new Presence(player, new Timeline(ready), handle);
        subject.presences.put(viewer, presence);
        return presence;
    }

    private void clicked(Map<UUID, Viewer> online, long now) {
        Click click;
        while ((click = clicks.poll()) != null) {
            Subject subject = subjects.get(click.name());
            Viewer viewer = online.get(click.viewer());
            if (subject == null || viewer == null) continue;
            Presence presence = subject.presences.get(click.viewer());
            if (presence == null) presence = present(subject, click.viewer(), viewer.player());
            if (presence == null) continue;
            for (int slot = 0; slot < subject.reactions.size(); slot++) {
                if (subject.reactions.get(slot).trigger() == click.trigger()) start(subject, presence, slot, now);
            }
        }
    }

    private void sense(Subject subject, Presence presence, Viewer viewer, long now, boolean look, boolean near) {
        if (!look && !near) return;
        Location eye = viewer.eye();
        boolean sameWorld = eye.getWorld() == subject.target.world();
        for (int slot = 0; slot < subject.reactions.size(); slot++) {
            Reaction reaction = subject.reactions.get(slot);
            long bit = 1L << slot;
            Trigger trigger = reaction.trigger();
            if (look && (trigger == Trigger.LOOK || trigger == Trigger.LOOK_AWAY)) {
                checks++;
                boolean was = (presence.looking & bit) != 0L;
                boolean is = sameWorld && looks(eye, subject.target, was ? settings.holdPadding() : 0.0D,
                        reaction.range());
                if (is == was) continue;
                presence.looking ^= bit;
                edge(subject, presence, slot, now, is, trigger == Trigger.LOOK);
            } else if (near && (trigger == Trigger.NEAR || trigger == Trigger.LEAVE)) {
                checks++;
                boolean was = (presence.inside & bit) != 0L;
                boolean is = sameWorld && Sight.near(was,
                        Sight.distanceSquared(eye.getX(), eye.getY(), eye.getZ(), subject.target.box()),
                        reaction.range(), settings.hysteresis());
                if (is == was) continue;
                presence.inside ^= bit;
                edge(subject, presence, slot, now, is, trigger == Trigger.NEAR);
            }
        }
    }

    private static boolean looks(Location eye, Target target, double padding, double reach) {
        return target.panel() == null
                ? Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.box(),
                padding, reach)
                : Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.panel(),
                padding, reach);
    }

    private void edge(Subject subject, Presence presence, int slot, long now, boolean entered, boolean onEnter) {
        if (entered == onEnter) {
            start(subject, presence, slot, now);
            return;
        }
        presence.timeline.end(slot, now, subject.reactions.get(slot).cancelOnEnd(), settings.durationMillis(),
                onEnter);
    }

    private void start(Subject subject, Presence presence, int slot, long now) {
        Reaction reaction = subject.reactions.get(slot);
        long length;
        if (reaction.effect().channel() == Effect.Channel.ONCE) {
            length = 0L;
        } else if (reaction.durationMillis() > 0L) {
            length = reaction.durationMillis();
        } else if (reaction.trigger() == Trigger.IDLE && reaction.everyMillis() > 0L) {
            length = reaction.everyMillis();
        } else if (reaction.trigger().holds()) {
            length = Timeline.HELD;
        } else {
            length = settings.durationMillis();
        }
        presence.timeline.start(slot, now, reaction.delayMillis(), length, reaction.cooldownMillis());
    }

    private void occupancy(Subject subject, Map<UUID, Viewer> online) {
        subject.occupied = 0L;
        for (int slot = 0; slot < subject.reactions.size(); slot++) {
            Reaction reaction = subject.reactions.get(slot);
            if (reaction.trigger() != Trigger.IDLE || !reaction.alone()) continue;
            double limit = reaction.range() * reaction.range();
            for (UUID uuid : subject.presences.keySet()) {
                Viewer viewer = online.get(uuid);
                if (viewer == null || viewer.eye().getWorld() != subject.target.world()) continue;
                Location eye = viewer.eye();
                if (Sight.distanceSquared(eye.getX(), eye.getY(), eye.getZ(), subject.target.box()) > limit) continue;
                subject.occupied |= 1L << slot;
                break;
            }
        }
    }

    private void idle(Subject subject, long now, boolean nearTick) {
        for (int slot = 0; slot < subject.reactions.size(); slot++) {
            if (subject.reactions.get(slot).trigger() != Trigger.IDLE) continue;
            IdleClock clock = subject.clocks[slot];
            boolean busy = (subject.occupied & 1L << slot) != 0L;
            if (clock != null) {
                if (busy) {
                    clock.hold(now);
                    continue;
                }
                if (!clock.due(now)) continue;
            } else if (!nearTick) {
                continue;
            }
            for (Presence presence : subject.presences.values()) {
                if (busy) presence.timeline.release(slot, now);
                else start(subject, presence, slot, now);
            }
        }
    }

    private void play(String name, Subject subject, UUID viewer, Presence presence, long now) {
        if (presence.timeline.idle() && presence.applied.plain()) return;
        long begun = presence.timeline.advance(now);
        while (begun != 0L) {
            int slot = Long.numberOfTrailingZeros(begun);
            begun &= begun - 1L;
            once(name, subject, viewer, presence, subject.reactions.get(slot));
        }

        List<Reaction> reactions = subject.reactions;
        int pop = presence.timeline.top(Effect.Channel.SCALE, reactions);
        int glow = presence.timeline.top(Effect.Channel.GLOW, reactions);
        int text = presence.timeline.top(Effect.Channel.TEXT, reactions);
        int bob = presence.timeline.top(Effect.Channel.LIFT, reactions);
        int spin = presence.timeline.top(Effect.Channel.SPIN, reactions);

        long step = settings.motionTicks() * MILLIS_PER_TICK;
        long ahead = (now / step + 1L) * step;
        float scale = pop < 0 ? 1.0F : (float) reactions.get(pop).scale();
        float lift = 0.0F;
        if (bob >= 0) {
            Reaction reaction = reactions.get(bob);
            double phase = phase(ahead, reaction.periodMillis());
            lift = (float) (reaction.height() * (1.0D - Math.cos(2.0D * Math.PI * phase)) / 2.0D);
        }
        float turn = spin < 0 ? 0.0F : (float) (360.0D * phase(ahead, reactions.get(spin).periodMillis()));
        String color = glow < 0 ? null : reactions.get(glow).color();
        List<String> lines = text < 0 ? null : reactions.get(text).text();

        Overlay old = presence.applied;
        if (old.scale() == scale && old.lift() == lift && old.spin() == turn
                && (color == null ? old.glow() == null : color.equals(old.glow()))
                && (lines == null ? old.text() == null : lines.equals(old.text()))) return;
        int ticks = bob >= 0 || spin >= 0 ? settings.motionTicks() + 1 : settings.transitionTicks();
        Overlay next = new Overlay(scale, lift, turn, color, lines, ticks);
        presence.applied = next;
        changes++;
        stage.show(name, viewer, next);
    }

    private static double phase(long at, long period) {
        return (double) (at % period) / period;
    }

    private void once(String name, Subject subject, UUID viewer, Presence presence, Reaction reaction) {
        switch (reaction.effect()) {
            case EMOTE -> stage.gesture(name, viewer, reaction.value());
            case ANIMATION -> stage.animate(name, viewer, reaction.value());
            case SOUND, PARTICLE, COMMAND, CONSOLE, MESSAGE, DIALOG ->
                    effects.play(presence.player, reaction, subject.target);
            case POP, GLOW, TEXT, BOB, SPIN -> {
            }
        }
    }
}
