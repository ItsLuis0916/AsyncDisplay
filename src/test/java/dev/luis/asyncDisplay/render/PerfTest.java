package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PerfTest {

    private static Player player(UUID uuid) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    private static World world() {
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    private static Viewer viewer(World world, double x, boolean bedrock) {
        return new Viewer(player(UUID.randomUUID()), new Location(world, x, 0.0D, 0.0D), bedrock);
    }

    private static Map<UUID, Viewer> online(Viewer... viewers) {
        Map<UUID, Viewer> online = new HashMap<>();
        for (Viewer viewer : viewers) online.put(viewer.player().getUniqueId(), viewer);
        return online;
    }

    @Test
    void settingsReadTheConfigOncePerReload() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("render.placeholder-refresh-millis", 700);
        config.set("render.move-interpolation-ticks", 3);
        Settings settings = new Settings(config);
        assertEquals(700L, settings.placeholderRefreshMillis());
        assertEquals(3, settings.moveTicks());
        config.set("render.placeholder-refresh-millis", 900);
        config.set("render.move-interpolation-ticks", 5);
        assertEquals(700L, settings.placeholderRefreshMillis());
        assertEquals(3, settings.moveTicks());
        Settings reloaded = new Settings(config);
        assertEquals(900L, reloaded.placeholderRefreshMillis());
        assertEquals(5, reloaded.moveTicks());
        assertEquals(48.0D, new Settings(new YamlConfiguration()).placeholderDistance());
    }

    @Test
    void boardWantsOnlyViewersInRangeAndEdition() {
        World world = world();
        PacketBoard board = new PacketBoard(null, "pt", new Location(world, 0.0D, 0.0D, 0.0D), false, 0.28D);
        float range = board.style().viewDistance();
        assertFalse(board.wanted(online()));
        assertFalse(board.wanted(online(viewer(world, range + 1.0D, false))));
        assertFalse(board.wanted(online(viewer(world(), 1.0D, false))));
        assertFalse(board.wanted(online(viewer(world, 1.0D, true))));
        assertTrue(board.wanted(online(viewer(world, range - 1.0D, false))));
    }

    @Test
    void syncReusesTheViewerListAndDropsLeaversBetweenRangeChecks() {
        World world = world();
        PacketBoard board = new PacketBoard(null, "pt", new Location(world, 0.0D, 0.0D, 0.0D), false, 0.28D);
        Viewer first = viewer(world, 1.0D, false);
        Viewer second = viewer(world, 2.0D, false);
        Map<UUID, Viewer> online = online(first, second);
        board.sync(online, true);
        List<Viewer> seen = board.viewers();
        assertEquals(2, seen.size());
        Map<UUID, Viewer> moved = online(new Viewer(first.player(), new Location(world, 3.0D, 0.0D, 0.0D), false),
                new Viewer(second.player(), new Location(world, 4.0D, 0.0D, 0.0D), false));
        board.sync(moved, false);
        assertSame(seen, board.viewers());
        assertEquals(3.0D, board.viewers().stream()
                .filter(viewer -> viewer.player() == first.player()).findFirst().orElseThrow().eye().getX());
        board.sync(online(moved.get(second.player().getUniqueId())), false);
        assertEquals(1, board.viewerCount());
        assertEquals(1, board.viewers().size());
        assertFalse(board.sees(first.player().getUniqueId()));
        board.sync(online(), false);
        assertEquals(0, board.viewerCount());
        assertTrue(board.viewers().isEmpty());
    }

    @Test
    void placeholdersRefreshOnlyForViewersCloseEnoughToRead() {
        World world = world();
        PacketBoard board = new PacketBoard(null, "pt", new Location(world, 0.0D, 0.0D, 0.0D), false, 0.28D);
        assertTrue(board.near(viewer(world, 500.0D, false)));
        board.placeholderDistance(48.0D);
        assertTrue(board.near(viewer(world, 40.0D, false)));
        assertFalse(board.near(viewer(world, 60.0D, false)));
        assertFalse(board.near(viewer(world(), 1.0D, false)));
        board.style(DisplayStyle.DEFAULT.with(DisplayStyle.DEFAULT.billboard(), 2.0F));
        assertTrue(board.near(viewer(world, 60.0D, false)));
    }

    @Test
    void globalPlaceholdersResolveOnceAndPlayerOnesStayForEachViewer() {
        Placeholders.shared(List.of("asyncleaderboard_*_name_*", "server_*", " "));
        try {
            String line = "<head:%asyncleaderboard_money_name_1%> %asyncleaderboard_money_name_1% %asyncleaderboard_money_own% "
                    + "%server_online% %player_name% 100%";
            assertTrue(Placeholders.sharesToken(line));
            assertFalse(Placeholders.sharesToken("%asyncleaderboard_money_own% %player_name%"));
            List<String> asked = new java.util.ArrayList<>();
            String once = Placeholders.substitute(line, token -> {
                asked.add(token);
                return token.contains("name_1") ? "Luis$1" : "7";
            });
            assertEquals("<head:Luis$1> Luis$1 %asyncleaderboard_money_own% 7 %player_name% 100%", once);
            assertEquals(List.of("%asyncleaderboard_money_name_1%", "%asyncleaderboard_money_name_1%", "%server_online%"),
                    asked);
            Placeholders.shared(List.of());
            assertFalse(Placeholders.sharesToken(line));
            assertEquals(line, Placeholders.substitute(line, token -> "x"));
        } finally {
            Placeholders.shared(List.of());
        }
    }

    @Test
    void attachedHologramsAreGroupedByTheirCarrierOnce() {
        Map<String, List<String>> grouped = HologramEngine.group(List.of("npc_a:label", "free", "npc_a:tag", "npc_b:x"),
                item -> item.contains(":") ? item.substring(0, item.indexOf(':')) : null);
        assertEquals(List.of("npc_a:label", "npc_a:tag"), grouped.get("npc_a"));
        assertEquals(List.of("npc_b:x"), grouped.get("npc_b"));
        assertNull(grouped.get("free"));
        assertEquals(2, grouped.size());
    }

    @Test
    void perfReportsPacketsPerRealAndFakeViewer() {
        Player real = player(UUID.randomUUID());
        Player fake = player(UUID.randomUUID());
        Perf.start();
        Perf.packet(real, true, 3);
        Perf.packet(real, true, 1);
        Perf.packet(fake, false, 2);
        Perf.async(2_000_000L, 4096L);
        Perf.async(4_000_000L, 0L);
        Perf.placeholder();
        Perf.Report report = Perf.stop(2L);
        assertFalse(Perf.on());
        assertEquals(1, report.realPlayers());
        assertEquals(1, report.fakePlayers());
        assertEquals(3000.0D, report.asyncMicrosPerTick(), 1.0E-6D);
        assertEquals(4000L, report.asyncMaxMicros());
        assertEquals(2048.0D, report.asyncBytesPerTick(), 1.0E-6D);
        assertEquals(4.0D, report.maxPacketsPerSecond() * report.seconds(), 1.0E-6D);
        assertEquals(2.0D, report.fakeMaxPacketsPerSecond() * report.seconds(), 1.0E-6D);
        Perf.packet(real, true, 5);
        assertEquals(1, Perf.stop(1L).realPlayers());
    }

    @Test
    void storeSeesEditsAndDeletesWithOneStatPerFile(@TempDir Path root) throws Exception {
        ObjectStore store = new ObjectStore(root, 5);
        Path file = root.resolve("objects").resolve("pt_a.yml");
        Files.writeString(file, "type: HOLOGRAM\ncontent: TEXT\ntext:\n- a\n", StandardCharsets.UTF_8);
        assertEquals(1, store.scan().size());
        assertTrue(store.scan().isEmpty());
        Files.writeString(file, "type: HOLOGRAM\ncontent: TEXT\ntext:\n- b\n", StandardCharsets.UTF_8);
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000L));
        assertEquals(1, store.scan().size());
        Files.delete(file);
        assertEquals(1, store.scan().size());
        assertNull(store.get("pt_a"));
    }

    @Test
    void modelLibraryKeepsAMissingModelMissingWithoutReloading(@TempDir Path root) throws Exception {
        ModelLibrary library = new ModelLibrary(root, () -> 2, () -> 100);
        assertNull(library.get("pt_missing"));
        library.refresh();
        assertNull(library.get("pt_missing"));
    }
}
