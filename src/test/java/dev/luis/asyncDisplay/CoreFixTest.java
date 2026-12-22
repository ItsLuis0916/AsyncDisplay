package dev.luis.asyncDisplay;

import com.sun.net.httpserver.HttpServer;
import dev.luis.asyncDisplay.image.ImageMaps;
import dev.luis.asyncDisplay.image.ImageSpec;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.UndoStack;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoreFixTest {

    @TempDir
    Path root;

    private static String yaml(String line) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", "fixed-id");
        config.set("type", "HOLOGRAM");
        config.set("content", "TEXT");
        new Position("world", 0.0D, 64.0D, 0.0D, 0.0F, 0.0F).write(config);
        config.set("text", List.of(line));
        return config.saveToString();
    }

    private static Component run(Component root, String content) {
        if (root instanceof net.kyori.adventure.text.TextComponent text && text.content().equals(content)) return root;
        for (Component child : root.children()) {
            Component found = run(child.style(child.style().merge(root.style(),
                    net.kyori.adventure.text.format.Style.Merge.Strategy.IF_ABSENT_ON_TARGET)), content);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void sectionCodesInsideMiniMessageAreRead() {
        Component parsed = TextFormat.parse(
                "<gray>§c§lAdmin §aName §x§1§2§3§4§5§6hex §#abcdefplain§r end§</gray> <yellow>after</yellow>");
        assertEquals("Admin Name hex plain end after", PlainTextComponentSerializer.plainText().serialize(parsed));
        assertEquals(NamedTextColor.RED, run(parsed, "Admin ").color());
        assertEquals(TextDecoration.State.TRUE, run(parsed, "Admin ").decoration(TextDecoration.BOLD));
        assertEquals(NamedTextColor.GREEN, run(parsed, "Name ").color());
        assertEquals(TextDecoration.State.FALSE, run(parsed, "Name ").decoration(TextDecoration.BOLD));
        assertEquals(TextColor.color(0x123456), run(parsed, "hex ").color());
        assertEquals(TextColor.color(0xABCDEF), run(parsed, "plain").color());
        assertEquals(NamedTextColor.WHITE, run(parsed, " end").color());
        assertEquals(NamedTextColor.YELLOW, run(parsed, "after").color());
    }

    @Test
    void stalledAndOversizedDownloadsDoNotHoldTheWorker() throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", png);
        CountDownLatch release = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/stall", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write(1);
            exchange.getResponseBody().flush();
            try {
                release.await();
            } catch (InterruptedException ignored) {
            }
            exchange.close();
        });
        for (Map.Entry<String, byte[]> page : Map.of("/big", new byte[8192], "/ok", png.toByteArray()).entrySet()) {
            server.createContext(page.getKey(), exchange -> {
                exchange.sendResponseHeaders(200, page.getValue().length);
                exchange.getResponseBody().write(page.getValue());
                exchange.close();
            });
        }
        server.start();
        YamlConfiguration config = new YamlConfiguration();
        config.set("images.download-timeout-seconds", 1);
        config.set("images.max-download-kb", 4);
        List<String> warned = new java.util.concurrent.CopyOnWriteArrayList<>();
        ImageMaps maps = new ImageMaps(root, config, (name, failure) -> warned.add(name + ":" + failure.key()));
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            var stalled = maps.load("stall", url(base + "/stall"));
            var big = maps.load("big", url(base + "/big"));
            var missing = maps.load("gone", url(base + "/nothing"));
            var fine = maps.load("ok", url(base + "/ok"));
            assertEquals(1, fine.get(8, TimeUnit.SECONDS).ids().length);
            assertInstanceOf(ImageMaps.Failure.class,
                    assertThrows(ExecutionException.class, stalled::get).getCause());
            assertThrows(CompletionException.class, big::join);
            assertThrows(CompletionException.class, missing::join);
            assertEquals(List.of("big:image.too-large", "gone:image.download-failed", "stall:image.download-failed"),
                    warned.stream().sorted().toList());
        } finally {
            release.countDown();
            maps.shutdown();
            server.stop(0);
        }
    }

    private static ImageSpec url(String url) {
        return new ImageSpec(ImageSpec.Source.URL, "", url, "", 1, 1, true);
    }

    @Test
    void undoAndRedoKeepTheEntryWhenTheFileIsBroken() throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        Path file = root.resolve("objects/a.yml");
        store.put("a", yaml("one"));
        store.put("a", yaml("two"));
        String good = Files.readString(file);

        Files.writeString(file, "text: [");
        store.scan();
        assertEquals(ObjectStore.Result.CONFLICT, store.undo(UndoStack.API).result());
        assertEquals(2, store.undoSize());

        Files.writeString(file, good);
        store.scan();
        assertEquals(ObjectStore.Result.OK, store.undo().result());
        String before = Files.readString(file);
        Files.writeString(file, "text: [ ");
        store.scan();
        assertEquals(ObjectStore.Result.CONFLICT, store.redo().result());

        Files.writeString(file, before);
        store.scan();
        assertEquals(ObjectStore.Result.OK, store.redo().result());
        assertEquals(List.of("two"), store.get("a").config().getStringList("text"));
    }

    @Test
    void undoKeepsTheEntryWhenWritingFails() throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        store.put("a", yaml("one"));
        store.putAll(Map.of("b", yaml("one"), "c", yaml("one")));
        Files.writeString(root.resolve("trash"), "in the way");

        assertEquals(List.of(), store.undo().removed());
        assertEquals(2, store.undoSize());

        Files.delete(root.resolve("trash"));
        assertEquals(2, store.undo().removed().size());
        assertEquals(ObjectStore.Result.OK, store.undo().result());
        assertEquals(0, store.undoSize());
    }

    @Test
    void aFileThatIsNotUtf8IsReportedOnce() throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        Path file = root.resolve("objects/a.yml");
        byte[] latin = "text: ä\n".getBytes(StandardCharsets.ISO_8859_1);
        Files.write(file, latin);

        assertEquals(List.of(new ObjectStore.Change("a", true)), store.scan());
        assertEquals(List.of(), store.scan());
        assertEquals(ObjectStore.Result.CONFLICT, store.put("a", yaml("one")));

        Files.writeString(file, yaml("fixed"));
        assertEquals(List.of(new ObjectStore.Change("a", false)), store.scan());

        Files.write(file, latin);
        assertEquals(List.of(new ObjectStore.Change("a", true)), store.scan());
        Files.delete(file);
        store.scan();
        assertEquals(ObjectStore.Result.OK, store.put("a", yaml("one")));
    }
}
