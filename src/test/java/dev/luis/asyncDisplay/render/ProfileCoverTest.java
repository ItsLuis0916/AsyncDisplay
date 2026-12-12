package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.profile.RowGeometry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileCoverTest {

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
    void aCoveredViewerStaysCoveredThroughRespawnsAndRangeChecks() {
        World world = stub(World.class, null);
        UUID uuid = UUID.randomUUID();
        Player player = stub(Player.class, uuid);
        PacketBoard board = new PacketBoard(null, "list", new Location(world, 0.0D, 64.0D, 0.0D), false, 0.25D);
        Map<UUID, Viewer> online = Map.of(uuid,
                new Viewer(player, new Location(world, 1.0D, 64.0D, 1.0D), false));
        board.sync(online, true);

        board.cover(player, true, (viewer, packet) -> {
        });
        board.forgetViewer(uuid);
        board.sync(online, true);
        board.despawnAll();
        board.sync(online, true);
        assertTrue(board.covered(uuid));

        board.cover(player, false, (viewer, packet) -> {
        });
        assertFalse(board.covered(uuid));
    }

    @Test
    void onlyTheMarkedLineChangesItsColour() {
        TextColor gold = TextColor.color(0xFFF874);
        Component board = Component.text("title\n", NamedTextColor.GREEN)
                .append(Component.text("1 "))
                .append(Component.text("Notch", NamedTextColor.WHITE))
                .append(Component.text("\nlast"));
        Component tinted = RowTint.tint(board, 1, gold);

        assertEquals(PlainTextComponentSerializer.plainText().serialize(board),
                PlainTextComponentSerializer.plainText().serialize(tinted));
        List<String> marked = new ArrayList<>();
        List<String> other = new ArrayList<>();
        for (Component piece : tinted.children()) {
            String content = ((TextComponent) piece).content();
            if (content.equals("\n")) continue;
            (gold.equals(piece.color()) ? marked : other).add(content);
        }
        assertEquals(List.of("1 ", "Notch"), marked);
        assertEquals(List.of("title", "last"), other);
        assertEquals(NamedTextColor.GREEN, tinted.children().getFirst().color());
    }

    @Test
    void markedLineGetsBoldAndArrows() {
        TextColor gold = TextColor.color(0xFFF874);
        Component board = Component.text("title\n").append(Component.text("1 Notch")).append(Component.text("\nlast"));
        Component lit = RowTint.tint(board, 1, new RowTint.Mark(gold, true, "> ", " <"));
        assertEquals("title\n> 1 Notch <\nlast", PlainTextComponentSerializer.plainText().serialize(lit));
        for (Component piece : lit.children()) {
            String content = ((TextComponent) piece).content();
            if (content.equals("1 Notch")) assertEquals(net.kyori.adventure.text.format.TextDecoration.State.TRUE,
                    piece.decoration(net.kyori.adventure.text.format.TextDecoration.BOLD));
            if (content.equals("title")) assertEquals(net.kyori.adventure.text.format.TextDecoration.State.NOT_SET,
                    piece.decoration(net.kyori.adventure.text.format.TextDecoration.BOLD));
        }
        Component last = RowTint.tint(board, 2, new RowTint.Mark(gold, false, "> ", " <"));
        assertEquals("title\n1 Notch\n> last <", PlainTextComponentSerializer.plainText().serialize(last));
    }

    @Test
    void anEmptiedLineKeepsItsPlace() {
        Component board = Component.text("title\n")
                .append(Component.text("1 "))
                .append(Component.text("Notch", NamedTextColor.WHITE))
                .append(Component.text("\n2 jeb_\nlast"));
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

        assertEquals("title\n \n2 jeb_\nlast", plain.serialize(RowTint.blank(board, java.util.Set.of(1))));
        assertEquals("title\n \n \nlast", plain.serialize(RowTint.blank(board, java.util.Set.of(1, 2))));
        assertEquals("title\n1 Notch\n2 jeb_\n ", plain.serialize(RowTint.blank(board, java.util.Set.of(3))));
        assertEquals(plain.serialize(board), plain.serialize(RowTint.blank(board, java.util.Set.of())));
    }

    @Test
    void aPoppedRowGrowsAroundItsOwnMiddle() {
        double line = 0.25D;
        double center = 0.125D;
        double scale = 1.25D;
        int rows = 16;
        for (int row = 0; row < rows; row++) {
            double middle = RowGeometry.centerY(row, rows, line, center, scale);
            assertEquals((rows - 1 - row) * line * scale, RowGeometry.popY(row, rows, line, center, scale, 1.0D),
                    1.0E-9D);
            for (double factor : new double[]{1.0D, 1.075D, 1.15D, 2.0D}) {
                assertEquals(middle,
                        RowGeometry.popY(row, rows, line, center, scale, factor) + center * scale * factor, 1.0E-9D);
            }
        }
    }
}
