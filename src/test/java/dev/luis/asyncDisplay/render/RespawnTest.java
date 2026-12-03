package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.rig.Clip;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RespawnTest {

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

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(RespawnTest.class.getResourceAsStream("/" + name),
                StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    @Test
    void oneBrokenViewerNeverStallsTheOutbox() {
        Player broken = player(UUID.randomUUID());
        Player fine = player(UUID.randomUUID());
        Map<Player, Integer> received = new HashMap<>();
        Outbox outbox = new Outbox((player, packets) -> {
            if (player == broken) throw new IllegalStateException();
            received.merge(player, packets.size(), Integer::sum);
        });
        PacketWrapper<?> packet = null;
        outbox.add(broken, packet);
        outbox.add(fine, packet);
        outbox.add(fine, packet);

        assertEquals(2, outbox.flush());
        assertEquals(0, outbox.size());
        assertEquals(2, received.get(fine));

        outbox.add(fine, packet);
        assertEquals(1, outbox.flush());
        assertEquals(3, received.get(fine));
    }

    @Test
    void respawnedViewerIsGoneForOneTickThenComesBackLikeAJoin() {
        World world = world();
        UUID uuid = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Player player = player(uuid);
        Location origin = new Location(world, 0.0D, 64.0D, 0.0D);
        PacketBoard board = new PacketBoard(null, "sign", origin, false, 0.25D);

        Map<UUID, Viewer> online = new HashMap<>();
        online.put(uuid, new Viewer(player, new Location(world, 1.0D, 64.0D, 1.0D), false));
        online.put(other, new Viewer(player(other), new Location(world, 2.0D, 64.0D, 2.0D), false));
        board.sync(online, true);
        assertTrue(board.sees(uuid));
        assertEquals(2, board.viewerCount());

        ConcurrentLinkedQueue<UUID> resets = new ConcurrentLinkedQueue<>(List.of(uuid, uuid));
        List<UUID> reborn = ViewerReset.drain(resets);
        assertEquals(List.of(uuid), reborn);
        Map<UUID, Viewer> snapshot = ViewerReset.snapshot(online, reborn);
        assertFalse(snapshot.containsKey(uuid));
        assertTrue(snapshot.containsKey(other));
        assertTrue(online.containsKey(uuid));
        reborn.forEach(board::forgetViewer);
        board.sync(snapshot, false);
        assertFalse(board.sees(uuid));
        assertTrue(board.sees(other));

        online.put(uuid, new Viewer(player, new Location(world, 500.0D, 64.0D, 500.0D), false));
        board.sync(ViewerReset.snapshot(online, ViewerReset.drain(resets)), true);
        assertFalse(board.sees(uuid));
        assertEquals(1, board.viewerCount());

        online.put(uuid, new Viewer(player, new Location(world, 3.0D, 64.0D, 0.0D), false));
        board.sync(ViewerReset.snapshot(online, ViewerReset.drain(resets)), true);
        assertTrue(board.sees(uuid));
        assertEquals(2, board.viewerCount());
    }

    @Test
    void oneFailingStageDoesNotStopTheOthers() {
        List<String> ran = new ArrayList<>();
        ViewerReset.guard(() -> ran.add("npcs"));
        ViewerReset.guard(() -> {
            throw new IllegalStateException();
        });
        ViewerReset.guard(() -> ran.add("holograms"));
        assertEquals(List.of("npcs", "holograms"), ran);
    }

    @Test
    void bedrockGradientWithBoldKeepsEveryLetter() {
        String raw = "<gradient:#00B0FF:#ffffff><b>Verlauf und Fett";
        Component java = TextFormat.parse(raw);
        Component bedrock = TextFormat.bedrock(java);
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

        assertEquals("Verlauf und Fett", plain.serialize(bedrock));
        List<Component> runs = bedrock.children().isEmpty() ? List.of(bedrock) : bedrock.children();
        assertTrue(runs.size() <= 3, String.valueOf(runs.size()));
        for (Component run : runs) {
            assertInstanceOf(TextComponent.class, run);
            assertTrue(run.children().isEmpty());
            assertEquals(TextDecoration.State.TRUE, run.decoration(TextDecoration.BOLD));
            assertNotNull(run.color());
            assertInstanceOf(NamedTextColor.class, run.color());
        }
        String legacy = LegacyComponentSerializer.legacySection().serialize(bedrock);
        assertFalse(legacy.contains("§x"));
        assertTrue(legacy.length() < 40, legacy);
        assertTrue(LegacyComponentSerializer.legacySection().serialize(java).length() > 60);
        assertEquals("Plain", plain.serialize(TextFormat.bedrock(TextFormat.parse("Plain"))));
    }

    @Test
    void everyRigEmoteEndsSoTheNextOneCanStart() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        try {
            Emote.register(library.fallbacks(), library.loops());
            for (Emote emote : Emote.values()) {
                Clip clip = library.get(emote.key());
                assertNotNull(clip, emote.key());
                if (emote.loop()) continue;
                assertFalse(clip.loop(), emote.key());
                assertTrue(clip.done(clip.length()), emote.key());
            }
        } finally {
            Emote.register(Map.of());
        }
    }

    @Test
    void emotesPageLinksToTheRigAndClickLabelsRead() throws Exception {
        ConfigurationSection screens = load("gui/hologram.yml").getConfigurationSection("screens");
        List<Map<?, ?>> links = screens.getMapList("npcemotes.links");
        assertEquals(1, links.size());
        assertEquals("npcrig", links.getFirst().get("form"));
        assertEquals(Boolean.TRUE, links.getFirst().get("unrigged"));
        for (Map<?, ?> field : screens.getMapList("npcactions.fields")) {
            String label = String.valueOf(field.get("label"));
            assertFalse(label.contains("command:"), label);
            if ("actions.right".equals(field.get("key"))) assertTrue(label.startsWith("Right click"), label);
        }
    }
}
