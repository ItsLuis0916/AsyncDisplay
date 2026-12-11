package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import dev.luis.asyncDisplay.object.ObjectType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class ClientCost {

    public enum Kind {
        TEXT,
        ITEM,
        BLOCK,
        INTERACTION,
        RIG,
        ENTITY
    }

    public static final String ALL = "all";
    public static final String EFFECTS = "effects";
    public static final List<String> GROUPS = List.of(ALL, "type:text", "type:item", "type:npc", "type:menu",
            "type:model", EFFECTS);

    public record Tally(String name, int[] entities, int glyphs, double updates, int effects, boolean reaction) {

        public int count(Kind kind) {
            return entities[kind.ordinal()];
        }

        public int total() {
            return Arrays.stream(entities).sum();
        }
    }

    public record Weights(Map<Kind, Double> entities, double glyph, double update) {

        public double cost(Tally tally) {
            double cost = tally.glyphs() * glyph + tally.updates() * update;
            for (Kind kind : Kind.values()) cost += tally.count(kind) * entities.getOrDefault(kind, 0.0D);
            return cost;
        }
    }

    private static final int SHADOW_FLAGS_INDEX = 27;
    private static final int WINDOW_SECONDS = 5;

    private static final class Owner extends WeakReference<Object> {
        private final int id;
        private final String name;
        private final boolean rig;

        private Owner(Object holder, int id, String name, boolean rig) {
            super(holder, GONE);
            this.id = id;
            this.name = name;
            this.rig = rig;
        }
    }

    static final class Rate {
        private final int[] counts = new int[WINDOW_SECONDS + 1];
        private long second;

        synchronized void hit(long now) {
            roll(now);
            counts[(int) (now % counts.length)]++;
        }

        synchronized double perSecond(long now) {
            roll(now);
            int total = -counts[(int) (now % counts.length)];
            for (int count : counts) total += count;
            return total / (double) WINDOW_SECONDS;
        }

        private void roll(long now) {
            if (now - second >= counts.length) Arrays.fill(counts, 0);
            else for (long at = second + 1; at <= now; at++) counts[(int) (at % counts.length)] = 0;
            second = Math.max(second, now);
        }
    }

    private static final class Shown {
        private final String name;
        private final Kind kind;
        private volatile Component text;
        private volatile boolean shadow;
        private volatile long effectSecond;

        private Shown(String name, Kind kind) {
            this.name = name;
            this.kind = kind;
        }
    }

    private static final class Seen {
        private volatile Set<String> hidden = Set.of();
        private final Map<Integer, Shown> shown = new ConcurrentHashMap<>();
        private final Set<Integer> dropped = ConcurrentHashMap.newKeySet();
        private final Map<String, Rate> rates = new ConcurrentHashMap<>();
        private final Set<String> reacting = ConcurrentHashMap.newKeySet();
    }

    private static final ReferenceQueue<Object> GONE = new ReferenceQueue<>();
    private static final Map<Integer, Owner> OWNERS = new ConcurrentHashMap<>();
    private static final Map<UUID, Seen> VIEWERS = new ConcurrentHashMap<>();
    private static volatile Function<String, ObjectType> types = name -> null;

    private ClientCost() {
    }

    public static void types(Function<String, ObjectType> lookup) {
        types = lookup;
    }

    static void own(Object holder, int id, String name, boolean rig) {
        for (Reference<?> dead = GONE.poll(); dead != null; dead = GONE.poll()) {
            Owner owner = (Owner) dead;
            OWNERS.remove(owner.id, owner);
        }
        int suffix = name.indexOf('~');
        OWNERS.put(id, new Owner(holder, id, suffix < 0 ? name : name.substring(0, suffix), rig));
    }

    static boolean blocks(Set<String> hidden, String name, Kind kind, ObjectType type) {
        if (hidden.isEmpty()) return false;
        if (hidden.contains(ALL) || hidden.contains(name)) return true;
        if (kind == Kind.TEXT && hidden.contains("type:text")) return true;
        if (kind == Kind.ITEM && hidden.contains("type:item")) return true;
        return type == ObjectType.NPC && hidden.contains("type:npc")
                || type == ObjectType.MENU && hidden.contains("type:menu")
                || type == ObjectType.MODEL && hidden.contains("type:model");
    }

    static boolean pass(UUID viewer, PacketWrapper<?> packet) {
        if (packet instanceof WrapperPlayServerSpawnEntity spawn) {
            return spawned(viewer, spawn.getEntityId(), kind(spawn.getEntityType()));
        }
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return true;
        if (packet instanceof WrapperPlayServerEntityMetadata metadata) return metadata(seen, metadata);
        if (packet instanceof WrapperPlayServerDestroyEntities destroy) {
            destroyed(viewer, destroy.getEntityIds());
            return true;
        }
        if (seen.dropped.isEmpty()) return true;
        int id;
        if (packet instanceof WrapperPlayServerEntityTeleport move) id = move.getEntityId();
        else if (packet instanceof WrapperPlayServerEntityHeadLook head) id = head.getEntityId();
        else if (packet instanceof WrapperPlayServerEntityRotation turn) id = turn.getEntityId();
        else if (packet instanceof WrapperPlayServerEntityRelativeMoveAndRotation step) id = step.getEntityId();
        else if (packet instanceof WrapperPlayServerEntityEquipment gear) id = gear.getEntityId();
        else if (packet instanceof WrapperPlayServerEntityAnimation swing) id = swing.getEntityId();
        else if (packet instanceof WrapperPlayServerSetPassengers ride) id = ride.getEntityId();
        else if (packet instanceof WrapperPlayServerUpdateAttributes attributes) id = attributes.getEntityId();
        else return true;
        return wants(viewer, id);
    }

    static boolean wants(UUID viewer, int id) {
        Seen seen = VIEWERS.get(viewer);
        return seen == null || !seen.dropped.contains(id);
    }

    static void destroyed(UUID viewer, int... ids) {
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return;
        for (int id : ids) {
            seen.shown.remove(id);
            seen.dropped.remove(id);
        }
    }

    static boolean spawned(UUID viewer, int id, Kind entity) {
        Seen seen = VIEWERS.computeIfAbsent(viewer, ignored -> new Seen());
        Owner owner = OWNERS.get(id);
        String name = owner == null ? "" : owner.name;
        Kind kind = owner != null && owner.rig ? Kind.RIG : entity;
        Set<String> hidden = seen.hidden;
        if (!hidden.isEmpty() && blocks(hidden, name, kind, types.apply(name))) {
            seen.shown.remove(id);
            seen.dropped.add(id);
            return false;
        }
        seen.dropped.remove(id);
        seen.shown.put(id, new Shown(name, kind));
        return true;
    }

    private static Kind kind(EntityType type) {
        if (type == EntityTypes.TEXT_DISPLAY) return Kind.TEXT;
        if (type == EntityTypes.ITEM_DISPLAY) return Kind.ITEM;
        if (type == EntityTypes.BLOCK_DISPLAY) return Kind.BLOCK;
        return type == EntityTypes.INTERACTION ? Kind.INTERACTION : Kind.ENTITY;
    }

    private static boolean metadata(Seen seen, WrapperPlayServerEntityMetadata metadata) {
        int id = metadata.getEntityId();
        Shown shown = seen.shown.get(id);
        if (shown == null) return !seen.dropped.contains(id);
        count(seen, shown);
        if (shown.kind != Kind.TEXT) return true;
        List<EntityData<?>> data = metadata.getEntityMetadata();
        for (int i = 0; i < data.size(); i++) read(shown, data.get(i).getIndex(), data.get(i).getValue());
        return true;
    }

    private static void read(Shown shown, int index, Object value) {
        if (value instanceof Component text) shown.text = text;
        else if (index == SHADOW_FLAGS_INDEX && value instanceof Byte flags) {
            shown.shadow = (flags & PacketDisplay.FLAG_SHADOW) != 0;
        }
    }

    static void field(UUID viewer, int id, int index, Object value) {
        Seen seen = VIEWERS.get(viewer);
        Shown shown = seen == null ? null : seen.shown.get(id);
        if (shown != null) read(shown, index, value);
    }

    private static void count(Seen seen, Shown shown) {
        seen.rates.computeIfAbsent(shown.name, ignored -> new Rate()).hit(second());
    }

    private static long second() {
        return System.currentTimeMillis() / 1000L;
    }

    static boolean text(UUID viewer, int id, Component content) {
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return true;
        Shown shown = seen.shown.get(id);
        if (shown == null) return !seen.dropped.contains(id);
        count(seen, shown);
        shown.text = content;
        return true;
    }

    static void effect(UUID viewer, int id) {
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return;
        Shown shown = seen.shown.get(id);
        if (shown != null) shown.effectSecond = second();
    }

    public static void reaction(UUID viewer, String name, boolean active) {
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return;
        if (active) seen.reacting.add(name);
        else seen.reacting.remove(name);
    }

    public static boolean effectsHidden(UUID viewer) {
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return false;
        Set<String> hidden = seen.hidden;
        return hidden.contains(EFFECTS) || hidden.contains(ALL);
    }

    public static Set<String> hidden(UUID viewer) {
        Seen seen = VIEWERS.get(viewer);
        return seen == null ? Set.of() : seen.hidden;
    }

    public static void hide(UUID viewer, Set<String> targets) {
        VIEWERS.computeIfAbsent(viewer, ignored -> new Seen()).hidden = Set.copyOf(targets);
    }

    static int[] shownIds(UUID viewer) {
        Seen seen = VIEWERS.get(viewer);
        return seen == null ? new int[0] : seen.shown.keySet().stream().mapToInt(Integer::intValue).toArray();
    }

    static void forgetShown(UUID viewer) {
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return;
        seen.shown.clear();
        seen.dropped.clear();
        seen.reacting.clear();
    }

    static void quit(UUID viewer) {
        VIEWERS.remove(viewer);
    }

    public static void clear() {
        VIEWERS.clear();
    }

    public static List<Tally> tally(UUID viewer) {
        Seen seen = VIEWERS.get(viewer);
        if (seen == null) return List.of();
        long now = second();
        Map<String, int[]> counts = new HashMap<>();
        for (Shown shown : seen.shown.values()) {
            if (shown.name.isEmpty()) continue;
            int[] sum = counts.computeIfAbsent(shown.name, ignored -> new int[Kind.values().length + 2]);
            sum[shown.kind.ordinal()]++;
            Component text = shown.text;
            if (text != null) sum[Kind.values().length] += glyphs(text) * (shown.shadow ? 2 : 1);
            if (shown.effectSecond >= now - WINDOW_SECONDS) sum[Kind.values().length + 1]++;
        }
        List<Tally> all = new ArrayList<>(counts.size());
        counts.forEach((name, sum) -> {
            Rate rate = seen.rates.get(name);
            all.add(new Tally(name, Arrays.copyOf(sum, Kind.values().length), sum[Kind.values().length],
                    rate == null ? 0.0D : rate.perSecond(now), sum[Kind.values().length + 1],
                    seen.reacting.contains(name)));
        });
        return all;
    }

    static int glyphs(Component component) {
        int count = 0;
        if (component instanceof TextComponent text) {
            String content = text.content();
            for (int i = 0; i < content.length(); ) {
                int point = content.codePointAt(i);
                if (!Character.isWhitespace(point)) count++;
                i += Character.charCount(point);
            }
        } else {
            count = 1;
        }
        for (Component child : component.children()) count += glyphs(child);
        return count;
    }
}
