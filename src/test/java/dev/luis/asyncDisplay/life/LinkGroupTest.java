package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.npc.NpcSpec;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.render.Viewer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkGroupTest {

    private static final LifeSettings SETTINGS = LifeSettings.read(new YamlConfiguration());
    private static final BoundingBox BODY = new BoundingBox(-0.3D, 0.0D, 4.7D, 0.3D, 1.8D, 5.3D);
    private static final BoundingBox LABEL = new BoundingBox(-0.6D, 2.3D, 4.9D, 0.6D, 2.6D, 5.1D);

    private record Shown(int tick, String name, Overlay overlay) {
    }

    private static final class Fake implements Stage {
        private final Map<String, Target> targets = new HashMap<>();
        private final List<Shown> shown = new ArrayList<>();
        private final List<String> gestures = new ArrayList<>();
        private final Object handle = new Object();
        private int tick;

        @Override
        public Target target(String name) {
            return targets.get(name);
        }

        @Override
        public Object handle(String name, UUID viewer) {
            return targets.containsKey(name) ? handle : null;
        }

        @Override
        public void show(String name, UUID viewer, Overlay overlay) {
            shown.add(new Shown(tick, name, overlay));
        }

        @Override
        public void gesture(String name, UUID viewer, String emote) {
            gestures.add(name + " " + emote);
        }

        @Override
        public void animate(String name, UUID viewer, String clip) {
        }

        @Override
        public void flush() {
        }

        private Shown last(String name) {
            for (int i = shown.size() - 1; i >= 0; i--) {
                if (shown.get(i).name().equals(name)) return shown.get(i);
            }
            return null;
        }
    }

    private static <T> T fake(Class<T> type, Map<String, Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> answers.get(method.getName());
                }));
    }

    private static List<DisplayObject> objects(boolean link) throws Exception {
        DisplayObject npc = DisplayObject.parse("npc", """
                type: NPC
                entity: minecraft:player
                position: {world: w, x: 0, y: 0, z: 5}
                reactions:
                - {trigger: LOOK, effect: POP, scale: 1.18}
                - {trigger: LOOK, effect: GLOW, color: yellow}
                - {trigger: RIGHT_CLICK, effect: EMOTE, value: wave}
                """);
        DisplayObject label = DisplayObject.parse("npc_label", """
                type: HOLOGRAM
                position: {world: w, x: 0, y: 2.3, z: 5}
                attach: {to: npc, link: %s, offset: {x: 0, y: 2.3, z: 0}}
                text: [Label]
                reactions:
                - {trigger: LOOK, effect: TEXT, text: [Hi]}
                """.formatted(link));
        return List.of(label, npc);
    }

    private static Map<UUID, Viewer> watcher(UUID uuid, World world, double eyeY) {
        Player player = fake(Player.class, Map.of("getUniqueId", uuid));
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(uuid, new Viewer(player, new Location(world, 0.0D, eyeY, 1.0D, 0.0F, 0.0F), false));
        return online;
    }

    private static Fake stage(World world) {
        Fake stage = new Fake();
        stage.targets.put("npc", new Target(world, BODY, 48.0F));
        stage.targets.put("npc_label", new Target(world, LABEL, 40.0F));
        return stage;
    }

    private static void run(LifeEngine engine, Fake stage, List<DisplayObject> objects, Map<UUID, Viewer> online,
                            int from, int to) {
        for (int tick = from; tick < to; tick++) {
            stage.tick = tick;
            engine.tick(objects, online, List.of(), 1000L + tick * 50L, 1);
        }
    }

    @Test
    void lookingAtTheLabelPlaysTheWholeGroupInOneTick() throws Exception {
        World world = fake(World.class, Map.of());
        Fake stage = stage(world);
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        UUID uuid = UUID.randomUUID();
        List<DisplayObject> objects = objects(true);
        run(engine, stage, objects, watcher(uuid, world, 2.45D), 0, 10);

        Shown npc = stage.last("npc");
        Shown label = stage.last("npc_label");
        assertEquals(npc.tick(), label.tick());
        assertEquals(1.18F, npc.overlay().scale());
        assertEquals("yellow", npc.overlay().glow());
        assertNull(label.overlay().glow());
        assertEquals(npc.overlay().ticks(), label.overlay().ticks());
        assertEquals(1.0F, label.overlay().scale());
        assertEquals(List.of("Hi"), label.overlay().text());
        assertNull(npc.overlay().text());
        assertEquals("npc", engine.root("npc_label"));

        assertTrue(engine.clicks("npc_label"));
        assertTrue(engine.click("npc_label", uuid, false));
        run(engine, stage, objects, watcher(uuid, world, 2.45D), 10, 11);
        assertEquals(List.of("npc wave"), stage.gestures);

        run(engine, stage, objects, watcher(uuid, world, 30.0D), 11, 40);
        assertTrue(stage.last("npc").overlay().plain());
        assertTrue(stage.last("npc_label").overlay().plain());
        assertEquals(stage.last("npc").tick(), stage.last("npc_label").tick());
    }

    @Test
    void lookingAtTheBodyAlsoReachesTheLabel() throws Exception {
        World world = fake(World.class, Map.of());
        Fake stage = stage(world);
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        run(engine, stage, objects(true), watcher(UUID.randomUUID(), world, 1.2D), 0, 10);
        assertEquals("yellow", stage.last("npc").overlay().glow());
        assertNull(stage.last("npc_label").overlay().glow());
        assertEquals(stage.last("npc").tick(), stage.last("npc_label").tick());
    }

    @Test
    void unlinkedLabelKeepsItsOwnReactions() throws Exception {
        World world = fake(World.class, Map.of());
        Fake stage = stage(world);
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        run(engine, stage, objects(false), watcher(UUID.randomUUID(), world, 2.45D), 0, 10);
        assertNull(stage.last("npc"));
        assertNull(stage.last("npc_label").overlay().glow());
        assertEquals("npc_label", engine.root("npc_label"));
        assertFalse(engine.clicks("npc_label"));
    }

    @Test
    void jsonObjectFilesFormTheSameGroup() throws Exception {
        DisplayObject npc = DisplayObject.parse("npc", """
                {"type": "NPC", "entity": "minecraft:player",
                 "position": {"world": "w", "x": 0, "y": 0, "z": 5},
                 "reactions": [{"trigger": "LOOK", "effect": "POP", "scale": 1.18}]}
                """);
        DisplayObject label = DisplayObject.parse("npc_label", """
                {"type": "HOLOGRAM",
                 "position": {"world": "w", "x": 0, "y": 2.3, "z": 5},
                 "text": ["Label"],
                 "attach": {"to": "npc", "offset": {"x": 0.0, "y": 2.3, "z": 0.0}}}
                """);
        World world = fake(World.class, Map.of());
        Fake stage = stage(world);
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        run(engine, stage, List.of(label, npc), watcher(UUID.randomUUID(), world, 2.45D), 0, 10);
        assertEquals("npc", engine.root("npc_label"));
        assertEquals(1.18F, stage.last("npc").overlay().scale());
        assertEquals(stage.last("npc").tick(), stage.last("npc_label").tick());
    }

    @Test
    void bobAndSpinSendFewerKeyframesThanTheMotionStep() {
        assertEquals(11, LifeEngine.motionStep(SETTINGS, 7000L, 0L));
        assertEquals(4, LifeEngine.motionStep(SETTINGS, 2600L, 0L));
        assertEquals(SETTINGS.motionTicks(), LifeEngine.motionStep(SETTINGS, 1200L, 0L));

        assertEquals(10, LifeEngine.motionStep(SETTINGS, 0L, 12000L));
        assertEquals(10, LifeEngine.motionStep(SETTINGS, 7000L, 12000L));
        assertEquals(SETTINGS.motionTicks(), LifeEngine.motionStep(SETTINGS, 0L, 0L));
        double height = 0.6D;
        int segments = SETTINGS.bobSegments();
        double sag = height / 2.0D * (1.0D - Math.cos(Math.PI / segments));
        assertTrue(sag < 0.02D, String.valueOf(sag));
    }

    @Test
    void unionCoversEveryPart() {

        World world = fake(World.class, Map.of());
        Target body = new Target(world, BODY, 48.0F);
        Target union = LifeEngine.union(new Target[]{body, new Target(world, LABEL, 40.0F)}, body);
        assertEquals(2.6D, union.box().getMaxY(), 1.0E-9D);
        assertEquals(-0.6D, union.box().getMinX(), 1.0E-9D);
        assertEquals(body, LifeEngine.union(new Target[]{body, null}, body));
    }

    @Test
    void labelHeightFollowsEveryScaleStep() {
        Attach attach = new Attach("npc", 0.0D, 2.3D, 0.0D);
        int ticks = SETTINGS.attributeScaleTicks();
        float previous = 1.0F;
        double largest = 0.0D;
        for (int tick = 1; tick <= ticks; tick++) {
            float factor = NpcSpec.grow(1.0F, 1.18F, tick, ticks);
            assertTrue(factor >= previous);
            largest = Math.max(largest, factor - previous);
            double labelY = attach.y() + attach.lift(factor, 0.0D);
            assertEquals(attach.y() * factor, labelY, 1.0E-5D);
            previous = factor;
        }
        assertEquals(1.18F, previous);
        assertTrue(largest <= Math.PI / 2.0D * 0.18D / ticks + 1.0E-4D);
        assertTrue(largest < 0.18D / SETTINGS.transitionTicks());
        assertEquals(1.18F, NpcSpec.grow(1.0F, 1.18F, ticks + 3, ticks));
    }
}
