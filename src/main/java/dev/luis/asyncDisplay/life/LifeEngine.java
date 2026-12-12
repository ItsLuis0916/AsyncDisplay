package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.hologram.AnimationReader;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.profile.RowTargets;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.render.ClientCost;
import dev.luis.asyncDisplay.render.ViewCone;
import dev.luis.asyncDisplay.util.Conditions;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class LifeEngine {

    public record Stats(int objects, int watching, int running, int checks, int changes, long micros) {
    }

    private record Click(String name, UUID viewer, boolean left, double distance, int sign) {
    }

    private record Hide(String name, UUID viewer, boolean on, Swap swap) {
    }

    public record Aim(String name, double distance) {
    }

    private record Aimable(String name, Target[] parts, double left, double right) {
    }

    private static final long MILLIS_PER_TICK = 50L;
    private static final String ATTACH_KEY = Attach.KEY;
    private static final String TEXT_EFFECT = "animation.text-effect";

    private static final class Presence {
        private final Player player;
        private final Timeline timeline;
        private Object handle;
        private long looking;
        private long inside;
        private Overlay applied = Overlay.NONE;
        private String owner;
        private boolean away;
        private boolean hidden;
        private Swap swap;
        private long swapAt;
        private int page;
        private long pageAt;
        private int bar = -1;
        private int boss = -1;
        private long barAt;
        private long bossAt;
        private int turnFrom;
        private int turnTo = -1;
        private int turnSign;
        private long turnAt;

        private Presence(Player player, Timeline timeline, Object handle) {
            this.player = player;
            this.timeline = timeline;
            this.handle = handle;
        }
    }

    private static final class Subject {
        private final DisplayObject[] sources;
        private final String[] names;
        private final List<Reaction> reactions;
        private final String[] owners;
        private final IdleClock[] clocks;
        private final Target[] parts;
        private final Map<UUID, Presence> presences = new HashMap<>();
        private final Map<UUID, long[]> cooldowns = new HashMap<>();
        private double reach;
        private boolean looks;
        private boolean nears;
        private boolean idles;
        private boolean clicks;
        private long occupied;
        private Target main;
        private Target target;
        private SpatialIndex.Cells cells;

        private Pages pages;
        private String pagesOwner;
        private TextEffect pageEffect;
        private boolean typedPages;
        private long turnMillis;
        private TransitionType turnType = TransitionType.NONE;
        private Easing turnEasing = Easing.LINEAR;
        private double turnDistance;

        private Subject(DisplayObject[] sources, List<Reaction> reactions, String[] owners, long now) {
            this.sources = sources;
            boolean turned = reactions.stream().anyMatch(reaction -> reaction.effect() == Effect.PAGE);
            for (DisplayObject source : sources) {
                if (pages != null) continue;
                if (source.yaml().contains(Pages.KEY)) pages = Pages.read(source.config());
                else if (source.yaml().contains(RowTargets.KEY)) pages = Pages.single(source.config());
                if (pages != null && !pages.click() && !turned) pages = null;
                if (pages == null) continue;
                pagesOwner = source.name();
                pageEffect = TextEffect.read(source.config().getConfigurationSection(TEXT_EFFECT));
                typedPages = !pages.plain() && pages.moves(pageEffect);
                ConfigurationSection animation = source.config().getConfigurationSection("animation");
                AnimationSettings settings = animation == null ? null : AnimationReader.read(pagesOwner, animation);
                if (settings == null || !settings.isEnabled() || settings.transition() == TransitionType.NONE) continue;
                turnMillis = Math.max(PageBar.MIN_FLIP_MILLIS, settings.transitionMillis());
                turnType = Turn.played(settings.transition());
                turnEasing = settings.transitionEasing();
                turnDistance = settings.transitionDistance();
            }
            this.names = new String[sources.length];
            for (int i = 0; i < sources.length; i++) names[i] = sources[i].name();
            this.reactions = reactions;
            this.owners = owners;
            this.parts = new Target[sources.length];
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
                    case LEFT_CLICK, RIGHT_CLICK, CLICK -> clicks = true;
                }
                reach = Math.max(reach, reaction.range());
            }
            if (pages != null && pages.click()) {
                clicks = true;
            }
        }

        private boolean same(List<DisplayObject> group) {
            if (group.size() != sources.length) return false;
            for (int i = 0; i < sources.length; i++) {
                if (group.get(i) != sources[i]) return false;
            }
            return true;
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
    private final Map<String, String> roots = new ConcurrentHashMap<>();
    private final Map<String, DisplayObject> known = new HashMap<>();
    private final Map<DisplayObject, List<Reaction>> parsed = new IdentityHashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final ConcurrentLinkedQueue<Click> clicks = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Hide> hides = new ConcurrentLinkedQueue<>();
    private volatile List<Aimable> aims = List.of();
    private volatile double leftReach;
    private volatile double rightReach;
    private volatile double lookReach;
    private boolean aimsDirty;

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
        return click(name, viewer, left, 0.0D);
    }

    public boolean click(String name, UUID viewer, boolean left, double distance) {
        String root = roots.getOrDefault(name, name);
        Subject subject = subjects.get(root);
        if (subject == null) return false;
        if (subject.pages != null && subject.pages.click() && distance <= settings.clickRange()) {
            clicks.add(new Click(root, viewer, left, distance, 0));
            return true;
        }
        for (Reaction reaction : subject.reactions) {
            if (!reaction.trigger().clicks(left) || distance > reaction.range()) continue;
            clicks.add(new Click(root, viewer, left, distance, 0));
            return true;
        }
        return false;
    }

    public boolean turn(String name, UUID viewer, int sign) {
        String root = roots.getOrDefault(name, name);
        Subject subject = subjects.get(root);
        if (subject == null || subject.pages == null || sign == 0) return false;
        clicks.add(new Click(root, viewer, true, 0.0D, sign));
        return true;
    }

    public void hide(String name, UUID viewer, boolean on, Swap swap) {
        hides.add(new Hide(roots.getOrDefault(name, name), viewer, on, swap));
    }

    public int page(String name, UUID viewer) {
        Subject subject = subjects.get(roots.getOrDefault(name, name));
        Presence presence = subject == null ? null : subject.presences.get(viewer);
        return presence == null ? 0 : presence.page;
    }

    public double reach(boolean left) {
        return left ? leftReach : rightReach;
    }

    public double lookReach() {
        return lookReach;
    }

    public double distance(String name, World world, double x, double y, double z) {
        String root = roots.getOrDefault(name, name);
        double best = Double.MAX_VALUE;
        List<Aimable> current = aims;
        for (int i = 0; i < current.size(); i++) {
            Aimable aimable = current.get(i);
            if (!aimable.name().equals(root)) continue;
            for (Target part : aimable.parts()) {
                if (part == null || part.world() != world) continue;
                best = Math.min(best, Sight.distanceSquared(x, y, z, part.box()));
            }
        }
        return best == Double.MAX_VALUE ? 0.0D : Math.sqrt(best);
    }

    public Aim aim(World world, double x, double y, double z, float yaw, float pitch, boolean left, double limit) {
        List<Aimable> current = aims;
        String best = null;
        double nearest = limit;
        for (int i = 0; i < current.size(); i++) {
            Aimable aimable = current.get(i);
            double reach = Math.min(nearest, left ? aimable.left() : aimable.right());
            if (reach <= 0.0D) continue;
            for (Target part : aimable.parts()) {
                if (part == null || part.world() != world) continue;
                double distance = part.panel() == null
                        ? Sight.hit(x, y, z, yaw, pitch, part.box(), 0.0D, reach)
                        : Sight.hit(x, y, z, yaw, pitch, part.panel(), 0.0D, reach);
                if (Double.isNaN(distance) || distance > reach) continue;
                reach = distance;
                nearest = distance;
                best = aimable.name();
            }
        }
        return best == null ? null : new Aim(best, nearest);
    }

    public boolean aimsAny(World world, double x, double y, double z, float yaw, float pitch, double limit) {
        List<Aimable> current = aims;
        for (int i = 0; i < current.size(); i++) {
            Aimable aimable = current.get(i);
            double reach = Math.min(limit, Math.max(aimable.left(), aimable.right()));
            if (reach <= 0.0D) continue;
            for (Target part : aimable.parts()) {
                if (part == null || part.world() != world) continue;
                double distance = part.panel() == null
                        ? Sight.hit(x, y, z, yaw, pitch, part.box(), 0.0D, reach)
                        : Sight.hit(x, y, z, yaw, pitch, part.panel(), 0.0D, reach);
                if (!Double.isNaN(distance) && distance <= reach) return true;
            }
        }
        return false;
    }

    public boolean facing(World world, double x, double y, double z, float yaw, float pitch, double cos,
                          double limit) {
        if (cos > 1.0D) return false;
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double flat = Math.cos(pitchRad);
        double dx = -Math.sin(yawRad) * flat;
        double dy = -Math.sin(pitchRad);
        double dz = Math.cos(yawRad) * flat;
        List<Aimable> current = aims;
        for (int i = 0; i < current.size(); i++) {
            Aimable aimable = current.get(i);
            double reach = Math.min(limit, Math.max(aimable.left(), aimable.right()));
            if (reach <= 0.0D) continue;
            for (Target part : aimable.parts()) {
                if (part == null || part.world() != world) continue;
                BoundingBox box = part.box();
                if (Sight.distanceSquared(x, y, z, box) > reach * reach) continue;
                double tx = box.getCenterX() - x;
                double ty = box.getCenterY() - y;
                double tz = box.getCenterZ() - z;
                double length = Math.sqrt(tx * tx + ty * ty + tz * tz);
                if (length < 1.0E-6D || tx * dx + ty * dy + tz * dz >= cos * length) return true;
            }
        }
        return false;
    }

    public boolean clicks(String name) {
        Subject subject = subjects.get(roots.getOrDefault(name, name));
        return subject != null && subject.clicks;
    }

    public String root(String name) {
        return roots.getOrDefault(name, name);
    }

    public double swingReach(String name) {
        Subject subject = subjects.get(roots.getOrDefault(name, name));
        if (subject == null) return 0.0D;
        double reach = subject.pages != null && subject.pages.click() ? settings.clickRange() : 0.0D;
        for (Reaction reaction : subject.reactions) {
            if (reaction.trigger().clicks(true)) reach = Math.max(reach, reaction.range());
        }
        return reach;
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
            for (Subject subject : subjects.values()) clear(subject, subject.presences.remove(reborn.get(i)));
            sessions.remove(reborn.get(i));
        }
        sync(objects, now);
        if (subjects.isEmpty()) {
            sessions.clear();
            clicks.clear();
            if (aimsDirty) publish();
            stage.flush();
            stats = new Stats(0, 0, 0, 0, 0, (System.nanoTime() - started) / 1000L);
            return;
        }

        boolean lookTick = ticks % settings.lookTicks() < period;
        boolean nearTick = ticks % settings.nearTicks() < period;
        for (Subject subject : subjects.values()) locate(subject);
        if (dirty) rebuild();
        if (aimsDirty) publish();
        if (nearTick || lookTick) enroll(online);
        clicked(online, now);

        int watching = 0;
        int running = 0;
        for (Subject subject : subjects.values()) {
            for (Iterator<Map.Entry<UUID, Presence>> iterator = subject.presences.entrySet().iterator();
                 iterator.hasNext(); ) {
                Map.Entry<UUID, Presence> watched = iterator.next();
                UUID uuid = watched.getKey();
                Presence presence = watched.getValue();
                Viewer viewer = online.get(uuid);
                Object handle = viewer == null || subject.target == null ? null : handle(subject, uuid);
                if (handle == null) {
                    iterator.remove();
                    clear(subject, presence);
                    prune(subject, uuid, now);
                    continue;
                }
                if (handle != presence.handle) {
                    presence.handle = handle;
                    presence.applied = Overlay.NONE;
                    presence.owner = null;
                }
                sense(subject, presence, viewer, now, lookTick && subject.looks, nearTick && subject.nears);
            }
            if (subject.idles && subject.target != null) {
                if (nearTick) occupancy(subject, online);
                idle(subject, now, nearTick);
            }
            for (Map.Entry<UUID, Presence> watched : subject.presences.entrySet()) {
                Presence presence = watched.getValue();
                play(subject, watched.getKey(), online.get(watched.getKey()), presence, now);
                watching++;
                running += presence.timeline.active();
            }
        }
        stage.flush();
        stats = new Stats(subjects.size(), watching, running, checks, changes, (System.nanoTime() - started) / 1000L);
    }

    private void sync(Collection<DisplayObject> objects, long now) {
        if (unchanged(objects)) return;
        known.clear();
        for (DisplayObject object : objects) known.put(object.name(), object);
        parsed.keySet().removeIf(object -> known.get(object.name()) != object);

        Map<String, List<DisplayObject>> groups = new LinkedHashMap<>();
        for (DisplayObject object : objects) {
            String root = root(object);
            List<DisplayObject> group = groups.computeIfAbsent(root, ignored -> new ArrayList<>());
            if (object.name().equals(root)) group.add(0, object);
            else group.add(object);
        }

        roots.clear();
        Set<String> wanted = new HashSet<>();
        for (Map.Entry<String, List<DisplayObject>> entry : groups.entrySet()) {
            String root = entry.getKey();
            List<DisplayObject> group = entry.getValue();
            List<Reaction> reactions = new ArrayList<>();
            List<String> owners = new ArrayList<>();
            for (DisplayObject member : group) {
                for (Reaction reaction : reactions(member)) {
                    if (reactions.size() >= settings.maxReactions()) break;
                    reactions.add(reaction);
                    owners.add(member.name());
                }
            }
            if (reactions.isEmpty() && group.stream().noneMatch(member -> member.yaml().contains(Pages.KEY))) continue;
            for (DisplayObject member : group) roots.put(member.name(), root);
            wanted.add(root);
            Subject old = subjects.get(root);
            if (old != null && old.same(group)) continue;
            if (old != null) drop(root, old);
            Subject made = new Subject(group.toArray(new DisplayObject[0]), List.copyOf(reactions),
                    owners.toArray(new String[0]), now);
            if (made.pages != null && made.pages.click()) made.reach = Math.max(made.reach, settings.clickRange());
            subjects.put(root, made);
            dirty = true;
            aimsDirty = true;
        }
        for (Iterator<Map.Entry<String, Subject>> iterator = subjects.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Subject> entry = iterator.next();
            if (wanted.contains(entry.getKey())) continue;
            hide(entry.getValue());
            iterator.remove();
            dirty = true;
            aimsDirty = true;
        }
    }

    private boolean unchanged(Collection<DisplayObject> objects) {
        if (objects.size() != known.size()) return false;
        for (DisplayObject object : objects) {
            if (known.get(object.name()) != object) return false;
        }
        return true;
    }

    private List<Reaction> reactions(DisplayObject object) {
        List<Reaction> reactions = parsed.get(object);
        if (reactions != null) return reactions;
        reactions = object.yaml().contains(Reaction.KEY) ? Reaction.readAll(object.config(), settings) : List.of();
        parsed.put(object, reactions);
        return reactions;
    }

    private String root(DisplayObject object) {
        Set<String> seen = new HashSet<>();
        DisplayObject current = object;
        for (int depth = 0; depth < Attach.DEPTH; depth++) {
            seen.add(current.name());
            DisplayObject next = linkTarget(current);
            if (next == null) return current.name();
            if (seen.contains(next.name())) return object.name();
            current = next;
        }
        return object.name();
    }

    private DisplayObject linkTarget(DisplayObject object) {
        if (object.type() != ObjectType.HOLOGRAM || !object.yaml().contains(ATTACH_KEY)) return null;
        Attach attach = Attach.read(object.config());
        if (attach == null || !Attach.linked(object.config())) return null;
        return known.get(attach.to());
    }

    private void drop(String name, Subject subject) {
        hide(subject);
        subjects.remove(name);
        dirty = true;
        aimsDirty = true;
    }

    private void hide(Subject subject) {
        for (Map.Entry<UUID, Presence> watched : subject.presences.entrySet()) {
            if (!watched.getValue().applied.plain()) send(subject, watched.getKey(), Overlay.NONE, null);
            clear(subject, watched.getValue());
        }
        subject.presences.clear();
    }

    private void clear(Subject subject, Presence presence) {
        if (presence == null) return;
        if (presence.bar >= 0) effects.actionbar(presence.player, null);
        if (presence.boss >= 0) effects.bossbar(presence.player, subject.names[0], null);
        presence.bar = -1;
        presence.boss = -1;
    }

    private void hud(Subject subject, Presence presence, long now) {
        int bar = presence.timeline.top(Effect.Channel.ACTIONBAR, subject.reactions);
        int boss = presence.timeline.top(Effect.Channel.BOSSBAR, subject.reactions);
        if (bar != presence.bar || bar >= 0 && now - presence.barAt >= settings.hudRefreshMillis()) {
            if (bar >= 0 || presence.bar >= 0) effects.actionbar(presence.player, bar < 0 ? null : subject.reactions.get(bar));
            presence.bar = bar;
            presence.barAt = now;
        }
        if (boss != presence.boss || boss >= 0 && now - presence.bossAt >= settings.hudRefreshMillis()) {
            effects.bossbar(presence.player, subject.names[0], boss < 0 ? null : subject.reactions.get(boss));
            presence.boss = boss;
            presence.bossAt = now;
        }
    }

    private void prune(Subject subject, UUID viewer, long now) {
        long[] ready = subject.cooldowns.get(viewer);
        if (ready == null) return;
        for (long at : ready) {
            if (at > now) return;
        }
        subject.cooldowns.remove(viewer);
    }

    private Object handle(Subject subject, UUID viewer) {
        for (String name : subject.names) {
            Object handle = stage.handle(name, viewer);
            if (handle != null) return handle;
        }
        return null;
    }

    private void locate(Subject subject) {
        boolean changed = false;
        for (int i = 0; i < subject.names.length; i++) {
            Target part = stage.target(subject.names[i]);
            if (part == subject.parts[i]) continue;
            subject.parts[i] = part;
            changed = true;
        }
        if (!changed) return;
        if (subject.clicks) aimsDirty = true;
        subject.main = null;
        for (Target part : subject.parts) {
            if (part == null) continue;
            subject.main = part;
            break;
        }
        subject.target = union(subject.parts, subject.main);
        SpatialIndex.Cells cells = null;
        Target target = subject.target;
        if (target != null) {
            double reach = subject.idles ? Math.max(subject.reach, idleReach(target.viewDistance(), settings.idleDistance()))
                    : subject.reach + settings.hysteresis();
            if (subject.pages != null && subject.pages.barRow() >= 0) reach = Math.max(reach, settings.clickRange());
            BoundingBox box = target.box();
            cells = index.cells(target.world(), box.getMinX() - reach, box.getMinZ() - reach,
                    box.getMaxX() + reach, box.getMaxZ() + reach);
        }
        if (cells == null ? subject.cells == null : cells.equals(subject.cells)) return;
        subject.cells = cells;
        dirty = true;
    }

    private void publish() {
        List<Aimable> next = new ArrayList<>();
        double left = 0.0D;
        double right = 0.0D;
        double look = 0.0D;
        for (Map.Entry<String, Subject> entry : subjects.entrySet()) {
            Subject subject = entry.getValue();
            for (Reaction reaction : subject.reactions) {
                if (reaction.trigger() == Trigger.LOOK || reaction.trigger() == Trigger.LOOK_AWAY) {
                    look = Math.max(look, reaction.range());
                }
            }
            if (!subject.clicks) continue;
            double leftRange = 0.0D;
            double rightRange = 0.0D;
            for (Reaction reaction : subject.reactions) {
                if (reaction.trigger().clicks(true)) leftRange = Math.max(leftRange, reaction.range());
                if (reaction.trigger().clicks(false)) rightRange = Math.max(rightRange, reaction.range());
            }
            if (subject.pages != null && subject.pages.click()) {
                leftRange = Math.max(leftRange, settings.clickRange());
                rightRange = Math.max(rightRange, settings.clickRange());
            }
            next.add(new Aimable(entry.getKey(), subject.parts.clone(), leftRange, rightRange));
            left = Math.max(left, leftRange);
            right = Math.max(right, rightRange);
        }
        aims = List.copyOf(next);
        leftReach = left;
        rightReach = right;
        lookReach = look;
        aimsDirty = false;
    }

    static double idleReach(double view, double animate) {
        return animate <= 0.0D ? view : Math.min(view, animate);
    }

    static Target union(Target[] parts, Target main) {
        if (main == null) return null;
        BoundingBox box = null;
        float view = 0.0F;
        int count = 0;
        for (Target part : parts) {
            if (part == null || part.world() != main.world()) continue;
            box = box == null ? part.box().clone() : box.union(part.box());
            view = Math.max(view, part.viewDistance());
            count++;
        }
        return count == 1 ? main : new Target(main.world(), box, view);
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
        Object handle = handle(subject, viewer);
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

    private void hidden(Map<UUID, Viewer> online) {
        Hide hide;
        while ((hide = hides.poll()) != null) {
            long since = System.currentTimeMillis();
            Subject subject = subjects.get(hide.name());
            Viewer viewer = online.get(hide.viewer());
            if (subject == null || viewer == null) continue;
            Presence presence = subject.presences.get(hide.viewer());
            if (presence == null) presence = present(subject, hide.viewer(), viewer.player());
            if (presence == null) continue;
            if (presence.hidden && !hide.on()) presence.pageAt = since;
            presence.hidden = hide.on();
            presence.swap = hide.swap();
            presence.swapAt = since;
        }
    }

    private void clicked(Map<UUID, Viewer> online, long now) {
        hidden(online);
        Click click;
        while ((click = clicks.poll()) != null) {
            Subject subject = subjects.get(click.name());
            Viewer viewer = online.get(click.viewer());
            if (subject == null || viewer == null) continue;
            Presence presence = subject.presences.get(click.viewer());
            if (presence == null) presence = present(subject, click.viewer(), viewer.player());
            if (presence == null) continue;
            if (click.sign() != 0) {
                if (subject.pages != null) turn(subject, presence, click.sign(), now);
                continue;
            }
            for (int slot = 0; slot < subject.reactions.size(); slot++) {
                Reaction reaction = subject.reactions.get(slot);
                if (reaction.trigger().clicks(click.left()) && click.distance() <= reaction.range()) {
                    start(subject, presence, slot, now);
                }
            }
            if (subject.pages != null && subject.pages.click() && subject.pages.barRow() < 0
                    && click.distance() <= settings.clickRange()) {
                turn(subject, presence, 1, now);
            }
        }
    }

    private void turn(Subject subject, Presence presence, int sign, long now) {
        go(subject, presence, sign > 0 ? subject.pages.next(presence.page) : subject.pages.previous(presence.page),
                sign, now);
    }

    private void go(Subject subject, Presence presence, int to, int sign, long now) {
        if (to == presence.page) return;
        if (presence.turnAt == 0L && subject.turnMillis > 0L && stage.turns(paper(subject, presence))) {
            presence.turnFrom = presence.page;
            presence.turnTo = -1;
            presence.turnSign = sign;
            presence.turnAt = now;
        }
        presence.page = to;
        presence.pageAt = now;
    }

    private Object paper(Subject subject, Presence presence) {
        if (subject.pagesOwner == null || subject.pagesOwner.equals(subject.names[0])) return presence.handle;
        Object own = stage.handle(subject.pagesOwner, presence.player.getUniqueId());
        return own == null ? presence.handle : own;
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
                boolean is = sameWorld && looks(eye, subject, was ? settings.holdPadding() : 0.0D,
                        Math.min(reaction.range(), viewer.sight()));
                if (is == was) continue;
                presence.looking ^= bit;
                edge(subject, presence, slot, now, is, trigger == Trigger.LOOK);
            } else if (near && (trigger == Trigger.NEAR || trigger == Trigger.LEAVE)) {
                checks++;
                boolean was = (presence.inside & bit) != 0L;
                boolean is = sameWorld && Sight.near(was, distanceSquared(eye, subject), reaction.range(),
                        settings.hysteresis());
                if (is == was) continue;
                presence.inside ^= bit;
                edge(subject, presence, slot, now, is, trigger == Trigger.NEAR);
            }
        }
    }

    private static boolean looks(Location eye, Subject subject, double padding, double reach) {
        for (Target part : subject.parts) {
            if (part == null || part.world() != eye.getWorld()) continue;
            boolean hit = part.panel() == null
                    ? Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), part.box(),
                    padding, reach)
                    : Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), part.panel(),
                    padding, reach);
            if (hit) return true;
        }
        return false;
    }

    private static double distanceSquared(Location eye, Subject subject) {
        double best = Double.MAX_VALUE;
        for (Target part : subject.parts) {
            if (part == null || part.world() != eye.getWorld()) continue;
            best = Math.min(best, Sight.distanceSquared(eye.getX(), eye.getY(), eye.getZ(), part.box()));
        }
        return best;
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
        if (!reaction.condition().isEmpty() && !Conditions.cached(presence.player, reaction.condition())) return;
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
            length = reaction.effect().hud() ? settings.hudMillis() : settings.durationMillis();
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
                if (distanceSquared(viewer.eye(), subject) > limit) continue;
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

    private void play(Subject subject, UUID viewer, Viewer seen, Presence presence, long now) {
        if (!presence.hidden && subject.pages != null && subject.pages.click() && subject.pages.everyMillis() > 0L) {
            if (presence.pageAt == 0L) presence.pageAt = now;
            if (now - presence.pageAt >= subject.pages.everyMillis()) {
                presence.page = subject.pages.next(presence.page);
                presence.pageAt = now;
            }
        }
        if (presence.timeline.idle() && presence.applied.plain() && presence.page == 0 && presence.bar < 0
                && presence.boss < 0 && presence.turnAt == 0L && !presence.hidden && presence.swap == null
                && !(subject.pages != null && subject.pages.barRow() >= 0 && stage.flat(paper(subject, presence)))) return;
        long begun = presence.timeline.advance(now);
        while (begun != 0L) {
            int slot = Long.numberOfTrailingZeros(begun);
            begun &= begun - 1L;
            once(subject, viewer, presence, slot, now);
        }
        hud(subject, presence, now);

        List<Reaction> reactions = subject.reactions;
        int pop = presence.timeline.top(Effect.Channel.SCALE, reactions);
        int glow = presence.timeline.top(Effect.Channel.GLOW, reactions);
        int text = presence.timeline.top(Effect.Channel.TEXT, reactions);
        int bob = presence.timeline.top(Effect.Channel.LIFT, reactions);
        int spin = presence.timeline.top(Effect.Channel.SPIN, reactions);

        int pulse = presence.timeline.top(Effect.Channel.PULSE, reactions);
        int sway = presence.timeline.top(Effect.Channel.SWAY, reactions);
        int floating = presence.timeline.top(Effect.Channel.FLOAT, reactions);
        int shake = presence.timeline.top(Effect.Channel.SHAKE, reactions);
        int bounce = presence.timeline.top(Effect.Channel.BOUNCE, reactions);
        boolean quick = shake >= 0 || bounce >= 0;
        long wave = Long.MAX_VALUE;
        for (int slot : new int[]{pulse, sway, floating}) {
            if (slot >= 0) wave = Math.min(wave, reactions.get(slot).periodMillis());
        }

        int stepTicks = motionStep(settings, bob < 0 ? 0L : reactions.get(bob).periodMillis(),
                spin < 0 ? 0L : reactions.get(spin).periodMillis(), wave == Long.MAX_VALUE ? 0L : wave, quick);
        long step = stepTicks * MILLIS_PER_TICK;
        long ahead = (now / step + 1L) * step;
        float scale = pop < 0 ? 1.0F : (float) reactions.get(pop).scale();
        float lift = 0.0F;
        if (bob >= 0) {
            Reaction reaction = reactions.get(bob);
            double phase = phase(ahead, reaction.periodMillis());
            lift = (float) (reaction.height() * (1.0D - Math.cos(2.0D * Math.PI * phase)) / 2.0D);
        }
        float turn = spin < 0 ? 0.0F : (float) (360.0D * phase(ahead, reactions.get(spin).periodMillis()));
        float tilt = 0.0F;
        if (pulse >= 0) {
            Reaction reaction = reactions.get(pulse);
            double phase = phase(ahead, reaction.periodMillis());
            scale *= (float) (1.0D + (reaction.scale() - 1.0D) * (1.0D - Math.cos(2.0D * Math.PI * phase)) / 2.0D);
        }
        if (sway >= 0) {
            Reaction reaction = reactions.get(sway);
            tilt += (float) (reaction.angle() * Math.sin(2.0D * Math.PI * phase(ahead, reaction.periodMillis())));
        }
        if (floating >= 0) {
            Reaction reaction = reactions.get(floating);
            double phase = phase(ahead, reaction.periodMillis());
            lift += (float) (reaction.height() * (1.0D - Math.cos(2.0D * Math.PI * phase)) / 2.0D);
            tilt += (float) (reaction.angle() * Math.sin(2.0D * Math.PI * phase));
        }
        if (shake >= 0) {
            Reaction reaction = reactions.get(shake);
            double since = ahead - presence.timeline.startedAt(shake);
            tilt += (float) (reaction.angle() * Math.sin(2.0D * Math.PI * since / reaction.periodMillis())
                    * decay(since, reaction.durationMillis()));
        }
        if (bounce >= 0) {
            Reaction reaction = reactions.get(bounce);
            double since = ahead - presence.timeline.startedAt(bounce);
            lift += (float) (reaction.height() * Math.abs(Math.sin(Math.PI * since / reaction.periodMillis()))
                    * decay(since, reaction.durationMillis()));
        }
        String color = glow < 0 ? null : reactions.get(glow).color();
        List<String> lines = text < 0 ? null : reactions.get(text).text();
        String owner = text < 0 ? null : subject.owners[text];
        boolean flat = stage.flat(paper(subject, presence));
        boolean barred = subject.pages != null && subject.pages.barRow() >= 0;
        int ticksOverride = -1;
        Turn folding = null;
        if (lines == null && subject.pages != null
                && (presence.page != 0 || subject.typedPages || flat && barred || presence.turnAt != 0L)) {
            int shown = presence.page;
            if (presence.turnAt != 0L) {
                PageTurn.Step paging = PageTurn.at(subject.turnType, subject.turnEasing, subject.turnMillis,
                        now - presence.turnAt);
                if (paging.swapped() && presence.turnTo < 0) presence.turnTo = presence.page;
                shown = paging.swapped() ? presence.turnTo : presence.turnFrom;
                ticksOverride = paging.ticks();
                if (!paging.done()) {
                    folding = new Turn(subject.turnType, presence.turnSign, paging.exit(), (float) paging.factor(),
                            subject.turnDistance);
                } else {
                    presence.turnAt = 0L;
                    if (presence.page != shown) {
                        int target = presence.page;
                        presence.page = shown;
                        go(subject, presence, target, presence.turnSign, now);
                        paging = PageTurn.at(subject.turnType, subject.turnEasing, subject.turnMillis, 0L);
                        folding = new Turn(subject.turnType, presence.turnSign, paging.exit(), (float) paging.factor(),
                                subject.turnDistance);
                        ticksOverride = paging.ticks();
                    }
                }
            }
            List<String> page = subject.pages.page(shown, flat);
            lines = subject.typedPages
                    ? typed(page, subject.pageEffect, now - presence.pageAt, lively(seen, subject) && !ClientCost.effectsHidden(viewer))
                    : page;
            owner = subject.pagesOwner;
        }

        if (presence.swap != null) {
            long elapsed = now - presence.swapAt;
            Swap.Keyframe frame = presence.hidden ? presence.swap.leaving(elapsed, 1)
                    : presence.swap.arriving(elapsed, -1);
            folding = frame.turn();
            ticksOverride = frame.ticks();
            if (!presence.hidden && elapsed >= presence.swap.phaseMillis()) presence.swap = null;
        }

        if (ClientCost.effectsHidden(viewer)) {
            scale = 1.0F;
            lift = 0.0F;
            turn = 0.0F;
            tilt = 0.0F;
            color = null;
            folding = null;
        }

        Overlay old = presence.applied;
        if (old.scale() == scale && old.lift() == lift && old.spin() == turn && old.tilt() == tilt
                && Objects.equals(old.turn(), folding)
                && (color == null ? old.glow() == null : color.equals(old.glow()))
                && (lines == null ? old.text() == null : lines.equals(old.text()))
                && Objects.equals(owner, presence.owner)) return;
        boolean moving = bob >= 0 || spin >= 0 || pulse >= 0 || sway >= 0 || floating >= 0 || quick;
        boolean still = (color == null ? old.glow() == null : color.equals(old.glow()))
                && (lines == null ? old.text() == null : lines.equals(old.text()))
                && Objects.equals(owner, presence.owner);
        if (moving && still && seen != null && behind(subject, seen, presence)) return;
        int ticks = ticksOverride >= 0 ? ticksOverride : moving ? stepTicks + 1 : settings.transitionTicks();
        Overlay next = new Overlay(scale, lift, turn, color, lines, ticks, tilt, folding);
        presence.applied = next;
        presence.owner = owner;
        changes++;
        send(subject, viewer, next, owner);
    }

    static List<String> typed(List<String> page, TextEffect effect, long elapsed, boolean live) {
        List<String> out = new ArrayList<>(page.size());
        for (String line : page) out.add(TextEffect.animate(line, effect, elapsed, live));
        return out;
    }

    private static boolean lively(Viewer viewer, Subject subject) {
        if (viewer == null || subject.target == null) return false;
        double limit = TextEffect.animateDistance();
        return distanceSquared(viewer.eye(), subject) <= limit * limit;
    }

    private static boolean behind(Subject subject, Viewer viewer, Presence presence) {
        Target target = subject.target;
        if (target == null) return false;
        BoundingBox box = target.box();
        double radius = Math.sqrt(box.getWidthX() * box.getWidthX() + box.getHeight() * box.getHeight()
                + box.getWidthZ() * box.getWidthZ()) / 2.0D;
        boolean sees = ViewCone.sees(viewer.eye(), target.world(), box.getCenterX(), box.getCenterY(),
                box.getCenterZ(), radius, !presence.away);
        presence.away = !sees;
        return !sees;
    }

    private void send(Subject subject, UUID viewer, Overlay overlay, String owner) {
        for (int i = 0; i < subject.names.length; i++) {
            Overlay part = part(overlay, i == 0, subject.names[i].equals(owner));
            stage.show(subject.names[i], viewer, part);
            ClientCost.reaction(viewer, subject.names[i], !part.plain());
        }
    }

    static Overlay part(Overlay overlay, boolean root, boolean owner) {
        if (overlay.plain()) return overlay;
        List<String> text = owner ? overlay.text() : null;
        if (root) {
            return text == overlay.text() ? overlay
                    : new Overlay(overlay.scale(), overlay.lift(), overlay.spin(), overlay.glow(), text, overlay.ticks(),
                    overlay.tilt(), owner ? overlay.turn() : null);
        }
        return text == null ? Overlay.NONE
                : new Overlay(1.0F, 0.0F, 0.0F, null, text, overlay.ticks(), 0.0F, overlay.turn());
    }

    static int motionStep(LifeSettings settings, long bobPeriodMillis, long spinPeriodMillis, long waveMillis,
                          boolean quick) {
        if (quick) return 1;
        int base = motionStep(settings, bobPeriodMillis, spinPeriodMillis);
        if (waveMillis <= 0L) return base;
        int wave = (int) Math.max(1L, waveMillis / MILLIS_PER_TICK / settings.motion().segments());
        return bobPeriodMillis <= 0L && spinPeriodMillis <= 0L ? wave : Math.min(base, wave);
    }

    static double decay(double since, long durationMillis) {
        if (durationMillis <= 0L) return 1.0D;
        double left = 1.0D - since / durationMillis;
        return left <= 0.0D ? 0.0D : left * left;
    }

    static int motionStep(LifeSettings settings, long bobPeriodMillis, long spinPeriodMillis) {
        long step = Long.MAX_VALUE;
        if (bobPeriodMillis > 0L) step = bobPeriodMillis / MILLIS_PER_TICK / settings.bobSegments();
        if (spinPeriodMillis > 0L) {
            step = Math.min(step, spinPeriodMillis / MILLIS_PER_TICK / settings.spinSegments());
        }
        return (int) Math.max(settings.motionTicks(), step == Long.MAX_VALUE ? settings.motionTicks() : step);
    }

    private static double phase(long at, long period) {

        return (double) (at % period) / period;
    }

    private void once(Subject subject, UUID viewer, Presence presence, int slot, long now) {
        Reaction reaction = subject.reactions.get(slot);
        String owner = subject.owners[slot];
        if ((reaction.effect() == Effect.EMOTE || reaction.effect() == Effect.PARTICLE
                || reaction.effect() == Effect.ANIMATION) && ClientCost.effectsHidden(viewer)) return;
        switch (reaction.effect()) {
            case EMOTE -> stage.gesture(subject.names[0], viewer, reaction.value());
            case PAGE -> {
                if (subject.pages == null) return;
                int to = Pages.target(reaction.value(), presence.page, subject.pages.size());
                if (to >= 0) go(subject, presence, to, Pages.side(reaction.value(), presence.page, to), now);
            }
            case ANIMATION -> stage.animate(subject.names[0], viewer, reaction.value());
            case SOUND, PARTICLE, COMMAND, CONSOLE, MESSAGE, DIALOG, SERVER, TELEPORT, GIVE, TITLE, POPUP -> {
                Target at = subject.main;
                for (int i = 0; i < subject.names.length; i++) {
                    if (subject.names[i].equals(owner) && subject.parts[i] != null) at = subject.parts[i];
                }
                effects.play(presence.player, reaction, at);
            }
            case POP, GLOW, TEXT, BOB, SPIN, PULSE, SWAY, FLOAT, SHAKE, BOUNCE, ACTIONBAR, BOSSBAR -> {
            }
        }
    }
}
