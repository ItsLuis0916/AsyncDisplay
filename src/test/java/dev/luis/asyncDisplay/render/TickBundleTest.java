package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TickBundleTest {

    @Test
    void everyEngineLandsInOneBundlePerViewer() {
        Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
        List<List<PacketWrapper<?>>> bundles = new ArrayList<>();
        Outbox wire = new Outbox((viewer, packets) -> bundles.add(new ArrayList<>(packets)));
        Outbox npcs = new Outbox(wire::addAll);
        Outbox holograms = new Outbox(wire::addAll);

        PacketWrapper<?> packet = null;
        npcs.add(player, packet);
        npcs.add(player, packet);
        assertEquals(2, npcs.flush());
        holograms.add(player, packet);
        assertEquals(1, holograms.flush());
        assertEquals(0, bundles.size());

        wire.flush();
        assertEquals(1, bundles.size());
        assertEquals(3, bundles.get(0).size());
    }
}
