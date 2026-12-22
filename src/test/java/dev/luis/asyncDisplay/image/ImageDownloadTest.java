package dev.luis.asyncDisplay.image;

import com.sun.net.httpserver.HttpServer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.reflect.ReflectionFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageDownloadTest {

    @Test
    void downloadsNameThemselvesBecauseSomeHostsRefuseTheJavaDefault() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            boolean named = "AsyncDisplay".equals(exchange.getRequestHeaders().getFirst("User-Agent"));
            exchange.sendResponseHeaders(named ? 200 : 403, named ? 3 : -1);
            if (named) exchange.getResponseBody().write(new byte[]{1, 2, 3});
            exchange.close();
        });
        server.start();
        try {
            ImageMaps maps = (ImageMaps) ReflectionFactory.getReflectionFactory()
                    .newConstructorForSerialization(ImageMaps.class, Object.class.getDeclaredConstructor())
                    .newInstance();
            set(maps, "timeout", Duration.ofSeconds(5));
            set(maps, "urls", true);
            set(maps, "maxBytes", 16);
            Method download = ImageMaps.class.getDeclaredMethod("download", String.class);
            download.setAccessible(true);
            byte[] bytes = (byte[]) download.invoke(maps, "http://127.0.0.1:" + server.getAddress().getPort() + "/a.png");
            assertEquals(3, bytes.length);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aHangingDownloadHoldsBackNeitherOtherDownloadsNorFiles(@TempDir Path folder) throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", exchange -> {
            if (exchange.getRequestURI().getPath().startsWith("/hang")) {
                try {
                    release.await();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", folder.resolve("a.png").toFile());
        ImageMaps maps = new ImageMaps(folder, new YamlConfiguration(), (object, failure) -> {
        });
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        try {
            CompletableFuture<?> hanging = maps.load("a", url(base + "/hang.png"));
            CompletableFuture<?> other = maps.load("b", url(base + "/gone.png"));
            maps.load("c", new ImageSpec(ImageSpec.Source.FILE, "a.png", "", "", 1, 1, false))
                    .get(5, TimeUnit.SECONDS);
            assertThrows(ExecutionException.class, () -> other.get(5, TimeUnit.SECONDS));
            assertFalse(hanging.isDone());
        } finally {
            maps.shutdown();
            release.countDown();
            server.stop(0);
        }
    }

    private static ImageSpec url(String url) {
        return new ImageSpec(ImageSpec.Source.URL, "", url, "", 1, 1, false);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = ImageMaps.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
