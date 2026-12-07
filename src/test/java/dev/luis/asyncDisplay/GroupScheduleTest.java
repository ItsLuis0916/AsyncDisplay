package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.GroupSchedule;
import dev.luis.asyncDisplay.object.GroupVisibility;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupScheduleTest {

    private static final class SetClock extends Clock {
        private Instant now;

        private SetClock(String at) {
            set(at);
        }

        void set(String at) {
            now = LocalDateTime.parse(at).toInstant(ZoneOffset.UTC);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static LocalDateTime at(String text) {
        return LocalDateTime.parse(text);
    }

    @Test
    void parsesDateRanges() {
        assertArrayEquals(new LocalDate[]{LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 26)},
                GroupSchedule.parseDates("01.12.-26.12.", 2026));
        assertArrayEquals(new LocalDate[]{LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 6)},
                GroupSchedule.parseDates(" 20.12. - 6.1 ", 2026));
        assertArrayEquals(new LocalDate[]{LocalDate.of(2027, 2, 3), LocalDate.of(2027, 2, 3)},
                GroupSchedule.parseDates("3.2.2027", 2026));
        assertNull(GroupSchedule.parseDates("31.02.-01.03.", 2026));
        assertNull(GroupSchedule.parseDates("05.01.2027-01.01.2027", 2026));
        assertNull(GroupSchedule.parseDates("christmas", 2026));
        assertTrue(GroupSchedule.hasYear("01.12.2026-02.12.2026"));
        assertFalse(GroupSchedule.hasYear("01.12.-26.12."));
    }

    @Test
    void parsesTimesAndDays() {
        assertArrayEquals(new LocalTime[]{LocalTime.of(18, 0), LocalTime.MIDNIGHT}, GroupSchedule.parseTimes("18-24"));
        assertArrayEquals(new LocalTime[]{LocalTime.of(8, 30), LocalTime.of(22, 0)},
                GroupSchedule.parseTimes("8:30 - 22:00"));
        assertNull(GroupSchedule.parseTimes("25:00-26:00"));
        assertNull(GroupSchedule.parseTimes("evening"));
        assertEquals(Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), GroupSchedule.parseDays(List.of("sat", "Su")));
        assertEquals(Set.of(), GroupSchedule.parseDays(List.of("all", "x")));
    }

    @Test
    void matchesEveryConditionThatIsSet() {
        GroupSchedule christmas = GroupSchedule.NONE.dates(GroupSchedule.parseDates("01.12.-26.12.", 2026), true);
        assertTrue(christmas.matches(at("2031-12-24T03:00")));
        assertFalse(christmas.matches(at("2031-12-27T03:00")));

        GroupSchedule winter = GroupSchedule.NONE.dates(GroupSchedule.parseDates("20.12.-06.01.", 2026), true);
        assertTrue(winter.matches(at("2030-01-03T12:00")));
        assertTrue(winter.matches(at("2030-12-31T12:00")));
        assertFalse(winter.matches(at("2030-01-07T12:00")));

        GroupSchedule once = GroupSchedule.NONE.dates(GroupSchedule.parseDates("20.12.-06.01.", 2026), false);
        assertTrue(once.matches(at("2027-01-03T12:00")));
        assertFalse(once.matches(at("2028-01-03T12:00")));

        GroupSchedule evenings = GroupSchedule.NONE.days(Set.of(DayOfWeek.MONDAY))
                .times(GroupSchedule.parseTimes("22:00-02:00"));
        assertTrue(evenings.matches(at("2026-12-07T23:30")));
        assertTrue(evenings.matches(at("2026-12-07T01:00")));
        assertFalse(evenings.matches(at("2026-12-07T02:00")));
        assertFalse(evenings.matches(at("2026-12-08T23:30")));
        assertTrue(GroupSchedule.NONE.empty());
    }

    @Test
    void writesAndReadsTheSameSchedule() {
        GroupSchedule schedule = GroupSchedule.NONE.dates(GroupSchedule.parseDates("01.12.-26.12.", 2026), true)
                .days(Set.of(DayOfWeek.FRIDAY, DayOfWeek.MONDAY)).times(GroupSchedule.parseTimes("18:00-23:00"));
        YamlConfiguration yaml = new YamlConfiguration();
        schedule.write(yaml.createSection("schedule"));
        assertEquals("01.12.-26.12.", yaml.getString("schedule.dates"));
        assertEquals(List.of("MONDAY", "FRIDAY"), yaml.getStringList("schedule.days"));
        assertEquals("18:00-23:00", yaml.getString("schedule.time"));
        GroupSchedule read = GroupSchedule.read(yaml.getConfigurationSection("schedule"));
        assertEquals(schedule.datesText(), read.datesText());
        assertEquals(schedule.days(), read.days());
        assertEquals(schedule.timesText(), read.timesText());
        assertTrue(read.yearly());
    }

    @Test
    void hidesGroupsInTheStoreAndKeepsTheFile(@TempDir Path folder) throws Exception {
        ObjectStore store = new ObjectStore(folder, 10);
        Files.writeString(folder.resolve("objects/tree.yml"), "type: MODEL\ngroup: christmas\nmodel: tree\n"
                + "position: {world: world, x: 0, y: 64, z: 0}\n");
        Files.writeString(folder.resolve("objects/sign.yml"), "type: HOLOGRAM\ntext: [Hi]\n"
                + "position: {world: world, x: 0, y: 64, z: 0}\n");
        store.scan();
        SetClock clock = new SetClock("2026-12-07T12:00");
        AtomicReference<Predicate<DisplayObject>> applied = new AtomicReference<>();
        GroupVisibility groups = new GroupVisibility(folder.resolve("groups.yml"), clock, reason -> {
            throw new AssertionError(reason);
        }, filter -> {
            applied.set(filter);
            store.visibility(filter);
        });
        groups.load();
        groups.refresh();
        assertNull(applied.get());
        assertEquals(2, store.visible().size());

        GroupSchedule december = GroupSchedule.NONE.dates(GroupSchedule.parseDates("01.12.-26.12.", 2026), true)
                .times(GroupSchedule.parseTimes("18:00-23:00"));
        groups.set("christmas", new GroupVisibility.Rule(true, december));
        assertTrue(groups.hidden("christmas"));
        assertEquals(List.of("sign"), store.visible().stream().map(DisplayObject::name).toList());
        assertNull(store.visible("tree"));
        assertEquals("tree", store.get("tree").name());

        clock.set("2026-12-07T19:00");
        assertTrue(groups.refresh());
        assertEquals(2, store.visible().size());

        groups.save();
        GroupVisibility again = new GroupVisibility(folder.resolve("groups.yml"), clock, reason -> {
        }, filter -> {
        });
        again.load();
        assertEquals(groups.rules(), again.rules());

        groups.set("christmas", new GroupVisibility.Rule(false, december));
        assertTrue(groups.hidden("christmas"));
        groups.set("christmas", GroupVisibility.Rule.DEFAULT);
        assertTrue(groups.rules().isEmpty());
        assertNull(applied.get());
    }

    @Test
    void readsHandEditedFile(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("groups.yml"), """
                Old Spawn:
                  visible: false
                shop:
                  visible: true
                market:
                  schedule:
                    days: [ SATURDAY ]
                """);
        GroupVisibility groups = new GroupVisibility(folder.resolve("groups.yml"), new SetClock("2026-12-07T12:00"),
                reason -> {
                }, filter -> {
                });
        groups.load();
        assertEquals(Set.of("old-spawn", "market"), groups.rules().keySet());
        groups.refresh();
        assertTrue(groups.hidden("old-spawn"));
        assertTrue(groups.hidden("market"));
        assertFalse(groups.hidden("shop"));
        assertFalse(groups.reloadIfChanged());
    }

    @Test
    void objectsWithoutGroupStayShown() {
        GroupVisibility groups = new GroupVisibility(Path.of("unused.yml"), new SetClock("2026-12-07T12:00"),
                reason -> {
                }, filter -> {
                });
        groups.set("x", new GroupVisibility.Rule(false, GroupSchedule.NONE));
        DisplayObject loose = new DisplayObject("loose", "loose", ObjectType.HOLOGRAM,
                new Position("world", 0, 0, 0, 0, 0), "text: [Hi]");
        DisplayObject member = new DisplayObject("member", "member", ObjectType.HOLOGRAM,
                new Position("world", 0, 0, 0, 0, 0), "group: x\ntext: [Hi]");
        assertTrue(groups.shown(loose));
        assertFalse(groups.shown(member));
        assertFalse(groups.hidden(""));
    }
}
