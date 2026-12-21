package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.image.ImageLayout;
import dev.luis.asyncDisplay.life.PlayerEffects;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Target;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenderBugTest {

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

    @Test
    void anImageHitboxSpansTheImageInEveryDirection() {
        for (int facing : new int[]{ImageLayout.NORTH, ImageLayout.SOUTH, ImageLayout.EAST, ImageLayout.WEST}) {
            double[] box = ImageLayout.of(0.0D, 64.0D, 0.0D, facing, 4, 2).box();
            BoundingBox bounds = new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]);
            assertEquals(4.0F, HologramEngine.hitWidth(bounds, 6.0D));
            assertEquals(3.0F, HologramEngine.hitWidth(bounds, 3.0D));
        }
    }

    @Test
    void cleanupHidesEveryBossbar() {
        UUID uuid = UUID.randomUUID();
        List<BossBar> shown = new ArrayList<>();
        EntityScheduler scheduler = proxy(EntityScheduler.class, (name, args) -> {
            @SuppressWarnings("unchecked")
            Consumer<Object> task = (Consumer<Object>) args[1];
            task.accept(null);
            return null;
        });
        Player player = proxy(Player.class, (name, args) -> switch (name) {
            case "getUniqueId" -> uuid;
            case "getName" -> "Luis";
            case "getScheduler" -> scheduler;
            case "showBossBar" -> {
                shown.add((BossBar) args[0]);
                yield null;
            }
            case "hideBossBar" -> {
                shown.remove((BossBar) args[0]);
                yield null;
            }
            default -> null;
        });
        Server server = proxy(Server.class, (name, args) -> name.equals("getPlayer") ? player : null);
        YamlConfiguration config = new YamlConfiguration();
        Plugin plugin = proxy(Plugin.class, (name, args) -> switch (name) {
            case "getConfig" -> config;
            case "getServer" -> server;
            default -> null;
        });
        Reaction reaction = Reaction.read(Map.of("trigger", "near", "effect", "bossbar", "value", "hi"),
                dev.luis.asyncDisplay.life.LifeSettings.read(config));
        PlayerEffects effects = new PlayerEffects(plugin, null);

        effects.bossbar(player, "sign", reaction);
        assertEquals(1, shown.size());
        effects.shutdown();
        assertTrue(shown.isEmpty());
        effects.bossbar(player, "sign", reaction);
        assertTrue(shown.isEmpty());
    }

    @Test
    void aClickNeedsTheSameWorldAndRange() {
        World world = proxy(World.class, (name, args) -> null);
        World other = proxy(World.class, (name, args) -> null);
        Target target = new Target(world, new BoundingBox(0, 64, 0, 1, 65, 1), 48.0F);

        assertTrue(HologramEngine.inReach(target, world, 4.0D, 64.5D, 0.5D, 6.0D));
        assertFalse(HologramEngine.inReach(target, world, 40.0D, 64.5D, 0.5D, 6.0D));
        assertFalse(HologramEngine.inReach(target, other, 0.5D, 64.5D, 0.5D, 6.0D));
        assertFalse(HologramEngine.inReach(null, world, 0.5D, 64.5D, 0.5D, 6.0D));
    }

    @Test
    void playersWhoLeftKeepNoTextState() throws ReflectiveOperationException {
        World world = proxy(World.class, (name, args) -> null);
        UUID uuid = UUID.randomUUID();
        Player player = proxy(Player.class, (name, args) -> name.equals("getUniqueId") ? uuid : null);
        PacketBoard board = new PacketBoard(null, "sign", new Location(world, 0.0D, 64.0D, 0.0D), true, 0.25D);
        Map<UUID, Viewer> online = Map.of(uuid,
                new Viewer(player, new Location(world, 1.0D, 64.0D, 1.0D), true));
        board.sync(online, true);
        board.follow(player, 0.0D, 1.5F, 1, (viewer, packet) -> {
        });
        Field written = PacketBoard.class.getDeclaredField("written");
        written.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, Object> texts = (Map<UUID, Object>) written.get(board);
        texts.put(uuid, Map.of());
        Field carried = PacketBoard.class.getDeclaredField("carried");
        carried.setAccessible(true);
        assertFalse(((java.util.Set<?>) carried.get(board)).isEmpty());

        board.sync(Map.of(), false);

        assertTrue(texts.isEmpty());
        assertTrue(((java.util.Set<?>) carried.get(board)).isEmpty());
    }
}
