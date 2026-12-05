package dev.luis.asyncDisplay.seat;

import dev.luis.asyncDisplay.store.ObjectStore;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Slab;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeatReviewTest {

    @TempDir
    Path root;

    private static <T> T fake(Class<T> type, BiFunction<String, Object[], Object> answers) {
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

    @Test
    void lowBlockSeatsKeepTheirSitter() throws Exception {
        Slab slab = fake(Slab.class, (name, args) -> name.equals("getType") ? Slab.Type.BOTTOM : null);
        Block air = fake(Block.class, (name, args) -> name.equals("isPassable") ? true : null);
        World[] world = new World[1];
        world[0] = fake(World.class, (name, args) -> switch (name) {
            case "getName" -> "w";
            case "getBlockAt" -> {
                boolean at = args[0] instanceof org.bukkit.Location;
                int x = at ? ((org.bukkit.Location) args[0]).getBlockX() : (Integer) args[0];
                int y = at ? ((org.bukkit.Location) args[0]).getBlockY() : (Integer) args[1];
                int z = at ? ((org.bukkit.Location) args[0]).getBlockZ() : (Integer) args[2];
                yield fake(Block.class, (blockName, blockArgs) -> switch (blockName) {
                    case "getBlockData" -> slab;
                    case "getWorld" -> world[0];
                    case "getX" -> x;
                    case "getY" -> y;
                    case "getZ" -> z;
                    case "getRelative" -> blockArgs[0] == BlockFace.UP ? air : null;
                    default -> null;
                });
            }
            default -> null;
        });
        UUID uuid = UUID.randomUUID();
        Player player = fake(Player.class, (name, args) -> switch (name) {
            case "getUniqueId" -> uuid;
            case "isOnline" -> true;
            default -> null;
        });
        Entity stand = fake(Entity.class, (name, args) -> switch (name) {
            case "getWorld" -> world[0];
            case "getPassengers" -> List.of(player);
            case "isValid" -> true;
            default -> null;
        });
        YamlConfiguration config = new YamlConfiguration();
        config.set("seats.blocks.height", 0.2D);
        SeatManager seats = new SeatManager(fake(Plugin.class, (name, args) -> null), new ObjectStore(root, 5),
                () -> config, () -> null, id -> false, root, entity -> true);
        seats.blocks().put(new SeatBlocks.Entry("w", 2, 2, 2, Float.NaN));
        Seats.Spot spot = seats.shape(world[0].getBlockAt(2, 2, 2), 0.0F);
        assertEquals(2.2D, spot.y(), 1.0E-9D);
        seats.seated(uuid, stand, spot);
        List<String> cancelled = new ArrayList<>();
        ScheduledTask task = fake(ScheduledTask.class, (name, args) -> {
            if (name.equals("cancel")) cancelled.add(name);
            return null;
        });
        seats.watch(task, stand, player, spot);
        assertTrue(cancelled.isEmpty());
        assertEquals(spot.key(), seats.seatOf(uuid));
        seats.shutdown();
    }
}
