package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.TransitionType;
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

class PageFlipTest {

    private static final BoundingBox BOX = new BoundingBox(-0.5D, 0.0D, 4.5D, 0.5D, 2.0D, 5.5D);
    private static final LifeSettings SETTINGS = LifeSettings.read(new YamlConfiguration());
    private static final int RIGHT = 1;
    private static final int LEFT = -1;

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

        void click(int sign) {
            engine.turn("board", player, sign);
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

    private static String transition(String type) {
        return "animation:\n  transition: { type: " + type + ", duration-millis: 400 }\n";
    }

    private static List<Overlay> run(Setup setup, long from, long to) {
        int before = setup.stage().shown.size();
        for (long now = from; now <= to; now += 50L) setup.tick(now);
        return new ArrayList<>(setup.stage().shown.subList(before, setup.stage().shown.size()));
    }

    @Test
    void nextButtonFoldsTheOldPageLeftAndBringsTheNewOneFromTheRight() throws Exception {
        Setup setup = setup(FLIP, false);
        setup.click(RIGHT);
        List<Overlay> shown = run(setup, 50L, 1000L);
        Overlay out = shown.get(0);
        assertEquals(TransitionType.FLIP, out.turn().type());
        assertEquals(RIGHT, out.turn().sign());
        assertTrue(out.turn().exit());
        assertEquals("one", out.text().get(0));
        Overlay swap = shown.stream().filter(overlay -> overlay.turn() != null && !overlay.turn().exit())
                .findFirst().orElseThrow();
        assertEquals(0.0F, swap.turn().factor());
        assertEquals(0, swap.ticks());
        assertEquals("two", swap.text().get(0));
        Overlay settle = shown.get(shown.size() - 1);
        assertNull(settle.turn());
        assertEquals("two", settle.text().get(0));
        assertTrue(shown.stream().filter(overlay -> overlay.turn() != null && overlay.turn().exit())
                .allMatch(overlay -> overlay.text().get(0).equals("one")));
        assertTrue(run(setup, 1050L, 1500L).isEmpty());
    }

    @Test
    void previousButtonTurnsTheOtherWayAndWrapsToTheLastPage() throws Exception {
        Setup setup = setup(FLIP, false);
        setup.click(LEFT);
        List<Overlay> shown = run(setup, 50L, 1000L);
        assertEquals(LEFT, shown.get(0).turn().sign());
        assertEquals("three", shown.get(shown.size() - 1).text().get(0));
    }

    @Test
    void everyFoldTypePlaysPerPlayerAndOtherTypesPlayAsFlip() throws Exception {
        for (TransitionType type : TransitionType.values()) {
            if (type == TransitionType.NONE) continue;
            Setup setup = setup(transition(type.name()), false);
            setup.click(RIGHT);
            List<Overlay> shown = run(setup, 50L, 1000L);
            TransitionType played = type.folds() ? type : TransitionType.FLIP;
            assertEquals(played, shown.get(0).turn().type(), type.name());
            assertEquals("two", shown.get(shown.size() - 1).text().get(0), type.name());
            assertNull(shown.get(shown.size() - 1).turn(), type.name());
        }
    }

    @Test
    void turningBackBeforeTheBoardIsClosedReopensTheSamePageWithoutShowingTheOther() throws Exception {
        Setup setup = setup(transition("ROLL"), false);
        setup.click(RIGHT);
        run(setup, 50L, 100L);
        setup.click(LEFT);
        List<Overlay> shown = run(setup, 150L, 1500L);
        assertTrue(shown.stream().noneMatch(overlay -> overlay.text() != null && overlay.text().get(0).equals("two")));
        assertNull(shown.get(shown.size() - 1).text());
        assertNull(shown.get(shown.size() - 1).turn());
        assertTrue(shown.stream().anyMatch(overlay -> overlay.turn() != null && !overlay.turn().exit()
                && overlay.text().get(0).equals("one")));
    }

    @Test
    void aTurnAskedWhileOpeningPlaysAfterTheFirstOneEnds() throws Exception {
        Setup setup = setup(transition("ZOOM"), false);
        setup.click(RIGHT);
        run(setup, 50L, 350L);
        setup.click(RIGHT);
        List<Overlay> shown = run(setup, 400L, 2000L);
        assertTrue(shown.stream().anyMatch(overlay -> overlay.turn() != null && overlay.turn().exit()
                && overlay.text().get(0).equals("two")));
        assertEquals("three", shown.get(shown.size() - 1).text().get(0));
        assertNull(shown.get(shown.size() - 1).turn());
    }

    @Test
    void clickOnTheBoardItselfDoesNothingWithABar() throws Exception {
        Setup setup = setup(FLIP, false);
        setup.engine().click("board", setup.player(), true, 5.0D);
        setup.engine().click("board", setup.player(), false, 5.0D);
        setup.click(0);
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
        assertNull(setup.stage().shown.get(0).turn());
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
        assertNull(next.turn());
        assertEquals("two", next.text().get(0));
    }
}
