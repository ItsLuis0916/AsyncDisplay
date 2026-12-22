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
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.life.LifeEngine;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.profile.ProfileFlow;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenderStateTest {

    private static final String MENU = """
            menu:
              pages:
                main:
                  title: "Shop"
                  buttons:
                    - { kind: TEXT, label: "Gems" }
            """;

    private static final Set<Integer> CLIENT = new HashSet<>();

    private static PacketEventsAPI<?> before;

    @BeforeAll
    static void packetEvents() {
        before = PacketEvents.getAPI();
        PlayerManager players = (PlayerManager) Proxy.newProxyInstance(PlayerManager.class.getClassLoader(),
                new Class<?>[]{PlayerManager.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getChannel")) return new Object();
                    if (method.getName().equals("sendPacket")) client((PacketWrapper<?>) args[1]);
                    return null;
                });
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
                return players;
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

    private static void client(PacketWrapper<?> packet) {
        if (packet instanceof WrapperPlayServerSpawnEntity spawn) CLIENT.add(spawn.getEntityId());
        if (packet instanceof WrapperPlayServerDestroyEntities destroy) {
            for (int id : destroy.getEntityIds()) CLIENT.remove(id);
        }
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

    private static <T> T bare(Class<T> type) throws ReflectiveOperationException {
        Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object unsafe = field.get(null);
        return type.cast(unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type));
    }

    private static Field field(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Object get(Object target, String name) throws ReflectiveOperationException {
        return field(target, name).get(target);
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        field(target, name).set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static <K, V> Map<K, V> map(Object target, String name) throws ReflectiveOperationException {
        return (Map<K, V>) get(target, name);
    }

    private static Object call(Object target, String name, Object... args) throws ReflectiveOperationException {
        for (Method method : target.getClass().getDeclaredMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != args.length) continue;
            method.setAccessible(true);
            return method.invoke(target, args);
        }
        throw new NoSuchMethodException(name);
    }

    @Test
    void aHologramDeletedUnderAnOpenProfileLeavesNoRows() throws Exception {
        CLIENT.clear();
        World world = stub(World.class, null);
        UUID uuid = UUID.randomUUID();
        Player player = stub(Player.class, uuid);
        Outbox wire = new Outbox((viewer, packets) -> packets.forEach(RenderStateTest::client));
        Outbox outbox = new Outbox(wire::addAll);
        LifeEngine life = bare(LifeEngine.class);
        set(life, "roots", new HashMap<>());
        set(life, "hides", new ConcurrentLinkedQueue<>());
        ProfileBoards profiles = new ProfileBoards(null, outbox, null, life, null, 0.25D, 0.1D, 0, new HashMap<>(),
                null, null, null);
        HologramEngine engine = bare(HologramEngine.class);
        set(engine, "wire", wire);
        set(engine, "outbox", outbox);
        set(engine, "packets", new PacketCounter());
        set(engine, "buttons", new PageButtons(null, outbox, 0));
        set(engine, "profiles", profiles);
        set(engine, "renderer", new BoardRenderer(() -> 0L));

        PacketBoard board = new PacketBoard(null, "list", new Location(world, 0.0D, 64.0D, 0.0D), false, 0.25D);
        board.ensureRows(2);
        board.sync(Map.of(uuid, new Viewer(player, new Location(world, 1.0D, 64.0D, 1.0D), false)), true);
        assertEquals(2, CLIENT.size());
        board.cover(player, true, outbox::add);
        outbox.flush();
        wire.flush();
        assertTrue(CLIENT.isEmpty());

        Object view = make(ProfileBoards.class, "View", player);
        set(view, "board", "list");
        set(view, "covered", board);
        set(view, "flow", new ProfileFlow("list", "name", 0, 0L, 1L));
        map(profiles, "views").put(uuid, view);
        Object live = make(HologramEngine.class, "Live");
        set(live, "java", board);

        call(engine, "drop", "list", live);
        outbox.flush();
        wire.flush();

        assertEquals(Set.of(), CLIENT);
    }

    @Test
    void aProfileRemovedWhileTheCardOpensLeavesTheRowReadable() throws Exception {
        World world = stub(World.class, null);
        UUID uuid = UUID.randomUUID();
        Player player = stub(Player.class, uuid);
        Outbox wire = new Outbox((viewer, packets) -> {
        });
        LifeEngine life = bare(LifeEngine.class);
        set(life, "roots", new HashMap<>());
        set(life, "hides", new ConcurrentLinkedQueue<>());
        ProfileBoards profiles = new ProfileBoards(null, wire, null, life, null, 0.25D, 0.1D, 0, new HashMap<>(),
                null, null, null);
        PacketBoard board = new PacketBoard(null, "list", new Location(world, 0.0D, 64.0D, 0.0D), false, 0.25D);
        board.blank(player, Set.of(0), wire::add);
        Object view = make(ProfileBoards.class, "View", player);
        set(view, "board", "list");
        set(view, "covered", board);
        set(view, "flow", new ProfileFlow("list", "name", 0, 0L, 1L));

        call(profiles, "finish", view, null);

        assertTrue(map(board, "blanked").isEmpty());
    }

    private static Object screen(MenuEngine engine, Object menu, Player player) throws ReflectiveOperationException {
        Object screen = make(MenuEngine.class, "Screen", player, "main");
        RenderStateTest.<UUID, Object>map(menu, "screens").put(player.getUniqueId(), screen);
        RenderStateTest.<String, Object>map(engine, "menus").put("shop", menu);
        return screen;
    }

    private static MenuEngine menus() {
        return new MenuEngine(null, new Settings(new YamlConfiguration()), null, new HashMap<>(),
                new Outbox((viewer, packets) -> {
                }));
    }

    private static DisplayObject shop() {
        return new DisplayObject("shop", "shop", ObjectType.MENU,
                new Position("world", 0.0D, 64.0D, 0.0D, 0.0F, 0.0F), MENU);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aReloadWhileAMenuUnfoldsRebuildsIt() throws Exception {
        MenuEngine engine = menus();
        Object menu = make(MenuEngine.class, "Menu");
        Object screen = screen(engine, menu, stub(Player.class, UUID.randomUUID()));
        Class phase = get(screen, "phase").getClass();
        set(screen, "phase", Enum.valueOf(phase, "OPENING"));

        call(engine, "read", menu, shop());

        assertEquals(true, get(screen, "rebuild"));
    }

    @Test
    void aRebuiltMenuForgetsTheHoveredButton() throws Exception {
        World world = stub(World.class, null);
        UUID uuid = UUID.randomUUID();
        MenuEngine engine = menus();
        Object menu = make(MenuEngine.class, "Menu");
        Object screen = screen(engine, menu, stub(Player.class, uuid));
        call(engine, "read", menu, shop());
        set(menu, "origin", new Location(world, 0.0D, 64.0D, 0.0D));
        set(screen, "hovered", 0);
        RenderStateTest.<UUID, String>map(engine, "hovering").put(uuid, "shop");

        call(engine, "build", menu, screen, 1.0D);

        assertFalse(engine.aimed(uuid));
    }
}
