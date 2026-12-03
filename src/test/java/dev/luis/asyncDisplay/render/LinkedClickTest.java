package dev.luis.asyncDisplay.render;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkedClickTest {

    @Test
    void labelHitboxReachesDownToTheCarrierTop() {
        assertEquals(1.8D, HologramEngine.unionBottom(2.15D, 0.0D, 1.8D), 1.0E-9D);
        assertEquals(2.0D, HologramEngine.unionBottom(2.0D, 0.0D, 2.1D), 1.0E-9D);
        assertEquals(2.15D, HologramEngine.unionBottom(2.15D, 1.0D, 0.5D), 1.0E-9D);
    }

    @Test
    void modelsAnimateOnlyInsideTheAnimateDistance() {
        World world = (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
        Location origin = new Location(world, 0.0D, 64.0D, 0.0D);
        assertTrue(ModelEngine.near(new Location(world, 30.0D, 64.0D, 0.0D), origin, 48.0D));
        assertFalse(ModelEngine.near(new Location(world, 60.0D, 64.0D, 0.0D), origin, 48.0D));
        assertTrue(ModelEngine.near(new Location(world, 600.0D, 64.0D, 0.0D), origin, 0.0D));
        assertFalse(ModelEngine.near(new Location(null, 1.0D, 64.0D, 0.0D), origin, 48.0D));
    }
}
