package dev.luis.asyncDisplay.render;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WidgetVetoTest {

    private final UUID uuid = UUID.randomUUID();
    private final Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),
            new Class<?>[]{Player.class}, (self, method, args) -> method.getName().equals("getUniqueId") ? uuid : null);
    private final List<String> asked = new ArrayList<>();

    @AfterEach
    void reset() {
        ApiHooks.reset();
    }

    @Test
    void aCancelledClickStopsMenuButtonsAndPageArrows() throws Exception {
        Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object unsafe = field.get(null);
        HologramEngine engine = (HologramEngine) unsafe.getClass().getMethod("allocateInstance", Class.class)
                .invoke(unsafe, HologramEngine.class);
        MenuEngine menus = new MenuEngine(null, null, null, new HashMap<>(), null);
        PageButtons buttons = new PageButtons(null, null, 0);
        set(engine, "menus", menus);
        set(engine, "buttons", buttons);
        set(engine, "live", new ConcurrentHashMap<>());
        ApiHooks.install((who, name, left) -> asked.add(name), (online, targets) -> {
        });

        map(menus, "hovering").put(uuid, "shop");
        assertTrue(engine.click(player, false));
        assertTrue(engine.aim(player, false));
        map(menus, "hovering").clear();
        map(buttons, "hovers").put(uuid, new PageButtons.Hint("rules", 1, 1, "", "", ""));
        assertTrue(engine.click(player, true));
        assertTrue(engine.clickTarget(player, "rules", true));

        assertEquals(List.of("shop", "shop", "rules", "rules"), asked);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, Object> map(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (Map<UUID, Object>) field.get(owner);
    }

    private static void set(Object owner, String name, Object value) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(owner, value);
    }
}
