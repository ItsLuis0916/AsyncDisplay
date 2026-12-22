package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.interact.ClickGate;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.store.YamlPaths;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClickReachTest {

    private static final BoundingBox BOX = new BoundingBox(-0.5D, 0.0D, 4.5D, 0.5D, 2.0D, 5.5D);
    private static final LifeSettings SETTINGS = LifeSettings.read(new YamlConfiguration());

    private static <T> T fake(Class<T> type, Map<String, Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> answers.get(method.getName());
                }));
    }

    private static class Fake implements Stage {
        private final Map<String, Target> targets = new HashMap<>();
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
        }

        @Override
        public void gesture(String name, UUID viewer, String emote) {
        }

        @Override
        public void animate(String name, UUID viewer, String clip) {
        }

        @Override
        public void flush() {
        }
    }

    private record Setup(World world, LifeEngine engine, List<String> played, List<DisplayObject> objects,
                         Map<UUID, Viewer> online, UUID player) {
        void tick(long now) {
            engine.tick(objects, online, List.of(), now, 1);
        }
    }

    private static Setup setup(String reactions) throws Exception {
        World world = fake(World.class, Map.of());
        Fake stage = new Fake();
        stage.targets.put("sign", new Target(world, BOX, 48.0F));
        List<String> played = new ArrayList<>();
        LifeEngine engine = new LifeEngine(SETTINGS, stage,
                (player, reaction, target) -> played.add(reaction.effect().name()));
        DisplayObject object = DisplayObject.parse("sign",
                "type: HOLOGRAM\nposition: {world: w, x: 0, y: 0, z: 5}\nreactions:\n" + reactions);
        UUID uuid = UUID.randomUUID();
        Map<UUID, Viewer> online = new HashMap<>();
        Player player = fake(Player.class, Map.of("getUniqueId", uuid));
        online.put(uuid, new Viewer(player, new Location(world, 0.0D, 1.0D, -3.0D, 0.0F, 0.0F), false));
        Setup setup = new Setup(world, engine, played, List.of(object), online, uuid);
        setup.tick(0L);
        return setup;
    }

    private static final String MESSAGE_AND_SOUND = """
            - {trigger: LEFT_CLICK, effect: MESSAGE, value: hi, cooldown-millis: 3000}
            - {trigger: LEFT_CLICK, effect: SOUND, value: minecraft:entity.experience_orb.pickup, cooldown-millis: 3000}
            """;

    private static LifeEngine hologram(String body) throws Exception {
        Fake stage = new Fake();
        stage.targets.put("sign", new Target(fake(World.class, Map.of()), BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        engine.tick(List.of(DisplayObject.parse("sign",
                "type: HOLOGRAM\nposition: {world: w, x: 0, y: 0, z: 5}\n" + body)), Map.of(), List.of(), 0L, 1);
        return engine;
    }

    @Test
    void aBoardWithOnePageAndNothingToDoIsNotClickable() throws Exception {
        for (String body : List.of("pages:\n- [one]\n", "page-bar: true\npages:\n- [one]\n")) {
            LifeEngine engine = hologram(body);
            assertFalse(engine.clicks("sign"), body);
            assertEquals(0.0D, engine.swingReach("sign"), body);
            assertFalse(engine.click("sign", UUID.randomUUID(), false), body);
            assertEquals(0.0D, engine.reach(false), body);
        }
        assertTrue(hologram("pages:\n- [one]\n- [two]\n").clicks("sign"));
        assertTrue(hologram("pages:\n- {text: [one], profile: {1: Steve}}\n").clicks("sign"));
    }

    @Test
    void sightRayReportsTheDistanceToTheBox() {
        assertEquals(4.5D, Sight.hit(0.0D, 1.0D, 0.0D, 0.0F, 0.0F, BOX, 0.0D, 12.0D), 1.0E-9D);
        assertTrue(Double.isNaN(Sight.hit(0.0D, 1.0D, 0.0D, 0.0F, 0.0F, BOX, 0.0D, 4.0D)));
        assertTrue(Double.isNaN(Sight.hit(0.0D, 1.0D, 0.0D, 180.0F, 0.0F, BOX, 0.0D, 12.0D)));
        assertEquals(0.0D, Sight.hit(0.0D, 1.0D, 5.0D, 0.0F, 0.0F, BOX, 0.0D, 12.0D), 1.0E-9D);
    }

    @Test
    void clickRangeDefaultsToTheConfigAndCanBeOverridden() {
        assertEquals(12.0D, SETTINGS.clickRange());
        Reaction plain = Reaction.read(Map.of("trigger", "LEFT_CLICK", "effect", "SOUND", "value", "x"), SETTINGS);
        Reaction own = Reaction.read(Map.of("trigger", "RIGHT_CLICK", "effect", "SOUND", "value", "x", "range", 5),
                SETTINGS);
        assertEquals(12.0D, plain.range());
        assertEquals(5.0D, own.range());
        YamlConfiguration config = new YamlConfiguration();
        config.set("life.click.range", 20.0D);
        assertEquals(20.0D, LifeSettings.read(config).clickRange());
    }

    @Test
    void aimHitsFromEightBlocksAndRunsMessageAndSoundOnce() throws Exception {
        Setup setup = setup(MESSAGE_AND_SOUND);
        assertEquals(12.0D, setup.engine().reach(true));
        assertEquals(0.0D, setup.engine().reach(false));

        LifeEngine.Aim aim = setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, true, 12.0D);
        assertNotNull(aim);
        assertEquals("sign", aim.name());
        assertEquals(7.5D, aim.distance(), 1.0E-9D);
        assertNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, false, 12.0D));

        assertTrue(setup.engine().click(aim.name(), setup.player(), true, aim.distance()));
        setup.tick(100L);
        assertEquals(List.of("MESSAGE", "SOUND"), setup.played());

        assertTrue(setup.engine().click("sign", setup.player(), true, aim.distance()));
        setup.tick(200L);
        assertEquals(2, setup.played().size());

        assertTrue(setup.engine().click("sign", setup.player(), true, aim.distance()));
        setup.tick(3200L);
        assertEquals(List.of("MESSAGE", "SOUND", "MESSAGE", "SOUND"), setup.played());
    }

    @Test
    void aimMissesWhenLookingAwayBlockedOrTooFar() throws Exception {
        Setup setup = setup(MESSAGE_AND_SOUND);
        assertNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 180.0F, 0.0F, true, 12.0D));
        assertNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, true, 5.0D));
        assertNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -10.0D, 0.0F, 0.0F, true, 30.0D));
        assertNull(setup.engine().aim(fake(World.class, Map.of()), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, true, 12.0D));
        assertNotNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, true, 7.6D));
    }

    @Test
    void oneAimPassAnswersLikeLeftOrRight() throws Exception {
        Setup setup = setup(MESSAGE_AND_SOUND);
        World world = setup.world();
        double[][] eyes = {{0.0D, 1.0D, -3.0D, 0.0F, 12.0D}, {0.0D, 1.0D, -3.0D, 180.0F, 12.0D},
                {0.0D, 1.0D, -3.0D, 0.0F, 5.0D}, {0.0D, 1.0D, -10.0D, 0.0F, 30.0D}, {0.0D, 1.0D, -3.0D, 0.0F, 7.6D},
                {0.3D, 1.5D, -2.0D, 10.0F, 12.0D}, {2.0D, 1.0D, 5.0D, 90.0F, 12.0D}};
        for (double[] eye : eyes) {
            boolean both = setup.engine().aim(world, eye[0], eye[1], eye[2], (float) eye[3], 0.0F, true, eye[4]) != null
                    || setup.engine().aim(world, eye[0], eye[1], eye[2], (float) eye[3], 0.0F, false, eye[4]) != null;
            assertEquals(both, setup.engine().aimsAny(world, eye[0], eye[1], eye[2], (float) eye[3], 0.0F, eye[4]));
        }
        assertFalse(setup.engine().aimsAny(fake(World.class, Map.of()), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, 12.0D));
    }

    @Test
    void aSmallConeAroundTheLookLiftsTheReachBeforeTheRayHits() throws Exception {
        Setup setup = setup(MESSAGE_AND_SOUND);
        double cone = Math.cos(Math.toRadians(30.0D));
        assertTrue(setup.engine().facing(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, cone, 8.0D));
        assertTrue(setup.engine().facing(setup.world(), 0.0D, 1.0D, -3.0D, 20.0F, 0.0F, cone, 8.0D));
        assertFalse(setup.engine().facing(setup.world(), 0.0D, 1.0D, -3.0D, 60.0F, 0.0F, cone, 8.0D));
        assertFalse(setup.engine().facing(setup.world(), 0.0D, 1.0D, -3.0D, 180.0F, 0.0F, cone, 8.0D));
        assertFalse(setup.engine().facing(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, cone, 7.0D));
        assertFalse(setup.engine().facing(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, 2.0D, 8.0D));
        assertFalse(setup.engine().facing(fake(World.class, Map.of()), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, cone, 8.0D));
        Setup quiet = setup("- {trigger: LOOK, effect: GLOW, color: '#00BFFC'}\n");
        assertFalse(quiet.engine().facing(quiet.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, cone, 8.0D));
    }

    @Test
    void eachReactionKeepsItsOwnRange() throws Exception {
        Setup setup = setup("""
                - {trigger: LEFT_CLICK, effect: MESSAGE, value: hi}
                - {trigger: LEFT_CLICK, effect: SOUND, value: minecraft:block.note_block.hat, range: 4}
                """);
        assertTrue(setup.engine().click("sign", setup.player(), true, 7.5D));
        setup.tick(100L);
        assertEquals(List.of("MESSAGE"), setup.played());
        assertTrue(setup.engine().click("sign", setup.player(), true, 0.0D));
        setup.tick(5000L);
        assertEquals(List.of("MESSAGE", "MESSAGE", "SOUND"), setup.played());
        assertFalse(setup.engine().click("sign", setup.player(), false, 0.0D));
    }

    @Test
    void entityHitAndAirSwingOnTheSameClickRunOnce() throws Exception {
        Setup setup = setup(MESSAGE_AND_SOUND);
        assertTrue(setup.engine().click("sign", setup.player(), true));
        assertTrue(setup.engine().click("sign", setup.player(), true, 2.0D));
        setup.tick(100L);
        assertEquals(List.of("MESSAGE", "SOUND"), setup.played());

        ClickGate gate = new ClickGate(() -> 100L);
        UUID player = UUID.randomUUID();
        assertFalse(gate.recent(player, true));
        gate.mark(player, true);
        assertTrue(gate.recent(player, true));
        assertFalse(gate.recent(player, false));
        gate.forget(player);
        assertFalse(gate.recent(player, true));
    }

    @Test
    void aimTargetsFollowObjectsThatComeAndGo() throws Exception {
        Setup setup = setup(MESSAGE_AND_SOUND);
        assertNotNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, true, 12.0D));
        setup.engine().tick(List.of(), setup.online(), List.of(), 300L, 1);
        assertNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, true, 12.0D));
        assertEquals(0.0D, setup.engine().reach(true));
        setup.tick(400L);
        assertNotNull(setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, true, 12.0D));
    }

    @Test
    void clickTriggerRunsOnLeftAndRightWithOneCooldown() throws Exception {
        Setup setup = setup("- {trigger: CLICK, effect: MESSAGE, value: hi, cooldown-millis: 1000}\n");
        assertTrue(setup.engine().click("sign", setup.player(), true));
        setup.tick(100L);
        assertEquals(List.of("MESSAGE"), setup.played());
        assertTrue(setup.engine().click("sign", setup.player(), false));
        setup.tick(200L);
        assertEquals(1, setup.played().size());
        assertTrue(setup.engine().click("sign", setup.player(), false));
        setup.tick(1200L);
        assertEquals(2, setup.played().size());
        assertTrue(setup.engine().click("sign", setup.player(), true));
        setup.tick(1300L);
        assertEquals(2, setup.played().size());
        assertTrue(setup.engine().click("sign", setup.player(), true));
        setup.tick(2300L);
        assertEquals(List.of("MESSAGE", "MESSAGE", "MESSAGE"), setup.played());
    }

    @Test
    void clickAndLeftClickBothRunOncePerClick() throws Exception {
        Setup setup = setup("""
                - {trigger: CLICK, effect: MESSAGE, value: hi}
                - {trigger: LEFT_CLICK, effect: SOUND, value: minecraft:block.note_block.hat}
                """);
        assertTrue(setup.engine().click("sign", setup.player(), true));
        assertTrue(setup.engine().click("sign", setup.player(), true, 2.0D));
        setup.tick(100L);
        assertEquals(List.of("MESSAGE", "SOUND"), setup.played());
        assertTrue(setup.engine().click("sign", setup.player(), false));
        setup.tick(5000L);
        assertEquals(List.of("MESSAGE", "SOUND", "MESSAGE"), setup.played());
    }

    @Test
    void clickTriggerAimsFromEightBlocksWithBothButtons() throws Exception {
        Setup setup = setup("- {trigger: CLICK, effect: MESSAGE, value: hi}\n");
        assertEquals(12.0D, setup.engine().reach(true));
        assertEquals(12.0D, setup.engine().reach(false));
        for (boolean left : new boolean[]{true, false}) {
            LifeEngine.Aim aim = setup.engine().aim(setup.world(), 0.0D, 1.0D, -3.0D, 0.0F, 0.0F, left, 12.0D);
            assertNotNull(aim);
            assertEquals(7.5D, aim.distance(), 1.0E-9D);
        }
        assertTrue(setup.engine().click("sign", setup.player(), false, 7.5D));
        setup.tick(100L);
        assertEquals(List.of("MESSAGE"), setup.played());
    }

    @Test
    void anyClickIsReadAsClick() throws Exception {
        assertEquals(Trigger.CLICK, Trigger.parse("any-click"));
        assertEquals(Trigger.CLICK, Trigger.parse("CLICK"));
        assertNull(Trigger.parse("double_click"));
        Reaction reaction = Reaction.read(Map.of("trigger", "ANY_CLICK", "effect", "MESSAGE", "value", "x"), SETTINGS);
        assertEquals(Trigger.CLICK, reaction.trigger());
        assertEquals(12.0D, reaction.range());
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("reactions:\n- {trigger: ANY_CLICK, effect: SOUND, value: x}\n");
        assertTrue(Reaction.clicks(config));
        assertTrue(Trigger.CLICK.clicks(true) && Trigger.CLICK.clicks(false));
        assertFalse(Trigger.LEFT_CLICK.clicks(false) || Trigger.RIGHT_CLICK.clicks(true));
    }

    @Test
    void hexGlowIsExactOnDisplaysAndNearestForTeams() {
        assertEquals(0x00BFFC, GlowColors.exact("#00BFFC").value());
        assertEquals(0x00BFFC, GlowColors.exact("#00bffc").value());
        assertEquals(NamedTextColor.AQUA, GlowColors.exact("aqua"));
        assertEquals(NamedTextColor.nearestTo(TextColor.color(0x00BFFC)), GlowColors.nearest("#00BFFC"));
        assertEquals(NamedTextColor.RED, GlowColors.nearest("red"));
        assertNull(GlowColors.exact("#00BFF"));
        assertNull(GlowColors.exact("blurple"));
        assertNull(GlowColors.nearest(null));
    }

    @Test
    void hexGlowShowsWhileLookingAndGoesAway() throws Exception {
        World world = fake(World.class, Map.of());
        Map<UUID, Overlay> shown = new HashMap<>();
        Fake stage = new Fake() {
            @Override
            public void show(String name, UUID viewer, Overlay overlay) {
                shown.put(viewer, overlay);
            }
        };
        stage.targets.put("sign", new Target(world, BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        List<DisplayObject> objects = List.of(DisplayObject.parse("sign",
                "type: NPC\nposition: {world: w, x: 0, y: 0, z: 5}\nreactions:\n"
                        + "- {trigger: LOOK, effect: GLOW, color: '#00BFFC'}\n"));
        UUID uuid = UUID.randomUUID();
        Player player = fake(Player.class, Map.of("getUniqueId", uuid));
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(uuid, new Viewer(player, new Location(world, 0.0D, 1.0D, 1.0D, 0.0F, 0.0F), false));
        for (int tick = 0; tick < 10; tick++) engine.tick(objects, online, List.of(), tick * 50L, 1);
        assertEquals("#00bffc", shown.get(uuid).glow());
        assertEquals(0x00BFFC, GlowColors.exact(shown.get(uuid).glow()).value());
        online.put(uuid, new Viewer(player, new Location(world, 0.0D, 1.0D, 1.0D, 180.0F, 0.0F), false));
        for (int tick = 10; tick < 40; tick++) engine.tick(objects, online, List.of(), tick * 50L, 1);
        assertNull(shown.get(uuid).glow());
        online.put(uuid, new Viewer(player, new Location(world, 0.0D, 1.0D, 1.0D, 0.0F, 0.0F), false));
        for (int tick = 40; tick < 50; tick++) engine.tick(objects, online, List.of(), tick * 50L, 1);
        assertEquals("#00bffc", shown.get(uuid).glow());
    }

    @Test
    void glowColourCheckAcceptsNamesAndHex() throws Exception {
        YamlConfiguration schema = new YamlConfiguration();
        try (java.io.Reader reader = new java.io.InputStreamReader(
                ClickReachTest.class.getResourceAsStream("/schema.yml"), java.nio.charset.StandardCharsets.UTF_8)) {
            schema.load(reader);
        }
        ValueCheck check = new ValueCheck(schema, null, raw -> true, raw -> true, raw -> true);
        YamlConfiguration before = new YamlConfiguration();
        for (String good : List.of("#00BFFC", "aqua")) {
            YamlConfiguration after = new YamlConfiguration();
            after.loadFromString("reactions:\n- {trigger: CLICK, effect: GLOW, color: '" + good + "'}\n");
            assertNull(check.check(before, after), good);
        }
        for (String bad : List.of("#00BFF", "blurple")) {
            YamlConfiguration after = new YamlConfiguration();
            after.loadFromString("reactions:\n- {trigger: LOOK, effect: GLOW, color: '" + bad + "'}\n");
            assertEquals("invalid.glow", check.check(before, after).message(), bad);
        }
    }

    @Test
    void rightClickCountsUpToItsRangeNotBeyond() throws Exception {
        Setup setup = setup("""
                - {trigger: CLICK, effect: MESSAGE, value: hi, range: 6}
                - {trigger: RIGHT_CLICK, effect: SOUND, value: x, range: 6}
                """);
        assertTrue(setup.engine().click("sign", setup.player(), false, 5.5D));
        setup.tick(100L);
        assertEquals(List.of("MESSAGE", "SOUND"), setup.played());
        assertFalse(setup.engine().click("sign", setup.player(), false, 8.0D));
        setup.tick(5000L);
        assertEquals(2, setup.played().size());
        assertTrue(setup.engine().click("sign", setup.player(), true, 5.5D));
        setup.tick(9000L);
        assertEquals(List.of("MESSAGE", "SOUND", "MESSAGE"), setup.played());
        assertEquals(0.0D, setup.engine().distance("other", setup.world(), 0.0D, 1.0D, 0.0D));
        assertEquals(4.5D, setup.engine().distance("sign", setup.world(), 0.0D, 1.0D, 0.0D), 1.0E-9D);
    }

    @Test
    void lookNeedsTheSameReachAndClearSightAsAClick() throws Exception {
        World world = fake(World.class, Map.of());
        Map<UUID, Overlay> shown = new HashMap<>();
        Fake stage = new Fake() {
            @Override
            public void show(String name, UUID viewer, Overlay overlay) {
                shown.put(viewer, overlay);
            }
        };
        stage.targets.put("sign", new Target(world, BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        List<DisplayObject> objects = List.of(DisplayObject.parse("sign",
                "type: NPC\nposition: {world: w, x: 0, y: 0, z: 5}\nreactions:\n"
                        + "- {trigger: LOOK, effect: POP, scale: 1.5, range: 6}\n"));
        UUID uuid = UUID.randomUUID();
        Player player = fake(Player.class, Map.of("getUniqueId", uuid));
        Map<UUID, Viewer> online = new HashMap<>();
        long[] now = {0L};
        java.util.function.BiConsumer<Double, Double> at = (z, sight) -> {
            online.put(uuid, new Viewer(player, new Location(world, 0.0D, 1.0D, z, 0.0F, 0.0F), false, sight));
            for (int tick = 0; tick < 30; tick++) engine.tick(objects, online, List.of(), now[0] += 50L, 1);
        };
        at.accept(-0.5D, Double.MAX_VALUE);
        assertEquals(6.0D, engine.lookReach());
        assertEquals(1.5F, shown.get(uuid).scale());
        at.accept(-3.5D, Double.MAX_VALUE);
        assertTrue(shown.get(uuid).plain());
        at.accept(-0.5D, Double.MAX_VALUE);
        assertEquals(1.5F, shown.get(uuid).scale());
        at.accept(-0.5D, 3.0D);
        assertTrue(shown.get(uuid).plain());
        at.accept(-0.5D, Double.MAX_VALUE);
        assertEquals(1.5F, shown.get(uuid).scale());
    }

    @Test
    void aPageTypesItsTextAfterTheSwitch() throws Exception {
        World world = fake(World.class, Map.of());
        Map<UUID, Overlay> shown = new HashMap<>();
        Fake stage = new Fake() {
            @Override
            public void show(String name, UUID viewer, Overlay overlay) {
                shown.put(viewer, overlay);
            }
        };
        stage.targets.put("sign", new Target(world, BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        List<DisplayObject> objects = List.of(DisplayObject.parse("sign",
                """
                type: HOLOGRAM
                position: {world: w, x: 0, y: 0, z: 5}
                animation: {text-effect: {type: TYPEWRITER, step-millis: 100}}
                pages:
                - [one]
                - ['<white>second page']
                page-every-seconds: 2
                """));
        UUID uuid = UUID.randomUUID();
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(uuid, new Viewer(fake(Player.class, Map.of("getUniqueId", uuid)),
                new Location(world, 0.0D, 1.0D, 1.0D, 0.0F, 0.0F), false));
        List<String> rows = new ArrayList<>();
        for (long now = 100L; now <= 3_900L; now += 50L) {
            engine.tick(objects, online, List.of(), now, 1);
            Overlay overlay = shown.get(uuid);
            if (overlay != null && overlay.text() != null) rows.add(TextFormat.plain(overlay.text().getFirst()));
        }
        int typing = -1;
        for (int i = 0; i < rows.size() && typing < 0; i++) {
            if (rows.get(i).startsWith("se") && !rows.get(i).startsWith("second page")) typing = i;
        }
        assertTrue(typing >= 0, rows.toString());
        assertTrue(rows.subList(typing, rows.size()).contains("second page"), rows.toString());
    }

    @Test
    void pagesTurnPerPlayerOnClickAndByTime() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("""
                pages:
                - [one, '{page}/{pages}']
                - {text: [two]}
                - three
                page-every-seconds: 2
                """);
        Pages pages = Pages.read(config);
        assertEquals(3, pages.size());
        assertEquals(List.of("one", "1/3"), pages.page(0));
        assertEquals(List.of("two"), pages.page(1));
        assertEquals(List.of("three"), pages.page(2));
        assertEquals(0, pages.next(2));
        assertEquals(2000L, pages.everyMillis());
        assertNull(Pages.read(new YamlConfiguration()));

        World world = fake(World.class, Map.of());
        Map<UUID, Overlay> shown = new HashMap<>();
        Fake stage = new Fake() {
            @Override
            public void show(String name, UUID viewer, Overlay overlay) {
                shown.put(viewer, overlay);
            }
        };
        stage.targets.put("sign", new Target(world, BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        List<DisplayObject> objects = List.of(DisplayObject.parse("sign",
                """
                type: HOLOGRAM
                position: {world: w, x: 0, y: 0, z: 5}
                pages:
                - [one]
                - [two]
                - [three]
                page-every-seconds: 10
                """));
        UUID uuid = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(uuid, new Viewer(fake(Player.class, Map.of("getUniqueId", uuid)),
                new Location(world, 0.0D, 1.0D, 1.0D, 0.0F, 0.0F), false));
        online.put(other, new Viewer(fake(Player.class, Map.of("getUniqueId", other)),
                new Location(world, 0.0D, 1.0D, 0.5D, 0.0F, 0.0F), false));
        engine.tick(objects, online, List.of(), 100L, 1);
        assertTrue(engine.clicks("sign"));
        assertTrue(engine.click("sign", uuid, false, 4.0D));
        engine.tick(objects, online, List.of(), 200L, 1);
        assertEquals(List.of("two"), shown.get(uuid).text());
        assertTrue(shown.get(other) == null || shown.get(other).plain());
        assertTrue(engine.click("sign", uuid, true, 4.0D));
        engine.tick(objects, online, List.of(), 300L, 1);
        assertEquals(List.of("three"), shown.get(uuid).text());
        engine.tick(objects, online, List.of(), 10400L, 1);
        assertTrue(shown.get(uuid).plain());
        assertEquals(List.of("two"), shown.get(other).text());
    }

    @Test
    void messageListAndOldStringBothWork() {
        List<String> rows = new ArrayList<>(List.of("<b>Hi</b>", "", "<white>%player%"));
        Reaction list = Reaction.read(Map.of("trigger", "LEFT_CLICK", "effect", "MESSAGE", "value", rows), SETTINGS);
        assertEquals("<b>Hi</b><newline> <newline><white>%player%", list.value());
        Reaction old = Reaction.read(Map.of("trigger", "LEFT_CLICK", "effect", "MESSAGE",
                "value", "<b>Hi</b><newline> <newline><white>%player%"), SETTINGS);
        assertEquals(list.value(), old.value());
        assertEquals("", Reaction.value(null));
        assertEquals("", Reaction.value(List.of()));
    }

    @Test
    void displaySetEditsSingleMessageRows() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("""
                reactions:
                - {trigger: LEFT_CLICK, effect: MESSAGE, value: [a, b]}
                - {trigger: LEFT_CLICK, effect: MESSAGE, value: one}
                """);
        assertTrue(YamlPaths.set(config, "reactions.0.value.1", "B"));
        assertTrue(YamlPaths.set(config, "reactions.0.value.2", ""));
        assertEquals(List.of("a", "B", ""), YamlPaths.get(config, "reactions.0.value"));
        assertTrue(YamlPaths.set(config, "reactions.0.value.0", null));
        assertEquals(List.of("B", ""), YamlPaths.get(config, "reactions.0.value"));
        assertTrue(YamlPaths.set(config, "reactions.1.value.1", "two"));
        assertEquals(List.of("one", "two"), YamlPaths.get(config, "reactions.1.value"));

        YamlConfiguration reloaded = new YamlConfiguration();
        reloaded.loadFromString(config.saveToString());
        Reaction reaction = Reaction.read(reloaded.getMapList(Reaction.KEY).get(0), SETTINGS);
        assertEquals("B<newline> ", reaction.value());
        assertEquals("LEFT_CLICK", String.valueOf(YamlPaths.get(reloaded, "reactions.0.trigger")));
    }

    @Test
    void ambientSoundsCannotStarveReactionSounds() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("sounds.min-gap-millis", 60);
        config.set("sounds.max-per-second", 2);
        Sounds sounds = Sounds.testing(config.getConfigurationSection("sounds"));
        UUID player = UUID.randomUUID();
        assertTrue(sounds.gate().allow(player, 0L));
        assertTrue(sounds.gate().allow(player, 100L));
        assertFalse(sounds.gate().allow(player, 200L));
        assertTrue(sounds.reactionGate().allow(player, 200L));
        assertTrue(sounds.reactionGate().allow(player, 200L));
        sounds.forget(player);
        assertTrue(sounds.gate().allow(player, 300L));
    }
}
