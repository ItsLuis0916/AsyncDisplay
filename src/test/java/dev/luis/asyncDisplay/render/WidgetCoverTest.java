package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.life.PageBar;
import dev.luis.asyncDisplay.life.Pages;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WidgetCoverTest {

    private static <T> T stub(Class<T> type, UUID uuid) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                }));
    }

    @Test
    void somebodyInFrontOfThePageBarKeepsItFromBeingAimed() throws Exception {
        World world = stub(World.class, null);
        UUID uuid = UUID.randomUUID();
        Player player = stub(Player.class, uuid);
        YamlConfiguration file = new YamlConfiguration();
        file.loadFromString("page-bar: true\npages:\n  - [ \"a\" ]\n  - [ \"b\" ]\n");
        Pages pages = Pages.read(file);
        DisplayStyle style = DisplayStyle.read(new YamlConfiguration(), 48.0F);
        PageButtons.Geometry geometry = PageButtons.Geometry.of(40.0D, 60.0D, 6.0D, 1.0D,
                PageBar.style().buttons(), 0.025D, 0.25D);
        PageButtons buttons = new PageButtons(null, null, 1);
        Location origin = new Location(world, 0.0D, 64.0D, 0.0D);
        Location eye = new Location(world, 0.0D, 64.0D + geometry.center(0), 4.0D, 180.0F, 0.0F);

        buttons.sync("board", file, pages, style, geometry, origin,
                Map.of(uuid, new Viewer(player, eye, true, 10.0D)), id -> false, id -> true, id -> 0, id -> false, 0L);
        assertTrue(buttons.aimed(uuid));
        assertEquals(PageBar.style().buttons().reach(), buttons.reach());

        buttons.sync("board", file, pages, style, geometry, origin,
                Map.of(uuid, new Viewer(player, eye, true, 10.0D, 2.0D)), id -> false, id -> true, id -> 0,
                id -> false, 1L);
        assertFalse(buttons.aimed(uuid));
    }
}
