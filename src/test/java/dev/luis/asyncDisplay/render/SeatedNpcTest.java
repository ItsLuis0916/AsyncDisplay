package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.npc.NpcSpec;
import dev.luis.asyncDisplay.seat.SeatManager;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeatedNpcTest {

    private static final String CHAIR = """
            type: MODEL
            model: chair
            position: {world: w, x: 1, y: 64, z: 1}
            seats:
            - {offset: [0, 0.5, 0]}
            """;

    @TempDir
    Path root;

    @Test
    void npcStandsWhileItsSeatIsMissing() throws Exception {
        ObjectStore store = new ObjectStore(root, 5);
        Plugin plugin = (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class},
                (proxy, method, args) -> null);
        YamlConfiguration config = new YamlConfiguration();
        SeatManager seats = new SeatManager(plugin, store, () -> config, () -> null, id -> false, root);
        Class<?> type = Class.forName("dev.luis.asyncDisplay.render.NpcEngine$Live");
        Constructor<?> constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object npc = constructor.newInstance();
        set(npc, "spec", NpcSpec.read(new YamlConfiguration(), 48.0F, 1.0D, 0L));
        set(npc, "seat", "chair#0");
        try {
            assertEquals(false, call("sitting", npc));
            store.put("chair", CHAIR);
            call("mount", npc, "w");
            assertEquals(true, call("sitting", npc));
            call("mount", npc, "other");
            assertEquals(false, call("sitting", npc));
            call("mount", npc, "w");
            store.delete("chair");
            call("mount", npc, "w");
            assertEquals(false, call("sitting", npc));
            store.put("chair", CHAIR);
            call("mount", npc, "w");
            assertEquals(true, call("sitting", npc));
        } finally {
            seats.shutdown();
        }
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object call(String name, Object... args) throws Exception {
        for (Method method : NpcEngine.class.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                method.setAccessible(true);
                return method.invoke(null, args);
            }
        }
        throw new NoSuchMethodException(name);
    }
}
