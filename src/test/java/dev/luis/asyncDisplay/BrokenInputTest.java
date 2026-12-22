package dev.luis.asyncDisplay;

import com.sun.net.httpserver.HttpServer;
import dev.luis.asyncDisplay.config.YamlMerge;
import dev.luis.asyncDisplay.dialog.ColorChoice;
import dev.luis.asyncDisplay.model.BdeClient;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrokenInputTest {

    private static final String SHIPPED = """
            templates:
              hello:
                name: Hello
              wave:
                name: Wave
            title: Title
            """;

    private static final String UPDATE = """
            templates:
              hello:
                name: Hello
                icon: new
              wave:
                name: Wave
                icon: new
            title: Title
            """;

    @Test
    void deletedShippedEntriesStayDeleted(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("templates.yml");
        Path shipped = folder.resolve(".shipped/templates.yml");
        Files.writeString(file, SHIPPED);
        YamlMerge.apply(file, new StringReader(SHIPPED), shipped);
        Files.writeString(file, "templates:\n  wave:\n    name: Wave\n");

        YamlMerge.apply(file, new StringReader(SHIPPED), shipped);
        YamlMerge.apply(file, new StringReader(UPDATE), shipped);

        YamlConfiguration live = YamlConfiguration.loadConfiguration(file.toFile());
        assertFalse(live.contains("templates.hello"));
        assertNull(live.get("title"));
        assertEquals("new", live.getString("templates.wave.icon"));
    }

    @Test
    void anUnreadableHistoryIsKeptAsideBeforeItIsOverwritten(@TempDir Path root) throws Exception {
        for (byte[] bad : List.of("entries: [ {name: a".getBytes(StandardCharsets.UTF_8),
                "entries:\n- {name: a, before: 5}\n".getBytes(StandardCharsets.UTF_8),
                new byte[]{'a', ':', ' ', (byte) 0xC3, (byte) 0x28})) {
            Path folder = Files.createTempDirectory(root, "case");
            Files.write(folder.resolve("history.yml"), bad);
            ObjectStore store = new ObjectStore(folder, 10);
            assertEquals(ObjectStore.Result.OK, store.put("a", "type: HOLOGRAM\ntext: hi\n"));
            try (Stream<Path> files = Files.list(folder)) {
                Path kept = files.filter(path -> path.getFileName().toString().startsWith("history-broken-"))
                        .findFirst().orElse(null);
                assertNotNull(kept);
                assertEquals(new String(bad, StandardCharsets.ISO_8859_1),
                        Files.readString(kept, StandardCharsets.ISO_8859_1));
                assertEquals(kept.getFileName().toString(), store.brokenHistory());
            }
        }
    }

    @Test
    void anOversizedModelDownloadIsCutOffWhileItArrives() throws Exception {
        BdeClient.Reply reply = download(out -> {
            byte[] chunk = new byte[8192];
            while (true) out.write(chunk);
        }, 30, 4096);
        assertEquals(BdeClient.Status.FAILED, reply.status());
        assertEquals("size", reply.detail());
    }

    @Test
    void aStallingModelDownloadEndsAtTheTimeLimit() throws Exception {
        BdeClient.Reply reply = download(out -> {
            out.write('{');
            out.flush();
            try {
                Thread.sleep(60_000L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }, 1, 4096);
        assertEquals(BdeClient.Status.FAILED, reply.status());
    }

    @Test
    void aWordThatIsNoColourIsNotTakenFromTheOwnColourField() {
        for (String bad : List.of("banana", "#12345", "blue please")) assertFalse(ColorChoice.usable(bad), bad);
        for (String good : List.of("", "none", "OFF", "default", "transparent", "aqua", "#00BFFC", "#8000BFFC",
                "<#00BFFC>")) {
            assertTrue(ColorChoice.usable(good), good);
        }
        assertNotNull(resource("messages.yml").getString("invalid.tint"));
    }

    @Test
    void captureSaysThatUndoDoesNotBringTheOriginalsBack() {
        assertTrue(resource("messages.yml").getString("capture.done").contains("undo"));
    }

    @Test
    void theShippedConfigListsTheMineSkinAddressTheCodeReads() {
        assertTrue(resource("config.yml").isString("npc.skin.mineskin-url"));
    }

    private static YamlConfiguration resource(String name) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                BrokenInputTest.class.getClassLoader().getResourceAsStream(name), StandardCharsets.UTF_8));
    }

    private interface Body {
        void write(OutputStream out) throws IOException;
    }

    private static BdeClient.Reply download(Body body, int seconds, int maxBytes) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                body.write(out);
            }
        });
        server.start();
        try (BdeClient client = new BdeClient()) {
            return client.fetch("http://localhost:" + server.getAddress().getPort() + "/", "123456", "a",
                    seconds, maxBytes).get(10, TimeUnit.SECONDS);
        } finally {
            server.stop(0);
        }
    }
}
