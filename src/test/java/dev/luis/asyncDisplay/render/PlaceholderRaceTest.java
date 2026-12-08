package dev.luis.asyncDisplay.render;

import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderRaceTest {

    private static Player player(UUID uuid, List<Runnable> queued) {
        EntityScheduler scheduler = (EntityScheduler) Proxy.newProxyInstance(EntityScheduler.class.getClassLoader(),
                new Class<?>[]{EntityScheduler.class}, (proxy, method, args) -> {
                    if (method.getName().equals("run")) {
                        @SuppressWarnings("unchecked")
                        Consumer<ScheduledTask> task = (Consumer<ScheduledTask>) args[1];
                        queued.add(() -> task.accept(null));
                    }
                    return null;
                });
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "getName" -> "viewer";
                    case "getScheduler" -> scheduler;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    @Test
    @SuppressWarnings("unchecked")
    void aRemovedPlaceholderIsNotWrittenBackByALateSend() throws Exception {
        World world = (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("style: {billboard: CENTER, scale: 1.0, background: transparent}");
        PacketBoard board = new PacketBoard(null, "cd", new Location(world, 0.0D, 64.0D, 0.0D), false, 0.25D);
        board.style(DisplayStyle.read(config, 48.0F));
        board.metrics(Map.of(), 0.25D);
        UUID uuid = UUID.randomUUID();
        List<Runnable> queued = new ArrayList<>();
        Viewer viewer = new Viewer(player(uuid, queued), new Location(world, 0.0D, 64.0D, -3.0D, 0.0F, 0.0F), false);
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(uuid, viewer);
        board.lines(List.of("Event", "starts in %countdown_cd_timer1%"), false, 1.0F);
        Field viewers = PacketBoard.class.getDeclaredField("viewers");
        viewers.setAccessible(true);
        ((Set<UUID>) viewers.get(board)).add(uuid);
        board.sync(online, false);
        queued.clear();

        board.lines(List.of("Event", "starts in %countdown_cd_timer1%"), false, 1.0F);
        List<Runnable> late = new ArrayList<>(queued);
        assertFalse(late.isEmpty());
        board.setPlaceholderText(0, "Event now %countdown_cd_timer2%");
        late.forEach(Runnable::run);

        Field sentField = PacketBoard.class.getDeclaredField("sentText");
        sentField.setAccessible(true);
        Map<Integer, String> sent = ((Map<UUID, Map<Integer, String>>) sentField.get(board)).get(uuid);
        assertTrue(sent == null || sent.get(0) == null, String.valueOf(sent));
    }
}
