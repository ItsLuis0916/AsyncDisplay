package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.util.Placeholders;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoardRowsTest {

    private static final String ROW = "<#8BF808>%d <white><head:%%asyncleaderboard_money_name_%d%%> "
            + "%%asyncleaderboard_money_name_%d%% <dark_gray>· <#8BF808>%%asyncleaderboard_money_amount_%d%%";

    private static String page() {
        List<String> rows = new ArrayList<>(List.of("<#8BF808>$ <b>MONEY</b> <#8BF808>$", "<gray>richest players", " "));
        for (int i = 6; i <= 10; i++) rows.add(String.format(ROW, i, i, i, i));
        rows.add(" ");
        rows.add("<gray>You <dark_gray>· <white>#%asyncleaderboard_money_own% <dark_gray>· "
                + "<#8BF808>%vault_eco_balance_formatted%");
        return String.join("\n", rows);
    }

    private static World world() {
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    @Test
    void placeholdersCountAsShortValuesNotAsTheirName() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("style: {billboard: FIXED, scale: 1.45, background: transparent, line-width: 400}");
        PacketBoard board = new PacketBoard(null, "lb", new Location(world(), 0.0D, 64.0D, 0.0D), false, 0.25D);
        board.style(DisplayStyle.read(config, 48.0F));
        board.metrics(Map.of(), 0.25D);
        Placeholders.measureAs(8);
        assertEquals(10, board.visualRows(page()));
        assertEquals("<head:xxxxxxxx> xxxxxxxx", Placeholders.measured("<head:%player%> %player_name%"));
        Placeholders.measureAs(80);
        assertTrue(board.visualRows(page()) > 10);
        Placeholders.measureAs(8);
    }
}
