package dev.luis.asyncDisplay.life;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageFlipTest {

    private static final BoundingBox BOX = new BoundingBox(-0.5D, 0.0D, 4.5D, 0.5D, 2.0D, 5.5D);
    private static final LifeSettings SETTINGS = LifeSettings.read(new YamlConfiguration());
    private static final double RIGHT = 0.9D;
    private static final double LEFT = -0.9D;
    private static final double BAR = 0.9D;

    private static <T> T fake(Class<T> type, Map<String, Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> answers.get(method.getName());
                }));
    }

    private static final class Recorder implements Stage {
        private final Map<String, Target> targets = new HashMap<>();
        private final Object handle = new Object();
        private final List<Overlay> shown = new ArrayList<>();
        private final boolean flat;

        private Recorder(boolean flat) {
            this.flat = flat;
        }

        @Override
        public Target target(String name) {
            return targets.get(name);
        }

        @Override
        public Object handle(String name, UUID viewer) {
            return handle;
        }

        @Override
        public boolean turns(Object handle) {
            return !flat;
        }

        @Override
        public boolean flat(Object handle) {
            return flat;
        }

        @Override
        public void show(String name, UUID viewer, Overlay overlay) {
            shown.add(overlay);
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

    private record Setup(LifeEngine engine, Recorder stage, List<DisplayObject> objects, Map<UUID, Viewer> online,
                         UUID player) {
        void tick(long now) {
            engine.tick(objects, online, List.of(), now, 1);
        }

        void click(double across) {
            engine.click("board", player, true, 5.0D, across, BAR);
        }
    }

    private static Setup setup(String extra, boolean flat) throws Exception {
        World world = fake(World.class, Map.of());
        Recorder stage = new Recorder(flat);
        stage.targets.put("board", new Target(world, BOX, 48.0F));
        LifeEngine engine = new LifeEngine(SETTINGS, stage, (player, reaction, target) -> {
        });
        DisplayObject object = DisplayObject.parse("board", """
                type: HOLOGRAM
                position: {world: w, x: 0, y: 0, z: 5}
                page-bar: true
                pages:
                  - { text: [ "one" ], icon: "A", color: "#ff0000" }
                  - { text: [ "two" ], icon: "B", color: "#00ff00" }
                  - { text: [ "three" ], icon: "C", color: "#0000ff" }
                """ + extra);
        UUID uuid = UUID.randomUUID();
        Map<UUID, Viewer> online = new HashMap<>();
        Player player = fake(Player.class, Map.of("getUniqueId", uuid));
        online.put(uuid, new Viewer(player, new Location(world, 0.0D, 1.0D, -3.0D, 0.0F, 0.0F), false));
        Setup setup = new Setup(engine, stage, List.of(object), online, uuid);
        setup.tick(0L);
        return setup;
    }

    private static final String FLIP = "animation:\n  transition: { type: FLIP, duration-millis: 400 }\n";

    @Test
    void nextButtonFoldsTheOldPageLeftAndBringsTheNewOneFromTheRight() throws Exception {
        Setup setup = setup(FLIP, false);
        setup.click(RIGHT);
        setup.tick(100L);
        assertEquals(1, setup.stage().shown.size());
        Overlay out = setup.stage().shown.get(0);
        assertEquals(-90.0F, out.spin());
        assertEquals(4, out.ticks());
        assertTrue(out.text().get(0).equals("one"));

        setup.tick(150L);
        assertEquals(1, setup.stage().shown.size());

        setup.tick(350L);
        Overlay in = setup.stage().shown.get(1);
        assertEquals(90.0F, in.spin());
        assertEquals(0, in.ticks());
        assertEquals("two", in.text().get(0));

        setup.tick(400L);
        Overlay settle = setup.stage().shown.get(2);
        assertEquals(0.0F, settle.spin());
        assertEquals(4, settle.ticks());
        assertEquals("two", settle.text().get(0));
        setup.tick(900L);
        assertEquals(3, setup.stage().shown.size());
    }

    @Test
    void previousButtonTurnsTheOtherWayAndWrapsToTheLastPage() throws Exception {
        Setup setup = setup(FLIP, false);
        setup.click(LEFT);
        setup.tick(100L);
        assertEquals(90.0F, setup.stage().shown.get(0).spin());
        setup.tick(350L);
        Overlay in = setup.stage().shown.get(1);
        assertEquals(-90.0F, in.spin());
        assertEquals("three", in.text().get(0));
    }

    @Test
    void clickOutsideTheBarAndInTheDeadZoneDoesNothing() throws Exception {
        Setup setup = setup(FLIP, false);
        setup.engine().click("board", setup.player(), true, 5.0D, RIGHT, 0.2D);
        setup.click(0.0D);
        setup.click(Double.NaN);
        setup.tick(100L);
        setup.tick(500L);
        assertTrue(setup.stage().shown.isEmpty());
    }

    @Test
    void withoutFlipTheNewPageShowsAtOnce() throws Exception {
        Setup setup = setup("", false);
        setup.click(RIGHT);
        setup.tick(100L);
        assertEquals(1, setup.stage().shown.size());
        assertEquals(0.0F, setup.stage().shown.get(0).spin());
        assertEquals("two", setup.stage().shown.get(0).text().get(0));
    }

    @Test
    void bedrockSeesNumbersFromTheStartAndNeverFlips() throws Exception {
        Setup setup = setup(FLIP, true);
        for (long now = 50L; now <= 400L; now += 50L) setup.tick(now);
        assertFalse(setup.stage().shown.isEmpty());
        Overlay first = setup.stage().shown.get(0);
        assertTrue(first.text().get(first.text().size() - 1).contains("1"));
        assertFalse(first.text().get(first.text().size() - 1).contains("A"), first.text().toString());
        setup.click(RIGHT);
        setup.tick(500L);
        Overlay next = setup.stage().shown.get(setup.stage().shown.size() - 1);
        assertEquals(0.0F, next.spin());
        assertEquals("two", next.text().get(0));
    }
}
