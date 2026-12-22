package dev.luis.asyncDisplay;

import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoversTest {

    private static <T> T stub(Class<T> type, boolean invisible) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isInvisible" -> invisible;
                    case "canSee" -> true;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                }));
    }

    @Test
    void onlyAVisibleBodyCoversAWidget() {
        Player viewer = stub(Player.class, false);
        assertTrue(Main.covers(viewer, stub(LivingEntity.class, false)));
        assertTrue(Main.covers(viewer, stub(Player.class, false)));
        assertFalse(Main.covers(viewer, viewer));
        assertFalse(Main.covers(viewer, stub(LivingEntity.class, true)));
        assertFalse(Main.covers(viewer, stub(ArmorStand.class, false)));
        assertFalse(Main.covers(viewer, stub(Item.class, false)));
        assertFalse(Main.covers(viewer, stub(Entity.class, false)));
    }
}
