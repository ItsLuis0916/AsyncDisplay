package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.life.Effect;
import dev.luis.asyncDisplay.life.IdleClock;
import dev.luis.asyncDisplay.life.LifeEngine;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Sight;
import dev.luis.asyncDisplay.life.Stage;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.life.Templates;
import dev.luis.asyncDisplay.life.Timeline;
import dev.luis.asyncDisplay.life.Trigger;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.render.Viewer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LifeTest {

    private static final BoundingBox BOX = new BoundingBox(-0.5D, 0.0D, 4.5D, 0.5D, 2.0D, 5.5D);
    private static final LifeSettings SETTINGS = LifeSettings.read(new YamlConfiguration());

    private static YamlConfiguration resource(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                LifeTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static boolean looks(double x, double y, float yaw, float pitch, double padding, double reach) {
        return Sight.looks(x, y, 0.0D, yaw, pitch, BOX, padding, reach);
    }

    @Test
    void crosshairHitsEdgeMissAndReach() {
        assertTrue(looks(0.0D, 1.0D, 0.0F, 0.0F, 0.0D, 8.0D));
        assertTrue(looks(0.499D, 1.0D, 0.0F, 0.0F, 0.0D, 8.0D));
        assertFalse(looks(0.501D, 1.0D, 0.0F, 0.0F, 0.0D, 8.0D));
        assertTrue(looks(0.6D, 1.0D, 0.0F, 0.0F, 0.15D, 8.0D));
        assertFalse(looks(0.0D, 1.0D, 180.0F, 0.0F, 0.0D, 8.0D));
        assertFalse(looks(0.0D, 1.0D, 90.0F, 0.0F, 0.0D, 8.0D));
        assertFalse(looks(0.0D, 1.0D, 0.0F, -45.0F, 0.0D, 8.0D));
        assertTrue(looks(0.0D, 1.0D, 0.0F, 0.0F, 0.0D, 4.5D));
        assertFalse(looks(0.0D, 1.0D, 0.0F, 0.0F, 0.0D, 4.4D));
        assertTrue(Sight.looks(0.0D, 6.0D, 5.0D, 0.0F, 90.0F, BOX, 0.0D, 8.0D));
        assertTrue(Sight.looks(0.0D, 1.0D, 5.0D, 123.0F, 10.0F, BOX, 0.0D, 8.0D));
    }

    @Test
    void proximityHasHysteresis() {
        assertEquals(0.0D, Sight.distanceSquared(0.0D, 1.0D, 5.0D, BOX));
        assertEquals(20.25D, Sight.distanceSquared(0.0D, 1.0D, 0.0D, BOX));
        boolean inside = false;
        int switches = 0;
        for (double distance : new double[]{7.0D, 5.01D, 5.0D, 5.2D, 4.9D, 5.9D, 6.0D, 6.01D, 5.5D, 5.2D}) {
            boolean next = Sight.near(inside, distance * distance, 5.0D, 1.0D);
            if (next != inside) switches++;
            inside = next;
        }
        assertEquals(2, switches);
        assertFalse(inside);
    }

    @Test
    void idleClockBeatsOnceAndHolds() {
        IdleClock clock = new IdleClock(1000L, 0L);
        assertFalse(clock.due(999L));
        assertTrue(clock.due(1000L));
        assertFalse(clock.due(1001L));
        assertTrue(clock.due(2000L));
        assertTrue(clock.due(9000L));
        assertFalse(clock.due(9500L));
        clock.hold(9900L);
        assertFalse(clock.due(10000L));
        assertTrue(clock.due(10900L));
    }

    private static Reaction reaction(String effect, Object... more) {
        Map<String, Object> map = new HashMap<>(Map.of("trigger", "RIGHT_CLICK", "effect", effect));
        for (int i = 0; i < more.length; i += 2) map.put((String) more[i], more[i + 1]);
        return Reaction.read(map, SETTINGS);
    }

    @Test
    void reactionStartsAfterDelayRunsAndResets() {
        List<Reaction> reactions = List.of(reaction("POP"));
        Timeline timeline = new Timeline(new long[1]);
        assertTrue(timeline.start(0, 0L, 100L, 500L, 1000L));
        assertEquals(0L, timeline.advance(50L));
        assertEquals(-1, timeline.top(Effect.Channel.SCALE, reactions));
        assertEquals(1L, timeline.advance(100L));
        assertEquals(0, timeline.top(Effect.Channel.SCALE, reactions));
        assertEquals(0L, timeline.advance(599L));
        assertEquals(0, timeline.top(Effect.Channel.SCALE, reactions));
        timeline.advance(600L);
        assertEquals(-1, timeline.top(Effect.Channel.SCALE, reactions));
        assertTrue(timeline.idle());
        assertFalse(timeline.start(0, 999L, 0L, 500L, 1000L));
        assertTrue(timeline.start(0, 1000L, 0L, 500L, 1000L));
    }

    @Test
    void overlappingReactionsFallBackToTheOlderOne() {
        List<Reaction> reactions = List.of(reaction("POP"), reaction("POP", "scale", 2.0D));
        Timeline timeline = new Timeline(new long[2]);
        timeline.start(0, 0L, 0L, Timeline.HELD, 0L);
        timeline.advance(0L);
        timeline.start(1, 100L, 0L, 200L, 0L);
        timeline.advance(100L);
        assertEquals(1, timeline.top(Effect.Channel.SCALE, reactions));
        timeline.advance(300L);
        assertEquals(0, timeline.top(Effect.Channel.SCALE, reactions));
        timeline.release(0, 400L);
        timeline.advance(400L);
        assertEquals(-1, timeline.top(Effect.Channel.SCALE, reactions));

        timeline.start(1, 500L, 0L, 200L, 0L);
        timeline.advance(500L);
        assertFalse(timeline.start(1, 650L, 0L, 200L, 0L));
        timeline.advance(800L);
        assertEquals(1, timeline.top(Effect.Channel.SCALE, reactions));
        timeline.advance(850L);
        assertTrue(timeline.idle());

        timeline.start(0, 900L, 100L, Timeline.HELD, 0L);
        timeline.release(0, 950L);
        assertEquals(0L, timeline.advance(1100L));
        assertTrue(timeline.idle());
    }

    @Test
    void reactionDefaultsAndLimits() {
        assertNull(Reaction.read(Map.of("trigger", "LOOK"), SETTINGS));
        assertNull(Reaction.read(Map.of("trigger", "NOPE", "effect", "POP"), SETTINGS));
        Reaction pop = Reaction.read(Map.of("trigger", "look", "effect", "pop"), SETTINGS);
        assertEquals(Trigger.LOOK, pop.trigger());
        assertEquals(1.2D, pop.scale());
        assertEquals(4.5D, pop.range());
        assertEquals(1000L, reaction("CONSOLE", "value", "say x").cooldownMillis());
        assertEquals(10000L, Reaction.read(Map.of("trigger", "IDLE", "effect", "SOUND"), SETTINGS).everyMillis());
        assertEquals(0L, Reaction.read(Map.of("trigger", "IDLE", "effect", "SPIN"), SETTINGS).everyMillis());
    }

    @Test
    void shippedTemplatesAreValidReactions(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("templates.yml"), resource("templates.yml").saveToString());
        Templates templates = new Templates(root);
        templates.reload();
        assertEquals(List.of("pop-look", "glow-look", "wave-near", "float", "spin", "click-sound", "pulse", "sway",
                        "float-sway", "shake-click", "bounce-click", "pulse-look", "glance-near", "nod-click",
                        "greet-chain"),
                templates.all().stream().map(Templates.Template::name).toList());
        ValueCheck check = new ValueCheck(resource("schema.yml"),
                resource("config.yml").getConfigurationSection("limits"), raw -> true, raw -> true, raw -> true);
        for (Templates.Template template : templates.all()) {
            YamlConfiguration object = new YamlConfiguration();
            Templates.apply(object, template);
            assertNull(check.check(new YamlConfiguration(), object), template.name());
            assertEquals(template.reactions().size(), Reaction.readAll(object, SETTINGS).size(), template.name());
        }
        YamlConfiguration wave = new YamlConfiguration();
        Templates.apply(wave, templates.get("wave-near"));
        Reaction waving = Reaction.readAll(wave, SETTINGS).get(0);
        assertEquals(Trigger.NEAR, waving.trigger());
        assertEquals("wave", waving.value());
        assertEquals(5.0D, waving.range());
        assertEquals(3000L, waving.cooldownMillis());
    }

    @Test
    void badReactionValuesAreRejected() throws Exception {
        ValueCheck check = new ValueCheck(resource("schema.yml"),
                resource("config.yml").getConfigurationSection("limits"), raw -> true, raw -> true, raw -> true);
        for (Map<String, Object> bad : List.<Map<String, Object>>of(Map.of("trigger", "STARE"),
                Map.of("effect", "EXPLODE"), Map.of("scale", 400), Map.of("delay-millis", -1), Map.of("sale", 1))) {
            YamlConfiguration object = new YamlConfiguration();
            object.set("reactions", List.of(bad));
            assertNotNull(check.check(new YamlConfiguration(), object), bad.toString());
        }
    }

    @Test
    void ownTemplatesAreSavedLoadedAndApplied(@TempDir Path root) throws Exception {
        YamlConfiguration source = new YamlConfiguration();
        source.set("reactions", List.of(Map.of("trigger", "LOOK", "effect", "TEXT", "text", List.of("a", "b"))));
        Templates templates = new Templates(root);
        assertFalse(templates.save("../evil", source.getMapList("reactions")));
        assertFalse(templates.save("empty", List.of()));
        assertTrue(templates.save("mine", source.getMapList("reactions")));
        assertTrue(Files.isRegularFile(root.resolve("templates").resolve("mine.yml")));

        Templates reread = new Templates(root);
        reread.reload();
        YamlConfiguration target = new YamlConfiguration();
        target.set("reactions", List.of(Map.of("trigger", "NEAR", "effect", "GLOW")));
        Templates.apply(target, reread.get("mine"));
        Templates.apply(target, reread.get("mine"));
        List<Reaction> applied = Reaction.readAll(target, SETTINGS);
        assertEquals(2, applied.size());
        assertEquals(List.of("a", "b"), applied.get(1).text());
    }

    @Test
    void aBrokenTemplateFileIsNeverOverwritten(@TempDir Path root) throws Exception {
        Path file = root.resolve("templates").resolve("mine.yml");
        Files.createDirectories(file.getParent());
        String broken = "reactions:\n  - trigger: \"LOOK\n";
        Files.writeString(file, broken);
        Templates templates = new Templates(root);
        assertFalse(templates.save("mine", List.of(Map.of("trigger", "NEAR", "effect", "GLOW"))));
        assertEquals(broken, Files.readString(file));
    }

    private static <T> T fake(Class<T> type, Map<String, Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> answers.get(method.getName());
                }));
    }

    private static final class Fake implements Stage {
        private final Map<String, Target> targets = new HashMap<>();
        private final Map<UUID, Overlay> shown = new HashMap<>();
        private final List<String> gestures = new ArrayList<>();
        private final Object handle = new Object();

        @Override
        public Target target(String name) {
            return targets.get(name);
        }

        @Override
        public Object handle(String name, UUID viewer) {
            return handle;
        }

        @Override
        public void show(String name, UUID viewer, Overlay overlay) {
            shown.put(viewer, overlay);
        }

        @Override
        public void gesture(String name, UUID viewer, String emote) {
            gestures.add(viewer + " " + emote);
        }

        @Override
        public void animate(String name, UUID viewer, String clip) {
        }

        @Override
        public void flush() {
        }
    }

    private static DisplayObject object(String reactions) throws Exception {
        return DisplayObject.parse("sign", "type: HOLOGRAM\nposition: {world: w, x: 0, y: 0, z: 5}\nreactions:\n"
                + reactions);
    }

    private static Viewer viewer(UUID uuid, World world, double z, float yaw) {
        Player player = fake(Player.class, Map.of("getUniqueId", uuid));
        return new Viewer(player, new Location(world, 0.0D, 1.0D, z, yaw, 0.0F), false);
    }

    @Test
    void onlyTheTriggeringPlayerSeesTheReaction() throws Exception {
        World world = fake(World.class, Map.of());
        Fake stage = new Fake();
        stage.targets.put("sign", new Target(world, BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        List<DisplayObject> objects = List.of(object("""
                - {trigger: LOOK, effect: POP, scale: 1.5}
                - {trigger: NEAR, effect: EMOTE, value: wave}
                - {trigger: RIGHT_CLICK, effect: GLOW, color: red, duration-millis: 500}
                """));
        UUID looker = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(looker, viewer(looker, world, 1.0D, 0.0F));
        online.put(other, viewer(other, world, -20.0D, 180.0F));

        for (int tick = 0; tick < 10; tick++) engine.tick(objects, online, List.of(), tick * 50L, 1);
        assertEquals(1.5F, stage.shown.get(looker).scale());
        assertNull(stage.shown.get(other));
        assertEquals(List.of(looker + " wave"), stage.gestures);

        assertTrue(engine.click("sign", looker, false));
        assertFalse(engine.click("sign", looker, true));
        engine.tick(objects, online, List.of(), 500L, 1);
        assertEquals("red", stage.shown.get(looker).glow());
        assertEquals(1.5F, stage.shown.get(looker).scale());

        online.put(looker, viewer(looker, world, 1.0D, 180.0F));
        for (int tick = 11; tick < 30; tick++) engine.tick(objects, online, List.of(), tick * 50L, 1);
        assertTrue(stage.shown.get(looker).plain());
        assertNull(stage.shown.get(other));
        assertEquals(1, stage.gestures.size());
    }

    @Test
    void idleOnlyWhileNobodyIsClose() throws Exception {
        World world = fake(World.class, Map.of());
        Fake stage = new Fake();
        stage.targets.put("sign", new Target(world, BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        List<DisplayObject> objects = List.of(object("- {trigger: IDLE, effect: SPIN, when: ALONE, range: 6}\n"));
        UUID watcher = UUID.randomUUID();
        UUID walker = UUID.randomUUID();
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(watcher, viewer(watcher, world, -20.0D, 0.0F));

        for (int tick = 0; tick < 10; tick++) engine.tick(objects, online, List.of(), 1000L + tick * 50L, 1);
        assertTrue(stage.shown.get(watcher).spin() > 0.0F);

        online.put(walker, viewer(walker, world, 2.0D, 0.0F));
        for (int tick = 10; tick < 30; tick++) engine.tick(objects, online, List.of(), 1000L + tick * 50L, 1);
        assertTrue(stage.shown.get(watcher).plain());
    }

    @Test
    void overlayRotatesScalesAndLiftsAroundTheOrigin() {
        float[] at = new Overlay(2.0F, 0.5F, 90.0F, null, null, 0).place(1.0F, 1.0F, 0.0F);
        assertEquals(0.0F, at[0], 1.0E-5F);
        assertEquals(2.5F, at[1], 1.0E-5F);
        assertEquals(-2.0F, at[2], 1.0E-5F);
        Overlay text = new Overlay(1.0F, 0.0F, 0.0F, null, List.of("a", "b", "c"), 0);
        assertEquals("b\nc", text.line(1, 2));
        assertEquals("", text.line(3, 5));
    }
}
