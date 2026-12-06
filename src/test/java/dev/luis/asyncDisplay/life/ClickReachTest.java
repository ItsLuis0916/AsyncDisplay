package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.interact.ClickGate;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.store.YamlPaths;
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

    private static final class Fake implements Stage {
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
