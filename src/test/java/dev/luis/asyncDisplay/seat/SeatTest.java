package dev.luis.asyncDisplay.seat;

import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.store.ObjectStore;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeatTest {

    private static final String SOFA = """
            type: MODEL
            model: sofa
            position: {world: w, x: 10, y: 64, z: 10, yaw: 90}
            seats:
            - {offset: [-1, 0.5, 0], yaw: 0}
            - {offset: [1, 0.5, 0], yaw: 180}
            """;

    @TempDir
    Path root;

    private final UUID uuid = UUID.randomUUID();
    private final List<String> calls = new ArrayList<>();
    private final List<Runnable> queued = new ArrayList<>();
    private final List<Entity> passengers = new ArrayList<>();
    private ObjectStore store;
    private SeatManager seats;
    private Player player;
    private Entity stand;
    private boolean owned = true;

    @BeforeEach
    void setUp() throws Exception {
        store = new ObjectStore(root, 5);
        store.put("sofa", SOFA);
        EntityScheduler scheduler = fake(EntityScheduler.class, (name, args) -> {
            if (name.equals("run")) {
                @SuppressWarnings("unchecked")
                Consumer<ScheduledTask> body = (Consumer<ScheduledTask>) args[1];
                queued.add(() -> body.accept(null));
            }
            return null;
        });
        player = fake(Player.class, (name, args) -> switch (name) {
            case "getUniqueId" -> uuid;
            case "isOnline" -> true;
            default -> null;
        });
        passengers.add(player);
        stand = fake(Entity.class, (name, args) -> {
            if (name.equals("eject") || name.equals("remove")) calls.add(name);
            return switch (name) {
                case "getScheduler" -> scheduler;
                case "getPassengers" -> passengers;
                case "eject", "isValid" -> true;
                default -> null;
            };
        });
        Plugin plugin = fake(Plugin.class, (name, args) -> null);
        YamlConfiguration config = new YamlConfiguration();
        seats = new SeatManager(plugin, store, () -> config, () -> null, id -> false, root, entity -> owned);
    }

    private static <T> T fake(Class<T> type, java.util.function.BiFunction<String, Object[], Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> {
                        Object answer = answers.apply(method.getName(), args);
                        yield answer == null && method.getReturnType() == boolean.class ? Boolean.FALSE : answer;
                    }
                }));
    }

    private Seats.Spot sit() {
        Seats.Spot spot = seats.spot("sofa#0");
        seats.seated(uuid, stand, spot);
        assertEquals("sofa#0", seats.seatOf(uuid));
        return spot;
    }

    private void drain() {
        List<Runnable> run = new ArrayList<>(queued);
        queued.clear();
        run.forEach(Runnable::run);
    }

    private void assertStood() {
        drain();
        assertNull(seats.seatOf(uuid));
        assertNull(seats.occupant("sofa#0"));
        assertEquals(List.of("eject", "remove"), calls);
    }

    @Test
    void offsetsTurnWithTheObjectAndScale() throws Exception {
        Seats.Spot first = seats.spot("sofa#0");
        assertEquals(10.0D, first.x(), 1.0E-6D);
        assertEquals(9.0D, first.z(), 1.0E-6D);
        assertEquals(64.5D, first.y(), 1.0E-6D);
        assertEquals(90.0F, first.yaw());
        assertEquals(-90.0F, seats.spot("sofa#1").yaw());
        assertNull(seats.spot("sofa#2"));
        assertNull(seats.spot("gone#0"));
        YamlConfiguration big = new YamlConfiguration();
        big.loadFromString("style: {scale: 2}\nseats:\n- {offset: [1, 0.5, 0]}\n- {}\n");
        List<Seats.Spot> spots = Seats.of("a", big, "w", 0, 0, 0, 0, 16);
        assertEquals(2.0D, spots.get(0).x(), 1.0E-6D);
        assertEquals(1.0D, spots.get(0).y(), 1.0E-6D);
        assertEquals(1.0D, spots.get(1).y(), 1.0E-6D);
        assertEquals(1, Seats.of("a", big, "w", 0, 0, 0, 0, 1).size());
        assertTrue(Seats.present(DisplayObject.parse("sofa", SOFA)));
        assertFalse(Seats.present(DisplayObject.parse("n", "type: MODEL\nmodel: seat_model\n")));
    }

    @Test
    void picksTheAimedThenTheNearestFreeSeat() {
        Seats.Spot left = new Seats.Spot("s#0", "w", -1, 0, 2, 0);
        Seats.Spot right = new Seats.Spot("s#1", "w", 1, 0, 2, 0);
        List<Seats.Spot> both = List.of(left, right);
        assertEquals(right, Seats.pick(both, spot -> true, 1, 0, 0, 0, 0, 1, -1, 0, 0, 0.5, 4));
        assertEquals(left, Seats.pick(both, spot -> true, 0, 5, 0, 0, 1, 0, -1, 0, 0, 0.5, 4));
        assertEquals(left, Seats.pick(both, spot -> spot != right, 1, 0, 0, 0, 0, 1, 1, 0, 0, 0.5, 4));
        assertEquals(right, Seats.pick(both, spot -> false, 0, 0, 0, 0, 0, 1, 1, 0, 0, 0.5, 4));
        assertNull(Seats.pick(List.of(), spot -> true, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0.5, 4));
    }

    @Test
    void oneSeatHoldsOnePlayerAndNpcsReserveTheirs() {
        SeatBook book = new SeatBook();
        UUID other = UUID.randomUUID();
        assertTrue(book.claim("a#0", uuid, Set.of()));
        assertFalse(book.claim("a#0", other, Set.of()));
        assertFalse(book.claim("a#1", uuid, Set.of()));
        assertFalse(book.claim("a#1", other, Set.of("a#1")));
        assertEquals("a#0", book.release(uuid));
        assertTrue(book.claim("a#0", other, Set.of()));
        store.put("sitter", "type: NPC\nposition: {world: w}\nseat: Sofa\n");
        assertEquals(Set.of("sofa#0"), seats.reserved());
    }

    @Test
    void sneakingOffStandsUp() {
        sit();
        seats.onDismount(new EntityDismountEvent(player, fake(Entity.class, (name, args) -> null)));
        assertEquals("sofa#0", seats.seatOf(uuid));
        seats.onDismount(new EntityDismountEvent(player, stand));
        assertStood();
    }

    @Test
    void teleportStandsUp() {
        sit();
        Location at = new Location(null, 0, 0, 0);
        seats.onTeleport(new PlayerTeleportEvent(player, at, at));
        assertStood();
    }

    @Test
    void deathStandsUp() {
        sit();
        seats.onDeath(new PlayerDeathEvent(player, null, new ArrayList<>(), 0, 0, Component.empty(), false));
        assertStood();
    }

    @Test
    void worldChangeStandsUp() {
        sit();
        seats.onWorldChange(new PlayerChangedWorldEvent(player, fake(World.class, (name, args) -> null)));
        assertStood();
    }

    @Test
    void quitRemovesTheMountBeforeThePlayerIsSaved() {
        sit();
        seats.onQuit(new PlayerQuitEvent(player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
        assertEquals(List.of("eject", "remove"), calls);
        assertNull(seats.seatOf(uuid));
        assertTrue(queued.isEmpty());
    }

    @Test
    void quitFromAnotherRegionSchedulesTheRemoval() {
        sit();
        owned = false;
        seats.onQuit(new PlayerQuitEvent(player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
        assertTrue(calls.isEmpty());
        assertStood();
    }

    @Test
    void reloadKeepsValidSeatsAndStandsUpTheRest() {
        sit();
        seats.reload();
        drain();
        assertEquals("sofa#0", seats.seatOf(uuid));
        assertTrue(calls.isEmpty());
        store.put("sofa", SOFA.replace("x: 10,", "x: 20,"));
        seats.reload();
        drain();
        assertStood();
    }

    @Test
    void reloadReadsHandEditedSeatBlocks() throws Exception {
        seats.blocks().put(new SeatBlocks.Entry("w", 1, 2, 3, Float.NaN));
        java.nio.file.Files.writeString(root.resolve("seats.yml"), "blocks:\n- world: w\n  x: 4\n  y: 5\n  z: 6\n");
        seats.reload();
        assertNull(seats.blocks().get(Seats.blockKey("w", 1, 2, 3)));
        assertNotNull(seats.blocks().get(Seats.blockKey("w", 4, 5, 6)));
    }

    @Test
    void disableRemovesTheMountAtOnce() {
        sit();
        seats.shutdown();
        assertEquals(List.of("eject", "remove"), calls);
        assertNull(seats.seatOf(uuid));
        assertNull(SeatManager.get());
    }

    @Test
    void watchStandsUpWhenTheSeatOrThePassengerIsGone() {
        List<String> cancelled = new ArrayList<>();
        ScheduledTask task = fake(ScheduledTask.class, (name, args) -> {
            if (name.equals("cancel")) cancelled.add(name);
            return null;
        });
        Seats.Spot spot = sit();
        seats.watch(task, stand, player, spot);
        assertTrue(cancelled.isEmpty());
        store.put("sofa", SOFA.replace("x: 10,", "x: 20,"));
        seats.watch(task, stand, player, spot);
        assertEquals(1, cancelled.size());
        assertStood();
        calls.clear();
        Seats.Spot moved = sit();
        passengers.clear();
        seats.watch(task, stand, player, moved);
        assertStood();
    }

    @Test
    void seatBlocksSurviveAReload() throws Exception {
        SeatBlocks blocks = seats.blocks();
        blocks.put(new SeatBlocks.Entry("w", 1, 2, 3, 90.0F));
        blocks.put(new SeatBlocks.Entry("w", 4, 5, 6, Float.NaN));
        blocks.save();
        SeatBlocks read = new SeatBlocks(root.resolve("seats.yml"));
        read.load();
        assertEquals(90.0F, read.get(Seats.blockKey("w", 1, 2, 3)).yaw());
        assertTrue(Float.isNaN(read.get(Seats.blockKey("w", 4, 5, 6)).yaw()));
        assertNotNull(read.remove(Seats.blockKey("w", 1, 2, 3)));
        assertNull(read.remove(Seats.blockKey("w", 1, 2, 3)));
    }

    @Test
    void uprightStairsFaceAwayFromTheirBack() {
        World world = fake(World.class, (name, args) -> name.equals("getName") ? "w" : null);
        for (Map.Entry<BlockFace, Float> facing : Map.of(BlockFace.NORTH, 0.0F, BlockFace.EAST, 90.0F,
                BlockFace.WEST, -90.0F, BlockFace.SOUTH, -180.0F).entrySet()) {
            Stairs stairs = fake(Stairs.class, (name, args) -> switch (name) {
                case "getHalf" -> Bisected.Half.BOTTOM;
                case "getFacing" -> facing.getKey();
                default -> null;
            });
            Block block = fake(Block.class, (name, args) -> switch (name) {
                case "getBlockData" -> stairs;
                case "getWorld" -> world;
                case "getX", "getY", "getZ" -> 2;
                default -> null;
            });
            Seats.Spot spot = seats.shape(block, 33.0F);
            assertEquals(facing.getValue(), spot.yaw());
            assertEquals(2.5D, spot.y());
        }
    }
}
