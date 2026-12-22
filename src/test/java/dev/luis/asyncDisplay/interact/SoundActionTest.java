package dev.luis.asyncDisplay.interact;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SoundActionTest {

    @Test
    void soundKeyIsCheckedBeforeItReachesTheServer() {
        List<String> played = new ArrayList<>();
        Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "tester";
                    case "getLocation" -> new Location(null, 0, 0, 0);
                    case "playSound" -> {
                        played.add(args[1] + " " + args[2] + " " + args[3]);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        Actions actions = new Actions(null, () -> null);
        for (String value : List.of("Entity.Player.Levelup 0.5 1,5", "bad!key", "none")) {
            actions.run(player, new ClickCommand(ClickAction.SOUND, value));
        }
        assertEquals(List.of("entity.player.levelup 0.5 1.5"), played);
    }
}
