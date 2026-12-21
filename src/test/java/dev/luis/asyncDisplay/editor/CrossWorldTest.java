package dev.luis.asyncDisplay.editor;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrossWorldTest {

    private static World world() {
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (self, method, args) -> method.getName().equals("equals") ? self == args[0] : null);
    }

    @Test
    void onlyATeleportIntoAnotherWorldLeavesTheEditor() {
        World here = world();
        World there = world();
        assertTrue(EditorMode.crosses(here, new Location(there, 0, 0, 0)));
        assertFalse(EditorMode.crosses(here, new Location(here, 5, 0, 0)));
        assertFalse(EditorMode.crosses(here, null));
    }
}
