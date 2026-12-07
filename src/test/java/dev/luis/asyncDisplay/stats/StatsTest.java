package dev.luis.asyncDisplay.stats;

import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.Location;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatsTest {

    private static final ZoneId ZONE = ZoneOffset.UTC;
    private static final StatsSettings ON = new StatsSettings(true, 10, 12.0D, 0.25D, 10, 60L, 10);

    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-07T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZONE;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }

        void days(int days) {
            now = now.plusSeconds(days * 86400L);
        }
    }

    private static ObjectStats stats(Path folder, MovingClock clock, StatsSettings settings) {
        return new ObjectStats(folder, () -> settings, clock, reason -> {
            throw new AssertionError(reason);
        });
    }

    private static DisplayObject object(String name, ObjectType type, String yaml) {
        return new DisplayObject(name, name, type, new Position("world", 0, 64, 0, 0, 0), yaml);
    }

    @Test
    void countsTodayWeekAndTotal(@TempDir Path folder) {
        MovingClock clock = new MovingClock();
        ObjectStats stats = stats(folder, clock, ON);
        UUID alex = UUID.randomUUID();
        UUID sam = UUID.randomUUID();
        stats.look("shop", alex);
        stats.look("shop", alex);
        stats.click("shop", sam);
        clock.days(1);
        stats.look("shop", sam);

        ObjectStats.Summary summary = stats.summary("shop");
        assertEquals(new ObjectStats.Numbers(1, 0, 1), summary.today());
        assertEquals(new ObjectStats.Numbers(3, 1, 2), summary.week());
        assertEquals(new ObjectStats.Numbers(3, 1, 2), summary.total());

        clock.days(7);
        summary = stats.summary("shop");
        assertEquals(new ObjectStats.Numbers(0, 0, 0), summary.week());
        assertEquals(new ObjectStats.Numbers(3, 1, 2), summary.total());
        assertEquals(new ObjectStats.Numbers(0, 0, 0), stats.summary("unknown").total());
    }

    @Test
    void savesAndLoadsAgain(@TempDir Path folder) throws Exception {
        MovingClock clock = new MovingClock();
        ObjectStats stats = stats(folder, clock, ON);
        UUID alex = UUID.randomUUID();
        stats.look("shop", alex);
        stats.click("shop", alex);
        clock.days(1);
        stats.look("shop", UUID.randomUUID());
        stats.look("welcome", alex);
        stats.flush();
        assertTrue(Files.exists(folder.resolve("total.yml")));
        assertTrue(Files.exists(folder.resolve("2026-12-07.yml")));
        assertTrue(Files.exists(folder.resolve("2026-12-08.yml")));

        ObjectStats again = stats(folder, clock, ON);
        again.load();
        assertEquals(stats.summary("shop"), again.summary("shop"));
        assertEquals(stats.summary("welcome"), again.summary("welcome"));
        again.look("shop", alex);
        assertEquals(2, again.summary("shop").week().players());
    }

    @Test
    void dropsDaysAfterKeepDays(@TempDir Path folder) throws Exception {
        MovingClock clock = new MovingClock();
        ObjectStats stats = stats(folder, clock, ON);
        stats.look("shop", UUID.randomUUID());
        stats.flush();
        Files.writeString(folder.resolve("notes.yml"), "keep: me");
        clock.days(10);
        stats.look("shop", UUID.randomUUID());
        stats.flush();
        assertFalse(Files.exists(folder.resolve("2026-12-07.yml")));
        assertTrue(Files.exists(folder.resolve("2026-12-17.yml")));
        assertTrue(Files.exists(folder.resolve("notes.yml")));
        assertEquals(2, stats.summary("shop").total().looks());
    }

    @Test
    void countsNothingWhenOff(@TempDir Path folder) {
        ObjectStats stats = stats(folder, new MovingClock(), new StatsSettings(false, 10, 12.0D, 0.25D, 10, 60L, 10));
        stats.look("shop", UUID.randomUUID());
        stats.flush();
        assertTrue(stats.summary("shop").total().empty());
        assertFalse(Files.exists(folder.resolve("total.yml")));
    }

    @Test
    void ranksByWeekThenTotal(@TempDir Path folder) {
        ObjectStats stats = stats(folder, new MovingClock(), ON);
        UUID player = UUID.randomUUID();
        for (int i = 0; i < 3; i++) stats.look("b", player);
        stats.look("a", player);
        stats.click("c", player);
        List<ObjectStats.Ranked> top = stats.top(List.of("a", "b", "c", "never"), 2);
        assertEquals(List.of("b", "a"), top.stream().map(ObjectStats.Ranked::name).toList());
    }

    @Test
    void estimatesPlayersInTotal() {
        Random seeded = new Random(3);
        for (int round = 0; round < 50; round++) {
            Uniques few = new Uniques();
            for (int i = 0; i < 40; i++) few.add(ObjectStats.hash(new UUID(seeded.nextLong(), seeded.nextLong())));
            assertTrue(Math.abs(few.estimate() - 40) <= 2, "estimate " + few.estimate());
        }

        Uniques many = new Uniques();
        Random random = new Random(7);
        for (int i = 0; i < 20000; i++) {
            long hash = ObjectStats.hash(new UUID(random.nextLong(), random.nextLong()));
            many.add(hash);
            many.add(hash);
        }
        assertTrue(Math.abs(many.estimate() - 20000) < 20000 * 0.08, "estimate " + many.estimate());
        assertEquals(many.estimate(), Uniques.decode(many.encode()).estimate());
        assertEquals(0, Uniques.decode("broken!").estimate());
    }

    @Test
    void packsPlayerHashes() {
        int[] players = {1, -5, Integer.MAX_VALUE};
        assertArrayEquals(players, ObjectStats.unpack(ObjectStats.pack(List.of(1, -5, Integer.MAX_VALUE))));
        assertEquals(0, ObjectStats.unpack("%%").length);
    }

    @Test
    void attachedHologramCountsForItsNpc() {
        DisplayObject npc = object("npc_shop", ObjectType.NPC, "name: Trader");
        DisplayObject label = object("label", ObjectType.HOLOGRAM, "attach: {to: npc_shop}\ntext: [Hi]");
        DisplayObject second = object("second", ObjectType.HOLOGRAM, "attach: {to: label}\ntext: [Hi]");
        DisplayObject loose = object("loose", ObjectType.HOLOGRAM, "attach: {to: npc_shop, link: false}\ntext: [Hi]");
        DisplayObject a = object("a", ObjectType.HOLOGRAM, "attach: {to: b}");
        DisplayObject b = object("b", ObjectType.HOLOGRAM, "attach: {to: a}");
        Map<String, DisplayObject> all = Map.of("npc_shop", npc, "label", label, "second", second, "loose", loose,
                "a", a, "b", b);
        Function<String, DisplayObject> lookup = all::get;
        assertEquals("npc_shop", ObjectStats.root(label, lookup));
        assertEquals("npc_shop", ObjectStats.root(second, lookup));
        assertEquals("loose", ObjectStats.root(loose, lookup));
        assertEquals("npc_shop", ObjectStats.root(npc, lookup));
        assertEquals("b", ObjectStats.root(a, lookup));
    }

    @Test
    void aimsAtTheNearestObjectAndHoldsIt() {
        List<LookCounter.Part> parts = new ArrayList<>();
        parts.add(new LookCounter.Part("far", new Target(null, new BoundingBox(-0.5, 0, 9.5, 0.5, 2, 10.5), 64)));
        parts.add(new LookCounter.Part("near", new Target(null, new BoundingBox(-0.5, 0, 4.5, 0.5, 2, 5.5), 64)));
        Location eye = new Location(null, 0, 1, 0, 0, 0);
        assertEquals("near", LookCounter.aimed(parts, eye, null, 12.0D, 0.25D));
        assertEquals("far", LookCounter.aimed(parts.subList(0, 1), eye, null, 12.0D, 0.25D));
        assertNull(LookCounter.aimed(parts, eye, null, 3.0D, 0.25D));

        Location edge = new Location(null, 0.6, 1, 0, 0, 0);
        assertNull(LookCounter.aimed(parts, edge, null, 12.0D, 0.25D));
        assertEquals("near", LookCounter.aimed(parts, edge, "near", 12.0D, 0.25D));
        assertNull(LookCounter.aimed(parts, new Location(null, 0, 1, 0, 180, 0), null, 12.0D, 0.25D));
    }
}
