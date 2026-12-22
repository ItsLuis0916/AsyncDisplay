package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.netty.NettyManager;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewerGhostTest {

    private static PacketEventsAPI<?> before;

    @BeforeAll
    static void serverVersion() {
        before = PacketEvents.getAPI();
        PacketEvents.setAPI(new PacketEventsAPI<Object>() {
            private final ServerManager server = () -> ServerVersion.V_1_21_5;

            @Override
            public ServerManager getServerManager() {
                return server;
            }

            @Override
            public void load() {
            }

            @Override
            public boolean isLoaded() {
                return true;
            }

            @Override
            public void init() {
            }

            @Override
            public boolean isInitialized() {
                return true;
            }

            @Override
            public void terminate() {
            }

            @Override
            public boolean isTerminated() {
                return false;
            }

            @Override
            public Object getPlugin() {
                return null;
            }

            @Override
            public ProtocolManager getProtocolManager() {
                return null;
            }

            @Override
            public PlayerManager getPlayerManager() {
                return null;
            }

            @Override
            public NettyManager getNettyManager() {
                return null;
            }

            @Override
            public ChannelInjector getInjector() {
                return null;
            }
        });
    }

    @AfterAll
    static void restore() {
        PacketEvents.setAPI(before);
    }

    private static <T> T stub(Class<T> type, UUID uuid) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                }));
    }

    private static Object make(Class<?> owner, String nested, Object... args) throws ReflectiveOperationException {
        Class<?> type = Class.forName(owner.getName() + "$" + nested);
        Constructor<?> constructor = type.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        return constructor.newInstance(args);
    }

    private static Object get(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static <K, V> Map<K, V> map(Object target, String name) throws ReflectiveOperationException {
        return (Map<K, V>) get(target, name);
    }

    private static PacketDisplay display() {
        return new PacketDisplay(new Location(null, 0.0D, 64.0D, 0.0D));
    }

    private static int[] destroyed(List<PacketWrapper<?>> packets) {
        return packets.stream()
                .filter(packet -> packet instanceof WrapperPlayServerDestroyEntities)
                .flatMapToInt(packet -> Arrays.stream(((WrapperPlayServerDestroyEntities) packet).getEntityIds()))
                .toArray();
    }

    @Test
    void aRespawnedViewerLosesTheOldMenuParts() throws Exception {
        UUID uuid = UUID.randomUUID();
        Player player = stub(Player.class, uuid);
        List<PacketWrapper<?>> sent = new ArrayList<>();
        Outbox wire = new Outbox((viewer, packets) -> sent.addAll(packets));
        MenuEngine engine = new MenuEngine(null, null, null, new HashMap<>(), wire);
        Object menu = make(MenuEngine.class, "Menu");
        Object screen = make(MenuEngine.class, "Screen", player, "main");
        PacketDisplay part = display();
        List<Object> parts = new ArrayList<>();
        parts.add(make(MenuEngine.class, "Part", part, null, null, "", false));
        set(screen, "parts", parts);
        map(menu, "screens").put(uuid, screen);
        map(engine, "menus").put("shop", menu);

        engine.reset(uuid);
        wire.flush();

        assertArrayEquals(new int[]{part.entityId()}, destroyed(sent));
        assertTrue(map(menu, "screens").isEmpty());
    }

    @Test
    void aRespawnedViewerLosesTheOldPageButtons() throws Exception {
        UUID uuid = UUID.randomUUID();
        Player player = stub(Player.class, uuid);
        List<PacketWrapper<?>> sent = new ArrayList<>();
        Outbox wire = new Outbox((viewer, packets) -> sent.addAll(packets));
        PageButtons buttons = new PageButtons(null, wire, 0);
        Object board = make(PageButtons.class, "Board");
        PacketDisplay previous = display();
        PacketDisplay next = display();
        PacketDisplay separator = display();
        set(board, "previous", previous);
        set(board, "next", next);
        set(board, "separator", separator);
        Object view = make(PageButtons.class, "View", player);
        set(view, "spawned", true);
        map(board, "views").put(uuid, view);
        map(buttons, "boards").put("rules", board);

        buttons.reset(uuid);
        wire.flush();

        assertArrayEquals(new int[]{previous.entityId(), next.entityId(), separator.entityId()}, destroyed(sent));
        assertTrue(map(board, "views").isEmpty());
    }

    @Test
    void aBlankedLineIsForgottenWithTheClientEntities() throws Exception {
        World world = stub(World.class, null);
        UUID uuid = UUID.randomUUID();
        Player player = stub(Player.class, uuid);
        PacketBoard board = new PacketBoard(null, "list", new Location(world, 0.0D, 64.0D, 0.0D), false, 0.25D);
        Map<UUID, Viewer> near = Map.of(uuid, new Viewer(player, new Location(world, 1.0D, 64.0D, 1.0D), false));
        Map<UUID, Viewer> far = Map.of(uuid, new Viewer(player, new Location(world, 900.0D, 64.0D, 0.0D), false));
        List<Runnable> losses = List.of(() -> board.sync(far, true), () -> board.forgetViewer(uuid),
                board::despawnAll, () -> board.sync(Map.of(), false));

        for (Runnable loss : losses) {
            board.sync(near, true);
            board.blank(player, Set.of(1), (viewer, packet) -> {
            });
            loss.run();
            assertEquals(Map.of(), map(board, "blanked"));
        }
    }
}
