package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.collision.CollisionBoxes.Cell;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CollisionEngineBedrockTest {

    private static final int BARRIER = 7;
    private static final int AIR = 0;
    private static final int STONE = 1;
    private static final Set<Cell> CARGO = Set.of(new Cell(9, -60, -87), new Cell(10, -60, -87),
            new Cell(9, -59, -87), new Cell(10, -59, -87));

    private final Set<Cell> stone = new java.util.HashSet<>();
    private final Map<Cell, Integer> client = new HashMap<>();
    private final Map<String, BoundingBox> boxes = new HashMap<>();
    private final UUID uuid = UUID.randomUUID();
    private final World world = proxy(World.class, (name, args) -> switch (name) {
        case "isChunkLoaded" -> true;
        case "getBlockAt" -> block(new Cell((int) args[0], (int) args[1], (int) args[2]));
        default -> null;
    });
    private final Player player = proxy(Player.class, (name, args) -> switch (name) {
        case "getUniqueId" -> uuid;
        case "getWorld" -> world;
        case "isOnline" -> true;
        default -> null;
    });

    private ObjectStore store;
    private CollisionEngine engine;
    private boolean connected;

    private interface Calls {
        Object call(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Calls calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (self, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> calls.call(method.getName(), args);
                }));
    }

    private Block block(Cell cell) {
        return proxy(Block.class, (name, args) -> !stone.contains(cell));
    }

    @BeforeEach
    void setUp(@TempDir Path root) throws IOException {
        store = new ObjectStore(root, 5);
        connected = true;
        BarrierShell.Link link = new BarrierShell.Link() {
            @Override
            public boolean connected(Player target) {
                return connected;
            }

            @Override
            public void send(Player target, Cell cell, int blockState) {
                client.put(cell, blockState);
            }

            @Override
            public int real(World at, Cell cell) {
                return stone.contains(cell) ? STONE : AIR;
            }

            @Override
            public boolean owns(World at, int chunkX, int chunkZ) {
                return true;
            }

            @Override
            public void later(World at, int chunkX, int chunkZ, Runnable task) {
                task.run();
            }

            @Override
            public boolean running() {
                return true;
            }
        };
        engine = new CollisionEngine(new Settings(new YamlConfiguration()), store, link, uuid::equals, BARRIER);
    }

    private void model(String name, String bedrock) {
        model(name, bedrock, new BoundingBox(9, -60, -87, 11, -58, -86));
    }

    private void model(String name, String bedrock, BoundingBox box) {
        assertEquals(ObjectStore.Result.OK, store.put(name,
                "type: MODEL\nmodel: m\nposition: {world: world, x: 10.0, y: -60.0, z: -86.5}\nbedrock: " + bedrock));
        boxes.put(name, box);
    }

    private void tick(double x, long now) {
        Viewer viewer = new Viewer(player, new Location(world, x, -58.4D, -86.5D), true);
        engine.tick(Map.of(uuid, viewer), List.of(),
                object -> CollisionEngine.Shape.body(world, boxes.get(object.name())), now, true);
    }

    private Set<Cell> barriers() {
        Set<Cell> found = new java.util.HashSet<>();
        client.forEach((cell, state) -> {
            if (state == BARRIER) found.add(cell);
        });
        return found;
    }

    @Test
    void everyBedrockModeGetsTheSameBarriers() {
        for (String bedrock : List.of("{mode: \"OFF\"}", "{mode: SIMPLIFIED}", "{mode: TEXT}", "{visible: false}")) {
            client.clear();
            model("cargo", bedrock);
            tick(12.5D, 1000L);
            assertEquals(CARGO, barriers(), bedrock);
            store.delete("cargo");
            tick(12.5D, 2000L);
            assertTrue(barriers().isEmpty(), bedrock);
        }
    }

    @Test
    void realBlocksAreNeverOverwrittenAndComeBack() {
        Cell taken = new Cell(9, -60, -87);
        Cell placed = new Cell(10, -59, -87);
        stone.add(taken);
        model("cargo", "{mode: SIMPLIFIED}");
        tick(12.5D, 1000L);
        assertFalse(client.containsKey(taken));
        assertEquals(3, barriers().size());

        stone.add(placed);
        tick(12.5D, 10_000L);
        assertEquals(STONE, client.get(placed));
        assertEquals(2, barriers().size());
    }

    @Test
    void leavingTheRangeCleansUp() {
        model("cargo", "{mode: SIMPLIFIED}");
        tick(12.5D, 1000L);
        tick(500.0D, 2000L);
        assertTrue(barriers().isEmpty());
        assertTrue(client.values().stream().allMatch(state -> state == AIR));
    }

    @Test
    void removingOneModelKeepsTheBarriersOfItsNeighbour() {
        model("left", "{mode: \"OFF\"}");
        model("right", "{mode: \"OFF\"}");
        tick(12.5D, 1000L);
        store.delete("left");
        tick(12.5D, 1001L);
        assertEquals(CARGO, barriers());
        store.delete("right");
        tick(12.5D, 1002L);
        assertTrue(barriers().isEmpty());
    }

    @Test
    void teleportSendsBeforeLandingAndSurvivesAStaleEye() {
        model("cargo", "{mode: SIMPLIFIED}");
        tick(500.0D, System.currentTimeMillis());
        assertTrue(barriers().isEmpty());

        engine.arrive(player, new Location(world, 10.5D, -54.4D, -86.5D), cell -> true);
        assertEquals(CARGO, barriers());

        tick(500.0D, System.currentTimeMillis());
        assertEquals(CARGO, barriers());

        tick(500.0D, System.currentTimeMillis() + 60_000L);
        assertTrue(barriers().isEmpty());
    }

    @Test
    void chunkResendOnlyRepeatsThatChunk() {
        model("cargo", "{mode: SIMPLIFIED}", new BoundingBox(15, -60, -87, 17, -59, -86));
        tick(12.5D, 1000L);
        client.clear();
        engine.arrive(player, new Location(world, 12.5D, -58.4D, -86.5D), cell -> cell.x() >> 4 == 1);
        assertEquals(Set.of(new Cell(16, -60, -87)), barriers());
    }

    @Test
    void onlyApiViewersGetCollision() {
        model("cargo", "{mode: SIMPLIFIED}");
        ApiHooks.audience("cargo", Set.of(UUID.randomUUID()));
        try {
            tick(12.5D, 1000L);
            engine.arrive(player, new Location(world, 12.5D, -58.4D, -86.5D), cell -> true);
            tick(12.5D, 2000L);
            assertTrue(barriers().isEmpty());
        } finally {
            ApiHooks.audience("cargo", null);
        }
    }

    @Test
    void unreachablePlayersGetNothing() {
        model("cargo", "{mode: SIMPLIFIED}");
        connected = false;
        tick(12.5D, 1000L);
        engine.arrive(player, new Location(world, 12.5D, -58.4D, -86.5D), cell -> true);
        assertTrue(client.isEmpty());
    }
}
