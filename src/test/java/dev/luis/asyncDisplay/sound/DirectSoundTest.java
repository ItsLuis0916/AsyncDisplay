package dev.luis.asyncDisplay.sound;

import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DirectSoundTest {

    @Test
    @SuppressWarnings("unchecked")
    void menuAndProfileSoundKeysAreCheckedBeforeTheyReachTheServer() {
        List<String> played = new ArrayList<>();
        EntityScheduler scheduler = (EntityScheduler) Proxy.newProxyInstance(EntityScheduler.class.getClassLoader(),
                new Class<?>[]{EntityScheduler.class}, (proxy, method, args) -> {
                    ((Consumer<ScheduledTask>) args[1]).accept(null);
                    return null;
                });
        Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getScheduler" -> scheduler;
                    case "isOnline" -> true;
                    case "playSound" -> {
                        played.add(args[1] + " " + args[2] + " " + args[3]);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        for (String raw : List.of("UI.Button.Click 0.5 1,4", "bad!key", "none", "off 1 1", "")) {
            Sounds.direct(null, player, raw, new Location(null, 0, 0, 0));
        }
        assertEquals(List.of("ui.button.click 0.5 1.4"), played);
    }
}
